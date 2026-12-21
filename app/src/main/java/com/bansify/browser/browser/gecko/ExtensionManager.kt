package com.bansify.browser.browser.gecko

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.bansify.browser.browser.gecko.extensions.DefaultExtensionSeedingCoordinator
import com.bansify.browser.browser.gecko.extensions.ExtensionCatalogClient
import com.bansify.browser.browser.gecko.extensions.ExtensionPackageValidator
import com.bansify.browser.browser.gecko.extensions.ExtensionPrefsStore
import com.bansify.browser.browser.gecko.extensions.ExtensionPromptDelegateFactory
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * Isolated Mozilla Firefox WebExtension Manager facade.
 *
 * Delegates persistence, package validation, AMO catalog resolution, prompt construction, and
 * default-extension seeding to cohesive helpers under `browser.gecko.extensions`.
 */
object ExtensionManager {

    private const val TAG = "ExtensionManager"
    const val AMO_ANDROID_STORE_URL = "https://addons.mozilla.org/en-US/android/"
    const val DEFAULT_EXTENSIONS_CATEGORY = "Default Extensions"
    const val UBLOCK_ORIGIN_ID = "uBlock0@raymondhill.net"
    const val UBLOCK_ORIGIN_AMO_SLUG = "ublock-origin"
    const val UBLOCK_ORIGIN_AMO_PAGE_URL =
        "https://addons.mozilla.org/en-US/android/addon/ublock-origin/"
    const val UBLOCK_ORIGIN_AMO_DOWNLOAD_URL =
        "https://addons.mozilla.org/android/downloads/latest/ublock-origin/latest.xpi"
    const val UBLOCK_ORIGIN_AMO_FALLBACK_URL = UBLOCK_ORIGIN_AMO_DOWNLOAD_URL

    data class DefaultExtensionSpec(
        val id: String,
        val name: String,
        val summary: String,
        val amoSlug: String,
        val amoPageUrl: String,
        val downloadUrl: String,
        val defaultAllowPrivateBrowsing: Boolean = true,
        val categoryLabel: String = DEFAULT_EXTENSIONS_CATEGORY
    )

    enum class DefaultExtensionPhase {
        PENDING,
        INSTALLING,
        INSTALLED,
        WAITING_FOR_NETWORK,
        FAILED,
        REMOVED_BY_USER
    }

    data class DefaultExtensionStatus(
        val spec: DefaultExtensionSpec,
        val phase: DefaultExtensionPhase,
        val installedExtension: WebExtension? = null,
        val errorMessage: String? = null
    )

    val DEFAULT_EXTENSIONS: List<DefaultExtensionSpec> = listOf(
        DefaultExtensionSpec(
            id = UBLOCK_ORIGIN_ID,
            name = "uBlock Origin",
            summary = "Fast, open-source ad, tracker, and annoyance blocker — auto-installed & ON by default",
            amoSlug = UBLOCK_ORIGIN_AMO_SLUG,
            amoPageUrl = UBLOCK_ORIGIN_AMO_PAGE_URL,
            downloadUrl = UBLOCK_ORIGIN_AMO_DOWNLOAD_URL,
            defaultAllowPrivateBrowsing = true,
            categoryLabel = DEFAULT_EXTENSIONS_CATEGORY
        )
    )

    data class PendingInstallPrompt(
        val id: String,
        val name: String,
        val version: String,
        val description: String,
        val permissions: List<String>,
        val sourceLabel: String,
        val installUri: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit
    )

    private val prefsStore = ExtensionPrefsStore(UBLOCK_ORIGIN_ID)
    private val validator = ExtensionPackageValidator()
    private val catalogClient = ExtensionCatalogClient(validator)

    private val _extensions = MutableStateFlow<List<WebExtension>>(emptyList())
    val extensions: StateFlow<List<WebExtension>> = _extensions.asStateFlow()

    private val _cachedExtensionCount = MutableStateFlow(0)
    val cachedExtensionCount: StateFlow<Int> = _cachedExtensionCount.asStateFlow()

    private val _pendingInstallPrompt = MutableStateFlow<PendingInstallPrompt?>(null)
    val pendingInstallPrompt: StateFlow<PendingInstallPrompt?> = _pendingInstallPrompt.asStateFlow()

    private val _isInstalling = MutableStateFlow(false)
    val isInstalling: StateFlow<Boolean> = _isInstalling.asStateFlow()

    private val _lastStatusMessage = MutableStateFlow<String?>(null)
    val lastStatusMessage: StateFlow<String?> = _lastStatusMessage.asStateFlow()

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val importInProgress = AtomicBoolean(false)

    @Volatile
    private var boundRuntime: GeckoRuntime? = null

    @Volatile
    private var appContextRef: Context? = null

    private val seedingCoordinator = DefaultExtensionSeedingCoordinator(
        defaultExtensions = DEFAULT_EXTENSIONS,
        prefsStore = prefsStore,
        validator = validator,
        catalogClient = catalogClient,
        ioScope = ioScope,
        mainHandlerProvider = { mainHandler },
        installedExtensions = { _extensions.value },
        isBusy = { _isInstalling.value || _pendingInstallPrompt.value != null },
        setInstalling = { _isInstalling.value = it },
        setStatusMessage = { _lastStatusMessage.value = it },
        currentRuntime = { boundRuntime ?: GeckoRuntimeProvider.currentOrNull },
        ensureBound = { ctx -> ensureBound(ctx) },
        appContext = { appContextRef },
        onRefresh = { refresh() }
    )

    val defaultExtensionStatuses: StateFlow<Map<String, DefaultExtensionStatus>> =
        seedingCoordinator.statuses

    private val promptDelegateFactory = ExtensionPromptDelegateFactory(
        validator = validator,
        consumeAutoApproveIfMatches = { ext -> seedingCoordinator.consumeAutoApproveIfMatches(ext) },
        onShowPrompt = { prompt -> _pendingInstallPrompt.value = prompt },
        onDismissPrompt = { cancelled ->
            _pendingInstallPrompt.value = null
            if (cancelled) _isInstalling.value = false
        }
    )

    fun isDefaultExtension(extensionId: String?): Boolean =
        !extensionId.isNullOrBlank() && DEFAULT_EXTENSIONS.any { it.id == extensionId }

    fun defaultExtensionSpec(extensionId: String?): DefaultExtensionSpec? =
        if (extensionId.isNullOrBlank()) null else DEFAULT_EXTENSIONS.firstOrNull { it.id == extensionId }

    /** Reads cached user-installed extension count without initializing [GeckoRuntime]. */
    fun initCachedCount(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ExtensionActionController.registerAppContext(appCtx)
        val fallbackCount = DEFAULT_EXTENSIONS.count { !prefsStore.isDefaultRemovedByUser(appCtx, it.id) }
        _cachedExtensionCount.value = prefsStore.readCachedCount(appCtx, fallbackCount)
        seedingCoordinator.syncStatuses(appCtx, _extensions.value)
    }

    fun isDefaultExtensionRemovedByUser(context: Context, specId: String): Boolean =
        prefsStore.isDefaultRemovedByUser(context, specId)

    fun markDefaultExtensionRemovedByUser(context: Context, specId: String, removed: Boolean) {
        prefsStore.markDefaultRemovedByUser(context, specId, removed)
        appContextRef?.let { seedingCoordinator.syncStatuses(it, _extensions.value) }
    }

    fun shouldSeedDefaultUblock(context: Context): Boolean =
        !prefsStore.isDefaultRemovedByUser(context, UBLOCK_ORIGIN_ID)

    fun markUserRemovedDefaultUblock(context: Context, removed: Boolean) {
        markDefaultExtensionRemovedByUser(context, UBLOCK_ORIGIN_ID, removed)
    }

    fun hasPendingDefaultExtensions(context: Context): Boolean =
        seedingCoordinator.hasPendingDefaultExtensions(context)

    fun scheduleDefaultExtensionsWarmup(context: Context) {
        appContextRef = context.applicationContext
        seedingCoordinator.scheduleWarmup(context)
    }

    fun bind(runtime: GeckoRuntime, context: Context? = null) {
        if (context != null) {
            val appCtx = context.applicationContext
            appContextRef = appCtx
            ExtensionActionController.registerAppContext(appCtx)
        }
        if (boundRuntime === runtime) {
            refresh()
            seedingCoordinator.seedIfNeeded(runtime)
            return
        }
        boundRuntime = runtime
        runCatching {
            runtime.webExtensionController.promptDelegate = promptDelegateFactory.create()
        }.onFailure { t ->
            Log.w(TAG, "Failed to attach WebExtensionController.PromptDelegate", t)
        }
        refresh()
        seedingCoordinator.seedIfNeeded(runtime)
    }

    fun installDefaultExtension(
        context: Context,
        specId: String,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val spec = defaultExtensionSpec(specId) ?: run {
            onResult(Result.failure(IllegalArgumentException("Unknown default extension: $specId")))
            return
        }
        appContextRef = context.applicationContext
        seedingCoordinator.installExplicit(context, spec, onResult)
    }

    @VisibleForTesting
    internal fun extractAmoXpiUrlFromApiJson(jsonText: String): String? =
        catalogClient.extractAmoXpiUrlFromApiJson(jsonText)

    fun ensureBound(context: Context): GeckoRuntime? {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ExtensionActionController.registerAppContext(appCtx)
        validator.pruneStaleCachedXpis(context)
        boundRuntime?.let {
            seedingCoordinator.seedIfNeeded(it)
            return it
        }
        val rt = GeckoRuntimeProvider.get(context) ?: return null
        bind(rt, appCtx)
        return rt
    }

    fun refresh() {
        val rt = boundRuntime ?: GeckoRuntimeProvider.currentOrNull ?: return
        runCatching {
            rt.webExtensionController.list().accept(
                { list ->
                    val userExtensions = list
                        ?.filterNotNull()
                        ?.filter { ext -> !ext.isBuiltIn && ext.id != EngineCookieSyncBridge.BUILTIN_COOKIE_SYNC_ID }
                        ?: emptyList()
                    _extensions.value = userExtensions
                    _cachedExtensionCount.value = userExtensions.size
                    appContextRef?.let { ctx ->
                        prefsStore.writeCachedCount(ctx, userExtensions.size)
                        seedingCoordinator.syncStatuses(ctx, userExtensions)
                    }
                    ExtensionActionController.bindExtensions(rt, userExtensions)
                },
                { t -> Log.w(TAG, "WebExtensionController.list() failed", t) }
            )
        }
    }

    fun isAmoInstallUrl(url: String?): Boolean = validator.isAmoInstallUrl(url)

    fun isDirectXpiInstallUrl(url: String?): Boolean = validator.isDirectXpiInstallUrl(url)

    fun install(context: Context, uri: String, onResult: (Result<WebExtension>) -> Unit = {}) {
        if (_isInstalling.value || _pendingInstallPrompt.value != null) {
            onResult(Result.failure(IllegalStateException("Another extension installation is already in progress.")))
            return
        }
        val rt = ensureBound(context) ?: run {
            val msg = "Firefox engine failed to start. Check device compatibility."
            _lastStatusMessage.value = msg
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }
        _isInstalling.value = true
        runCatching {
            rt.webExtensionController.install(uri).accept(
                { ext ->
                    _isInstalling.value = false
                    _pendingInstallPrompt.value = null
                    if (ext != null) {
                        if (isDefaultExtension(ext.id)) {
                            markDefaultExtensionRemovedByUser(context, ext.id, false)
                            prefsStore.markDefaultSeeded(context, ext.id)
                        }
                        val name = ext.metaData.name?.takeIf { it.isNotBlank() } ?: ext.id
                        _lastStatusMessage.value = "Installed extension: $name"
                        refresh()
                        onResult(Result.success(ext))
                    } else {
                        onResult(Result.failure(IllegalStateException("Extension installation cancelled or returned empty.")))
                    }
                },
                { t ->
                    _isInstalling.value = false
                    _pendingInstallPrompt.value = null
                    val friendly = validator.mapInstallError(t)
                    _lastStatusMessage.value = friendly
                    Log.w(TAG, "Extension install failed for uri=$uri: $friendly", t)
                    onResult(Result.failure(IllegalStateException(friendly, t)))
                }
            )
        }.onFailure { t ->
            _isInstalling.value = false
            _pendingInstallPrompt.value = null
            val friendly = validator.mapInstallError(t)
            _lastStatusMessage.value = friendly
            onResult(Result.failure(IllegalStateException(friendly, t)))
        }
    }

    fun importXpiFromContentUri(
        context: Context,
        contentUri: Uri,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        if (_isInstalling.value || _pendingInstallPrompt.value != null || !importInProgress.compareAndSet(false, true)) {
            onResult(Result.failure(IllegalStateException("Another extension installation is already in progress.")))
            return
        }
        val appCtx = context.applicationContext
        ioScope.launch {
            var targetFile: File? = null
            fun notifyError(error: Throwable, message: String) {
                runCatching { targetFile?.delete() }
                importInProgress.set(false)
                _lastStatusMessage.value = message
                mainHandler.post { onResult(Result.failure(error)) }
            }
            try {
                val resolver = appCtx.contentResolver
                var displayName = "extension.xpi"
                var fileSize = -1L
                resolver.query(contentUri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) fileSize = cursor.getLong(sizeIdx)
                    }
                }
                val lowerName = displayName.lowercase()
                if (lowerName.endsWith(".crx")) {
                    val msg = "Chrome (.crx) extensions are not supported. Use a Firefox (.xpi) extension or import a .user.js script."
                    notifyError(IllegalArgumentException(msg), msg); return@launch
                }
                if (lowerName.endsWith(".user.js") || lowerName.endsWith(".js")) {
                    importInProgress.set(false)
                    UserscriptManager.importFromContentUri(appCtx, contentUri) { res ->
                        res.onFailure { err -> mainHandler.post { onResult(Result.failure(err)) } }
                    }
                    return@launch
                }
                if (displayName.contains('.') && !lowerName.endsWith(".xpi") && !lowerName.endsWith(".zip")) {
                    val msg = "File is not a valid Firefox extension (.xpi)."
                    notifyError(IllegalArgumentException(msg), msg); return@launch
                }
                if (fileSize > ExtensionPackageValidator.MAX_XPI_BYTES) {
                    val msg = "Extension file is too large (maximum 50 MB)."
                    notifyError(IllegalArgumentException(msg), msg); return@launch
                }
                validator.pruneStaleCachedXpis(appCtx)
                val extDir = File(appCtx.cacheDir, "extensions").apply { mkdirs() }
                val safeFileName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "imported.xpi" }
                val destFile = File(extDir, "${System.currentTimeMillis()}_$safeFileName")
                targetFile = destFile
                val inputStream = resolver.openInputStream(contentUri) ?: run {
                    val msg = "Could not read selected .xpi file."
                    notifyError(IllegalArgumentException(msg), msg); return@launch
                }
                inputStream.use { input ->
                    destFile.outputStream().use { output ->
                        var copied = 0L
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            copied += read
                            if (copied > ExtensionPackageValidator.MAX_XPI_BYTES) {
                                val msg = "Extension file exceeds the 50 MB safety limit."
                                notifyError(IllegalArgumentException(msg), msg); return@launch
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                validator.validateXpiPackage(destFile, displayName)?.let { validationError ->
                    notifyError(IllegalArgumentException(validationError), validationError); return@launch
                }
                val fileUri = Uri.fromFile(destFile).toString()
                mainHandler.post {
                    importInProgress.set(false)
                    install(appCtx, fileUri) { result ->
                        runCatching { destFile.delete() }
                        onResult(result)
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException || t is VirtualMachineError) {
                    importInProgress.set(false)
                    throw t
                }
                val friendly = validator.mapInstallError(t)
                notifyError(IllegalStateException(friendly, t), friendly)
            }
        }
    }

    fun validateXpiPackage(file: File, fallbackName: String = file.name): String? =
        validator.validateXpiPackage(file, fallbackName)

    fun setEnabled(
        context: Context,
        extension: WebExtension,
        enabled: Boolean,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: return onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
        runCatching {
            val task = if (enabled) {
                rt.webExtensionController.enable(extension, WebExtensionController.EnableSource.USER)
            } else {
                rt.webExtensionController.disable(extension, WebExtensionController.EnableSource.USER)
            }
            task.accept(
                { updated ->
                    refresh()
                    if (updated != null) onResult(Result.success(updated))
                    else onResult(Result.failure(IllegalStateException("Extension state update returned empty.")))
                },
                { t -> onResult(Result.failure(t ?: RuntimeException("Failed to toggle extension"))) }
            )
        }.onFailure { t -> onResult(Result.failure(t)) }
    }

    fun setAllowedInPrivateBrowsing(
        context: Context,
        extension: WebExtension,
        allowed: Boolean,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: return onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
        runCatching {
            rt.webExtensionController.setAllowedInPrivateBrowsing(extension, allowed).accept(
                { updated ->
                    refresh()
                    if (updated != null) onResult(Result.success(updated))
                    else onResult(Result.failure(IllegalStateException("Private browsing update returned empty.")))
                },
                { t -> onResult(Result.failure(t ?: RuntimeException("Failed to update private browsing access"))) }
            )
        }.onFailure { t -> onResult(Result.failure(t)) }
    }

    fun uninstall(context: Context, extension: WebExtension, onResult: (Result<Unit>) -> Unit = {}) {
        val rt = ensureBound(context) ?: return onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
        runCatching {
            rt.webExtensionController.uninstall(extension).accept(
                { _ ->
                    if (isDefaultExtension(extension.id)) {
                        markDefaultExtensionRemovedByUser(context, extension.id, true)
                    }
                    val name = extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    _lastStatusMessage.value = "Removed extension: $name"
                    refresh()
                    onResult(Result.success(Unit))
                },
                { t -> onResult(Result.failure(t ?: RuntimeException("Failed to remove extension"))) }
            )
        }.onFailure { t -> onResult(Result.failure(t)) }
    }

    fun clearStatusMessage() {
        _lastStatusMessage.value = null
    }

    fun formatPermissionLabel(rawPermission: String): String = validator.formatPermissionLabel(rawPermission)

    fun mapInstallError(throwable: Throwable?): String = validator.mapInstallError(throwable)
}
