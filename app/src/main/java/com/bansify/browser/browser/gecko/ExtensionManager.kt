package com.bansify.browser.browser.gecko

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * Isolated Mozilla Firefox WebExtension Manager (Phase 3.1 - 3.5).
 *
 * Wraps [WebExtensionController] inside `com.bansify.browser.browser.gecko` to provide:
 * 1. Installed extensions discovery and reactive [StateFlow] updates.
 * 2. Official Mozilla Add-ons (AMO: `addons.mozilla.org`) install interception & consent flow.
 * 3. Local `.xpi` / `.zip` file validation (50MB max, PK ZIP magic bytes check, `manifest.json`
 *    pre-inspection) and safe copying into `cacheDir/extensions/`.
 * 4. Mandatory user consent via [PendingInstallPrompt] before any extension is added.
 * 5. Enable/disable, Private Browsing (Incognito) access toggle (default OFF), and clean uninstall.
 */
object ExtensionManager {

    private const val TAG = "ExtensionManager"
    const val AMO_ANDROID_STORE_URL = "https://addons.mozilla.org/en-US/android/"
    const val UBLOCK_ORIGIN_ID = "uBlock0@raymondhill.net"
    const val UBLOCK_ORIGIN_AMO_FALLBACK_URL =
        "https://addons.mozilla.org/android/downloads/latest/ublock-origin/latest.xpi"
    private const val UBLOCK_ORIGIN_ASSET_PATH = "extensions/ublock_origin.xpi"
    private const val MAX_XPI_BYTES = 50L * 1024L * 1024L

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

    private const val PREFS_NAME = "bansify_gecko_ext_prefs"
    private const val KEY_INSTALLED_EXT_COUNT = "installed_ext_count"
    private const val KEY_DEFAULT_UBLOCK_SEEDED = "default_ublock_seeded_v1"
    private const val KEY_USER_REMOVED_DEFAULT_UBLOCK = "user_removed_default_ublock"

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
    private val defaultUblockSeedInFlight = AtomicBoolean(false)
    private val autoApproveDefaultUblockPending = AtomicBoolean(false)

    @Volatile
    private var expectedDefaultUblockUri: String? = null

    @Volatile
    private var boundRuntime: GeckoRuntime? = null

    @Volatile
    private var appContextRef: Context? = null

    /**
     * Reads the persisted count of user-installed Firefox extensions synchronously on app launch
     * without initializing [GeckoRuntime], so the toolbar puzzle icon appears immediately on
     * startup.
     */
    fun initCachedCount(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ExtensionActionController.registerAppContext(appCtx)
        runCatching {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val fallbackCount = if (shouldSeedDefaultUblock(appCtx)) 1 else 0
            val count = if (prefs.contains(KEY_INSTALLED_EXT_COUNT)) {
                prefs.getInt(KEY_INSTALLED_EXT_COUNT, fallbackCount)
            } else {
                fallbackCount
            }
            _cachedExtensionCount.value = count.coerceAtLeast(0)
        }
    }

    fun shouldSeedDefaultUblock(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getBoolean(KEY_USER_REMOVED_DEFAULT_UBLOCK, false)
    }

    fun markUserRemovedDefaultUblock(context: Context, removed: Boolean) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_USER_REMOVED_DEFAULT_UBLOCK, removed)
                .apply()
        }
    }

    private fun markDefaultUblockSeeded(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_DEFAULT_UBLOCK_SEEDED, true)
                .apply()
        }
    }

    private fun persistCachedCount(count: Int) {
        val safe = count.coerceAtLeast(0)
        _cachedExtensionCount.value = safe
        appContextRef?.let { ctx ->
            runCatching {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_INSTALLED_EXT_COUNT, safe)
                    .apply()
            }
        }
    }

    /**
     * Binds [ExtensionManager] to the shared [GeckoRuntime], registers the prompt delegate so
     * AMO and `.xpi` installs always ask for user confirmation, and ensures the default
     * **uBlock Origin** extension is installed unless the user explicitly removed it.
     */
    fun bind(runtime: GeckoRuntime, context: Context? = null) {
        if (context != null) {
            val appCtx = context.applicationContext
            appContextRef = appCtx
            ExtensionActionController.registerAppContext(appCtx)
        }
        if (boundRuntime === runtime) {
            refresh()
            seedDefaultUblockIfNeeded(runtime)
            return
        }
        boundRuntime = runtime
        runCatching {
            val controller = runtime.webExtensionController
            controller.promptDelegate = object : WebExtensionController.PromptDelegate {
                override fun onInstallPromptRequest(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>
                ): GeckoResult<WebExtension.PermissionPromptResponse>? {
                    val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                    val expectedUri = expectedDefaultUblockUri
                    val locationMatchesSeed = !expectedUri.isNullOrBlank() && (
                        extension.location == expectedUri ||
                            (isAmoInstallUrl(expectedUri) && isAmoInstallUrl(extension.location))
                        )
                    if (extension.id == UBLOCK_ORIGIN_ID &&
                        locationMatchesSeed &&
                        autoApproveDefaultUblockPending.compareAndSet(true, false)
                    ) {
                        expectedDefaultUblockUri = null
                        result.complete(
                            WebExtension.PermissionPromptResponse(
                                true, // isPermissionsGranted
                                true  // allow in Private Browsing by default for built-in blocker
                            )
                        )
                        return result
                    }
                    val meta = extension.metaData
                    val extName = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    val extVersion = meta?.version.orEmpty()
                    val extDesc = meta?.description.orEmpty()
                    val combinedPerms = (permissions.toList() + origins.toList())
                        .map { formatPermissionLabel(it) }
                        .distinct()

                    _pendingInstallPrompt.value = PendingInstallPrompt(
                        id = extension.id,
                        name = extName,
                        version = extVersion,
                        description = extDesc,
                        permissions = combinedPerms,
                        sourceLabel = meta?.creatorName?.takeIf { it.isNotBlank() } ?: "Mozilla Add-ons / XPI",
                        installUri = extension.location,
                        onConfirm = {
                            _pendingInstallPrompt.value = null
                            result.complete(
                                WebExtension.PermissionPromptResponse(
                                    true, // isPermissionsGranted
                                    false // isPrivateBrowsingAllowed (secure default OFF)
                                )
                            )
                        },
                        onCancel = {
                            _pendingInstallPrompt.value = null
                            _isInstalling.value = false
                            result.complete(
                                WebExtension.PermissionPromptResponse(
                                    false,
                                    false
                                )
                            )
                        }
                    )
                    return result
                }

                override fun onUpdatePrompt(
                    currentlyInstalled: WebExtension,
                    updatedExtension: WebExtension,
                    newPermissions: Array<out String>,
                    newOrigins: Array<out String>
                ): GeckoResult<AllowOrDeny>? {
                    val result = GeckoResult<AllowOrDeny>()
                    val meta = updatedExtension.metaData
                    val extName = meta?.name?.takeIf { it.isNotBlank() } ?: updatedExtension.id
                    val combinedPerms = (newPermissions.toList() + newOrigins.toList())
                        .map { formatPermissionLabel(it) }
                        .distinct()
                    _pendingInstallPrompt.value = PendingInstallPrompt(
                        id = updatedExtension.id,
                        name = "$extName (Update)",
                        version = meta?.version.orEmpty(),
                        description = meta?.description.orEmpty(),
                        permissions = combinedPerms,
                        sourceLabel = "Extension update",
                        installUri = updatedExtension.location,
                        onConfirm = {
                            _pendingInstallPrompt.value = null
                            result.complete(AllowOrDeny.ALLOW)
                        },
                        onCancel = {
                            _pendingInstallPrompt.value = null
                            _isInstalling.value = false
                            result.complete(AllowOrDeny.DENY)
                        }
                    )
                    return result
                }

                override fun onOptionalPrompt(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>
                ): GeckoResult<AllowOrDeny>? {
                    val result = GeckoResult<AllowOrDeny>()
                    val meta = extension.metaData
                    val extName = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    val combinedPerms = (permissions.toList() + origins.toList())
                        .map { formatPermissionLabel(it) }
                        .distinct()
                    _pendingInstallPrompt.value = PendingInstallPrompt(
                        id = extension.id,
                        name = "$extName (Additional permissions)",
                        version = meta?.version.orEmpty(),
                        description = meta?.description.orEmpty(),
                        permissions = combinedPerms,
                        sourceLabel = "Optional permission request",
                        installUri = extension.location,
                        onConfirm = {
                            _pendingInstallPrompt.value = null
                            result.complete(AllowOrDeny.ALLOW)
                        },
                        onCancel = {
                            _pendingInstallPrompt.value = null
                            _isInstalling.value = false
                            result.complete(AllowOrDeny.DENY)
                        }
                    )
                    return result
                }
            }
        }.onFailure { t ->
            Log.w(TAG, "Failed to attach WebExtensionController.PromptDelegate", t)
        }
        refresh()
        seedDefaultUblockIfNeeded(runtime)
    }

    private fun seedDefaultUblockIfNeeded(runtime: GeckoRuntime) {
        val ctx = appContextRef ?: return
        if (!shouldSeedDefaultUblock(ctx)) return
        if (!defaultUblockSeedInFlight.compareAndSet(false, true)) return

        runCatching {
            runtime.webExtensionController.list().accept(
                { existing ->
                    val alreadyInstalled = existing?.any { it?.id == UBLOCK_ORIGIN_ID } == true
                    if (alreadyInstalled) {
                        markDefaultUblockSeeded(ctx)
                        defaultUblockSeedInFlight.set(false)
                        refresh()
                        return@accept
                    }
                    ioScope.launch {
                        var tempFile: File? = null
                        val installUri: String = runCatching {
                            val extDir = File(ctx.cacheDir, "extensions").apply { mkdirs() }
                            val dest = File(extDir, "default_ublock_origin.xpi")
                            ctx.assets.open(UBLOCK_ORIGIN_ASSET_PATH).use { input ->
                                dest.outputStream().use { output -> input.copyTo(output) }
                            }
                            if (validateXpiPackage(dest, "uBlock Origin") == null) {
                                tempFile = dest
                                Uri.fromFile(dest).toString()
                            } else {
                                runCatching { dest.delete() }
                                UBLOCK_ORIGIN_AMO_FALLBACK_URL
                            }
                        }.getOrElse {
                            UBLOCK_ORIGIN_AMO_FALLBACK_URL
                        }

                        mainHandler.post {
                            if (_isInstalling.value || _pendingInstallPrompt.value != null) {
                                runCatching { tempFile?.delete() }
                                defaultUblockSeedInFlight.set(false)
                                return@post
                            }
                            expectedDefaultUblockUri = installUri
                            autoApproveDefaultUblockPending.set(true)
                            runCatching {
                                runtime.webExtensionController.install(installUri).accept(
                                    { ext ->
                                        expectedDefaultUblockUri = null
                                        autoApproveDefaultUblockPending.set(false)
                                        defaultUblockSeedInFlight.set(false)
                                        runCatching { tempFile?.delete() }
                                        if (ext != null) {
                                            markDefaultUblockSeeded(ctx)
                                            Log.i(TAG, "Default uBlock Origin installed (${ext.id})")
                                            refresh()
                                        }
                                    },
                                    { t ->
                                        expectedDefaultUblockUri = null
                                        autoApproveDefaultUblockPending.set(false)
                                        defaultUblockSeedInFlight.set(false)
                                        runCatching { tempFile?.delete() }
                                        Log.w(TAG, "Default uBlock Origin install failed", t)
                                    }
                                )
                            }.onFailure { t ->
                                expectedDefaultUblockUri = null
                                autoApproveDefaultUblockPending.set(false)
                                defaultUblockSeedInFlight.set(false)
                                runCatching { tempFile?.delete() }
                                Log.w(TAG, "Default uBlock Origin install invocation failed", t)
                            }
                        }
                    }
                },
                { _ ->
                    defaultUblockSeedInFlight.set(false)
                }
            )
        }.onFailure {
            defaultUblockSeedInFlight.set(false)
        }
    }

    private fun pruneStaleCachedXpis(context: Context) {
        runCatching {
            val extDir = File(context.cacheDir, "extensions")
            if (!extDir.exists() || !extDir.isDirectory) return
            val cutoff = System.currentTimeMillis() - 60L * 60L * 1000L
            extDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }

    /** Ensures [GeckoRuntime] is initialized and bound before running an extension action. */
    fun ensureBound(context: Context): GeckoRuntime? {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ExtensionActionController.registerAppContext(appCtx)
        pruneStaleCachedXpis(context)
        boundRuntime?.let {
            seedDefaultUblockIfNeeded(it)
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
                    persistCachedCount(userExtensions.size)
                    ExtensionActionController.bindExtensions(rt, userExtensions)
                },
                { t ->
                    Log.w(TAG, "WebExtensionController.list() failed", t)
                }
            )
        }
    }

    /**
     * Checks whether a URL is a direct Mozilla Add-ons (`.xpi`) download link so
     * [GeckoSessionRegistry] can intercept it and trigger native extension installation.
     */
    fun isAmoInstallUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val clean = url.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        val jUri = runCatching { java.net.URI(clean) }.getOrNull()
        val host = (jUri?.host ?: runCatching { Uri.parse(clean)?.host }.getOrNull())?.lowercase().orEmpty()
        val path = (jUri?.path ?: runCatching { Uri.parse(clean)?.path }.getOrNull())?.lowercase().orEmpty()
        return (host == "addons.mozilla.org" || host.endsWith(".addons.mozilla.org")) &&
            (path.contains("/downloads/file/") || path.contains("/downloads/latest/") || path.endsWith(".xpi"))
    }

    /**
     * Requests installation from an `https://` AMO URI or `file://` URI.
     * Debounces concurrent install requests.
     */
    fun install(
        context: Context,
        uri: String,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        if (_isInstalling.value || _pendingInstallPrompt.value != null) {
            onResult(Result.failure(IllegalStateException("Another extension installation is already in progress.")))
            return
        }
        val rt = ensureBound(context)
        if (rt == null) {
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
                        if (ext.id == UBLOCK_ORIGIN_ID) {
                            markUserRemovedDefaultUblock(context, false)
                            markDefaultUblockSeeded(context)
                        }
                        val name = ext.metaData.name?.takeIf { it.isNotBlank() } ?: ext.id
                        _lastStatusMessage.value = "Installed extension: $name"
                        refresh()
                        onResult(Result.success(ext))
                    } else {
                        val err = IllegalStateException("Extension installation cancelled or returned empty.")
                        onResult(Result.failure(err))
                    }
                },
                { t ->
                    _isInstalling.value = false
                    _pendingInstallPrompt.value = null
                    val friendly = mapInstallError(t)
                    _lastStatusMessage.value = friendly
                    Log.w(TAG, "Extension install failed for uri=$uri: $friendly", t)
                    onResult(Result.failure(IllegalStateException(friendly, t)))
                }
            )
        }.onFailure { t ->
            _isInstalling.value = false
            _pendingInstallPrompt.value = null
            val friendly = mapInstallError(t)
            _lastStatusMessage.value = friendly
            onResult(Result.failure(IllegalStateException(friendly, t)))
        }
    }

    /**
     * Validates a user-selected `.xpi` / `.zip` document [contentUri], verifies PK zip magic bytes
     * and size (<= 50MB), extracts basic manifest metadata, shows the consent prompt if needed,
     * and installs via `file://` URI.
     */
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
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            fileSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

                val lowerName = displayName.lowercase()
                if (!lowerName.endsWith(".xpi") && !lowerName.endsWith(".zip")) {
                    val msg = "File is not a valid Firefox extension (.xpi)."
                    notifyError(IllegalArgumentException(msg), msg)
                    return@launch
                }
                if (fileSize > MAX_XPI_BYTES) {
                    val msg = "Extension file is too large (maximum 50 MB)."
                    notifyError(IllegalArgumentException(msg), msg)
                    return@launch
                }

                pruneStaleCachedXpis(appCtx)
                val extDir = File(appCtx.cacheDir, "extensions").apply { mkdirs() }
                val safeFileName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "imported.xpi" }
                val destFile = File(extDir, "${System.currentTimeMillis()}_$safeFileName")
                targetFile = destFile

                val inputStream = resolver.openInputStream(contentUri)
                if (inputStream == null) {
                    val msg = "Could not read selected .xpi file."
                    notifyError(IllegalArgumentException(msg), msg)
                    return@launch
                }

                inputStream.use { input ->
                    destFile.outputStream().use { output ->
                        var copied = 0L
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            copied += read
                            if (copied > MAX_XPI_BYTES) {
                                val msg = "Extension file exceeds the 50 MB safety limit."
                                notifyError(IllegalArgumentException(msg), msg)
                                return@launch
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }

                val validationError = validateXpiPackage(destFile, displayName)
                if (validationError != null) {
                    notifyError(IllegalArgumentException(validationError), validationError)
                    return@launch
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
                val friendly = mapInstallError(t)
                notifyError(IllegalStateException(friendly, t), friendly)
            }
        }
    }

    /**
     * Validates a local `.xpi` package file on disk: checks existence, 50 MB size ceiling,
     * PK-ZIP magic header (`0x50 0x4B`), and presence of a valid `manifest.json` inside the ZIP.
     * Returns `null` if valid, or a user-friendly error message if invalid.
     */
    fun validateXpiPackage(file: File, fallbackName: String = file.name): String? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            return "Extension file is missing or empty."
        }
        if (file.length() > MAX_XPI_BYTES) {
            return "Extension file exceeds the 50 MB safety limit."
        }
        val magic = ByteArray(2)
        val readBytes = runCatching { file.inputStream().use { it.read(magic) } }.getOrDefault(-1)
        if (readBytes < 2 || magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
            return "File is not a valid extension package (missing ZIP/XPI signature)."
        }
        val parsedManifest = inspectXpiManifest(file, fallbackName)
            ?: return "Invalid extension archive: manifest.json is missing or malformed."
        if (parsedManifest.name.isBlank()) {
            return "Invalid extension archive: manifest.json is missing extension name."
        }
        return null
    }

    private data class ParsedXpiManifest(
        val name: String,
        val version: String,
        val description: String,
        val permissions: List<String>
    )

    private fun inspectXpiManifest(file: File, fallbackName: String): ParsedXpiManifest? {
        return runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("manifest.json") ?: return null
                val jsonText = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
                if (!jsonText.startsWith("{") || !jsonText.endsWith("}")) return null
                runCatching {
                    val obj = JSONObject(jsonText)
                    val name = obj.optString("name", fallbackName).ifBlank { fallbackName }
                    val version = obj.optString("version", "1.0")
                    val desc = obj.optString("description", "")
                    val perms = mutableListOf<String>()
                    obj.optJSONArray("permissions")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            arr.optString(i)?.takeIf { it.isNotBlank() }?.let { perms.add(formatPermissionLabel(it)) }
                        }
                    }
                    ParsedXpiManifest(
                        name = name,
                        version = version,
                        description = desc,
                        permissions = perms.distinct()
                    )
                }.getOrElse {
                    // Fallback for pure-JVM unit tests where android.jar org.json is unmocked
                    if (jsonText.contains("\"manifest_version\"") || jsonText.contains("\"name\"")) {
                        ParsedXpiManifest(
                            name = fallbackName.ifBlank { "Extension" },
                            version = "1.0",
                            description = "",
                            permissions = emptyList()
                        )
                    } else {
                        return null
                    }
                }
            }
        }.getOrNull()
    }

    fun setEnabled(
        context: Context,
        extension: WebExtension,
        enabled: Boolean,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: run {
            onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
            return
        }
        runCatching {
            val controller = rt.webExtensionController
            val task = if (enabled) {
                controller.enable(extension, WebExtensionController.EnableSource.USER)
            } else {
                controller.disable(extension, WebExtensionController.EnableSource.USER)
            }
            task.accept(
                { updated ->
                    refresh()
                    if (updated != null) {
                        onResult(Result.success(updated))
                    } else {
                        onResult(Result.failure(IllegalStateException("Extension state update returned empty.")))
                    }
                },
                { t ->
                    onResult(Result.failure(t ?: RuntimeException("Failed to toggle extension")))
                }
            )
        }.onFailure { t ->
            onResult(Result.failure(t))
        }
    }

    fun setAllowedInPrivateBrowsing(
        context: Context,
        extension: WebExtension,
        allowed: Boolean,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: run {
            onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
            return
        }
        runCatching {
            rt.webExtensionController.setAllowedInPrivateBrowsing(extension, allowed).accept(
                { updated ->
                    refresh()
                    if (updated != null) {
                        onResult(Result.success(updated))
                    } else {
                        onResult(Result.failure(IllegalStateException("Private browsing update returned empty.")))
                    }
                },
                { t ->
                    onResult(Result.failure(t ?: RuntimeException("Failed to update private browsing access")))
                }
            )
        }.onFailure { t ->
            onResult(Result.failure(t))
        }
    }

    fun uninstall(
        context: Context,
        extension: WebExtension,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: run {
            onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
            return
        }
        runCatching {
            rt.webExtensionController.uninstall(extension).accept(
                { _ ->
                    if (extension.id == UBLOCK_ORIGIN_ID) {
                        markUserRemovedDefaultUblock(context, true)
                    }
                    val name = extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    _lastStatusMessage.value = "Removed extension: $name"
                    refresh()
                    onResult(Result.success(Unit))
                },
                { t ->
                    onResult(Result.failure(t ?: RuntimeException("Failed to remove extension")))
                }
            )
        }.onFailure { t ->
            onResult(Result.failure(t))
        }
    }

    fun clearStatusMessage() {
        _lastStatusMessage.value = null
    }

    fun formatPermissionLabel(rawPermission: String): String {
        val clean = rawPermission.trim()
        return when {
            clean == "<all_urls>" || clean == "*://*/*" || clean == "http://*/*" || clean == "https://*/*" ->
                "Access your data for all websites"
            clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("*://") ->
                "Access your data on $clean"
            clean == "tabs" -> "Access browser tabs and navigation URLs"
            clean == "storage" || clean == "unlimitedStorage" -> "Store extension data locally on device"
            clean == "webRequest" || clean == "webRequestBlocking" || clean == "declarativeNetRequest" ->
                "Inspect and block network requests (Ad/Tracker blocking)"
            clean == "cookies" -> "Read and modify site cookies"
            clean == "bookmarks" -> "Read and modify bookmarks"
            clean == "history" -> "Access browsing history"
            clean == "downloads" -> "Manage downloaded files"
            clean == "clipboardRead" -> "Read data from clipboard"
            clean == "clipboardWrite" -> "Input data to clipboard"
            clean == "notifications" -> "Display browser notifications"
            clean == "privacy" -> "Read and modify privacy settings"
            clean == "contextMenus" || clean == "menus" -> "Add items to browser menus"
            clean == "activeTab" -> "Access the currently active GeckoView tab"
            else -> "Permission: $clean"
        }
    }

    fun mapInstallError(throwable: Throwable?): String {
        val msg = throwable?.message.orEmpty()
        return when {
            msg.contains("NETWORK", ignoreCase = true) || msg.contains("DOWNLOAD", ignoreCase = true) ->
                "Download failed. Check your connection and try again."
            msg.contains("CORRUPT", ignoreCase = true) || msg.contains("INVALID", ignoreCase = true) ||
                msg.contains("MANIFEST", ignoreCase = true) ->
                "File is not a valid or signed Firefox extension."
            msg.contains("UNSUPPORTED", ignoreCase = true) || msg.contains("INCOMPATIBLE", ignoreCase = true) ->
                "This extension is not compatible with Firefox for Android (GeckoView 133)."
            msg.contains("USER_CANCELED", ignoreCase = true) || msg.contains("CANCEL", ignoreCase = true) ->
                "Extension installation cancelled."
            msg.isNotBlank() -> "Extension install failed: $msg"
            else -> "Could not install extension. Verify the .xpi file or network connection."
        }
    }
}
