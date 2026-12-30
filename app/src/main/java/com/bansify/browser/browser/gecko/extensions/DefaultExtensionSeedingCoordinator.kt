package com.bansify.browser.browser.gecko.extensions

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.util.Log
import com.bansify.browser.browser.gecko.ExtensionManager.DefaultExtensionPhase
import com.bansify.browser.browser.gecko.ExtensionManager.DefaultExtensionSpec
import com.bansify.browser.browser.gecko.ExtensionManager.DefaultExtensionStatus
import com.bansify.browser.browser.gecko.GeckoPrefsConfig
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * Coordinates automatic first-launch seeding, offline connectivity retry, AMO API fallback, and
 * explicit user-triggered installs for `ExtensionManager.DEFAULT_EXTENSIONS`.
 */
internal class DefaultExtensionSeedingCoordinator(
    private val defaultExtensions: List<DefaultExtensionSpec>,
    private val prefsStore: ExtensionPrefsStore,
    private val validator: ExtensionPackageValidator,
    private val catalogClient: ExtensionCatalogClient,
    private val ioScope: CoroutineScope,
    private val mainHandlerProvider: () -> Handler,
    private val installedExtensions: () -> List<WebExtension>,
    private val isBusy: () -> Boolean,
    private val setInstalling: (Boolean) -> Unit,
    private val setStatusMessage: (String) -> Unit,
    private val currentRuntime: () -> GeckoRuntime?,
    private val ensureBound: (Context) -> GeckoRuntime?,
    private val appContext: () -> Context?,
    private val onRefresh: () -> Unit
) {
    private val _statuses = MutableStateFlow(
        defaultExtensions.associate { spec ->
            spec.id to DefaultExtensionStatus(spec = spec, phase = DefaultExtensionPhase.PENDING)
        }
    )
    val statuses: StateFlow<Map<String, DefaultExtensionStatus>> = _statuses.asStateFlow()

    private val defaultSeedInFlight = AtomicBoolean(false)
    private val autoApproveDefaultPending = AtomicBoolean(false)
    private val mainHandler by lazy { mainHandlerProvider() }

    @Volatile
    private var expectedDefaultExtId: String? = null

    @Volatile
    private var expectedDefaultUri: String? = null

    @Volatile
    private var networkCallbackRegistered = false

    private var activeNetworkCallback: ConnectivityManager.NetworkCallback? = null

    fun consumeAutoApproveIfMatches(extension: WebExtension): DefaultExtensionSpec? {
        val expectedId = expectedDefaultExtId
        val expectedUri = expectedDefaultUri
        val locationMatchesSeed = !expectedUri.isNullOrBlank() && (
            extension.location == expectedUri ||
                (validator.isAmoInstallUrl(expectedUri) && validator.isAmoInstallUrl(extension.location))
            )
        val spec = defaultExtensions.firstOrNull { it.id == extension.id } ?: return null
        if (extension.id == expectedId &&
            locationMatchesSeed &&
            autoApproveDefaultPending.compareAndSet(true, false)
        ) {
            expectedDefaultExtId = null
            expectedDefaultUri = null
            return spec
        }
        return null
    }

    private fun isLowMemoryAutoSeedBlocked(context: Context): Boolean {
        val (totalRamBytes, isLowRam) = GeckoRuntimeProvider.readDeviceMemory(context.applicationContext)
        return GeckoPrefsConfig.shouldUseLowMemoryProfile(totalRamBytes, isLowRam)
    }

    fun hasPendingDefaultExtensions(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (isLowMemoryAutoSeedBlocked(appCtx)) return false
        val installedIds = installedExtensions().mapTo(HashSet()) { it.id }
        return defaultExtensions.any { spec ->
            !prefsStore.isDefaultRemovedByUser(appCtx, spec.id) &&
                spec.id !in installedIds &&
                (currentRuntime() != null || !prefsStore.isDefaultSeeded(appCtx, spec.id))
        }
    }

    fun scheduleWarmup(context: Context) {
        val appCtx = context.applicationContext
        if (GeckoRuntimeProvider.shouldSkipEagerPrewarm(appCtx)) return
        if (!hasPendingDefaultExtensions(appCtx)) return
        if (!catalogClient.isNetworkAvailable(appCtx)) {
            updatePendingStatuses(
                appCtx = appCtx,
                phase = DefaultExtensionPhase.WAITING_FOR_NETWORK,
                errorMessage = "Waiting for internet connection to install automatically"
            )
            registerConnectivityRetryIfNeeded(appCtx)
            return
        }
        runCatching { ensureBound(appCtx) }
    }

    fun syncStatuses(appCtx: Context, installed: List<WebExtension>) {
        val byId = installed.associateBy { it.id }
        val currentMap = _statuses.value
        val next = defaultExtensions.associate { spec ->
            val ext = byId[spec.id]
            val existing = currentMap[spec.id]
            val status = when {
                ext != null -> DefaultExtensionStatus(
                    spec = spec,
                    phase = DefaultExtensionPhase.INSTALLED,
                    installedExtension = ext
                )
                prefsStore.isDefaultRemovedByUser(appCtx, spec.id) -> DefaultExtensionStatus(
                    spec = spec,
                    phase = DefaultExtensionPhase.REMOVED_BY_USER
                )
                existing?.phase == DefaultExtensionPhase.INSTALLING ||
                    existing?.phase == DefaultExtensionPhase.WAITING_FOR_NETWORK ||
                    existing?.phase == DefaultExtensionPhase.FAILED -> existing
                else -> DefaultExtensionStatus(
                    spec = spec,
                    phase = DefaultExtensionPhase.PENDING
                )
            }
            spec.id to status
        }
        _statuses.value = next
    }

    fun seedIfNeeded(runtime: GeckoRuntime) {
        val ctx = appContext() ?: return
        if (isLowMemoryAutoSeedBlocked(ctx)) {
            unregisterConnectivityRetry()
            syncStatuses(ctx, installedExtensions())
            return
        }
        val specsToCheck = defaultExtensions.filter { !prefsStore.isDefaultRemovedByUser(ctx, it.id) }
        if (specsToCheck.isEmpty()) {
            unregisterConnectivityRetry()
            syncStatuses(ctx, installedExtensions())
            return
        }
        if (!defaultSeedInFlight.compareAndSet(false, true)) return

        runCatching {
            runtime.webExtensionController.list().accept(
                { existing ->
                    val existingList = existing?.filterNotNull().orEmpty()
                    val existingById = existingList.associateBy { it.id }
                    val pendingSpecs = specsToCheck.filter { spec ->
                        if (existingById[spec.id] != null) {
                            prefsStore.markDefaultSeeded(ctx, spec.id)
                            false
                        } else {
                            true
                        }
                    }
                    syncStatuses(ctx, existingList)
                    if (pendingSpecs.isEmpty()) {
                        unregisterConnectivityRetry()
                        defaultSeedInFlight.set(false)
                        onRefresh()
                        return@accept
                    }
                    if (!catalogClient.isNetworkAvailable(ctx)) {
                        pendingSpecs.forEach { spec ->
                            updateStatus(
                                spec = spec,
                                phase = DefaultExtensionPhase.WAITING_FOR_NETWORK,
                                errorMessage = "Connect to the internet to install automatically"
                            )
                        }
                        registerConnectivityRetryIfNeeded(ctx)
                        defaultSeedInFlight.set(false)
                        return@accept
                    }
                    if (isBusy()) {
                        defaultSeedInFlight.set(false)
                        return@accept
                    }
                    installQueue(runtime, ctx, pendingSpecs, 0)
                },
                { _ -> defaultSeedInFlight.set(false) }
            )
        }.onFailure {
            defaultSeedInFlight.set(false)
        }
    }

    fun installExplicit(
        context: Context,
        spec: DefaultExtensionSpec,
        onResult: (Result<WebExtension>) -> Unit
    ) {
        val appCtx = context.applicationContext
        if (isBusy()) {
            onResult(Result.failure(IllegalStateException("Another extension installation is already in progress.")))
            return
        }
        val rt = ensureBound(appCtx)
        if (rt == null) {
            val msg = "Firefox engine failed to start. Check device compatibility."
            setStatusMessage(msg)
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }
        if (!catalogClient.isNetworkAvailable(appCtx)) {
            val msg = "Connect to the internet to install ${spec.name}."
            updateStatus(spec, DefaultExtensionPhase.WAITING_FOR_NETWORK, errorMessage = msg)
            registerConnectivityRetryIfNeeded(appCtx)
            setStatusMessage(msg)
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }
        prefsStore.markDefaultRemovedByUser(appCtx, spec.id, false)
        syncStatuses(appCtx, installedExtensions())
        setInstalling(true)
        updateStatus(spec, DefaultExtensionPhase.INSTALLING)

        ioScope.launch {
            val preferredUrl = catalogClient.resolveAmoApiXpiUrl(spec.amoSlug) ?: spec.downloadUrl
            mainHandler.post {
                beginAutoApprovedInstall(rt, spec, preferredUrl) { ext, throwable ->
                    setInstalling(false)
                    if (ext != null) {
                        ensureEnabledByDefault(rt, ext) { finalExt ->
                            prefsStore.markDefaultRemovedByUser(appCtx, spec.id, false)
                            prefsStore.markDefaultSeeded(appCtx, spec.id)
                            updateStatus(spec, DefaultExtensionPhase.INSTALLED, installedExtension = finalExt)
                            setStatusMessage("Installed default extension: ${spec.name}")
                            onRefresh()
                            onResult(Result.success(finalExt))
                        }
                    } else {
                        val friendly = if (throwable != null) {
                            validator.mapInstallError(throwable)
                        } else {
                            "Could not install ${spec.name}."
                        }
                        updateStatus(spec, DefaultExtensionPhase.FAILED, errorMessage = friendly)
                        setStatusMessage(friendly)
                        val err = if (throwable != null) {
                            IllegalStateException(friendly, throwable)
                        } else {
                            IllegalStateException(friendly)
                        }
                        onResult(Result.failure(err))
                    }
                }
            }
        }
    }

    private fun installQueue(
        runtime: GeckoRuntime,
        ctx: Context,
        queue: List<DefaultExtensionSpec>,
        index: Int
    ) {
        if (index >= queue.size) {
            defaultSeedInFlight.set(false)
            val stillNeedsNetwork = _statuses.value.values.any {
                it.phase == DefaultExtensionPhase.WAITING_FOR_NETWORK
            }
            if (!stillNeedsNetwork) unregisterConnectivityRetry()
            onRefresh()
            return
        }
        val spec = queue[index]
        if (prefsStore.isDefaultRemovedByUser(ctx, spec.id)) {
            updateStatus(spec, DefaultExtensionPhase.REMOVED_BY_USER)
            installQueue(runtime, ctx, queue, index + 1)
            return
        }
        if (isBusy()) {
            defaultSeedInFlight.set(false)
            mainHandler.postDelayed({ if (currentRuntime() === runtime) seedIfNeeded(runtime) }, 1_200L)
            return
        }
        attemptAutoInstall(runtime, ctx, spec, spec.downloadUrl, allowApiFallback = true) {
            installQueue(runtime, ctx, queue, index + 1)
        }
    }

    private fun attemptAutoInstall(
        runtime: GeckoRuntime,
        ctx: Context,
        spec: DefaultExtensionSpec,
        installUrl: String,
        allowApiFallback: Boolean,
        onFinished: () -> Unit
    ) {
        mainHandler.post {
            if (isBusy()) {
                updateStatus(spec, DefaultExtensionPhase.PENDING)
                defaultSeedInFlight.set(false)
                mainHandler.postDelayed({ if (currentRuntime() === runtime) seedIfNeeded(runtime) }, 1_200L)
                return@post
            }
            updateStatus(spec, DefaultExtensionPhase.INSTALLING)
            beginAutoApprovedInstall(runtime, spec, installUrl) { ext, throwable ->
                if (ext != null) {
                    ensureEnabledByDefault(runtime, ext) { finalExt ->
                        prefsStore.markDefaultRemovedByUser(ctx, spec.id, false)
                        prefsStore.markDefaultSeeded(ctx, spec.id)
                        updateStatus(spec, DefaultExtensionPhase.INSTALLED, installedExtension = finalExt)
                        Log.i(TAG, "Default extension auto-installed (${finalExt.id})")
                        onRefresh()
                        onFinished()
                    }
                } else {
                    handleAutoInstallFailure(runtime, ctx, spec, throwable, allowApiFallback, onFinished)
                }
            }
        }
    }

    private fun beginAutoApprovedInstall(
        runtime: GeckoRuntime,
        spec: DefaultExtensionSpec,
        installUrl: String,
        onDone: (WebExtension?, Throwable?) -> Unit
    ) {
        expectedDefaultExtId = spec.id
        expectedDefaultUri = installUrl
        autoApproveDefaultPending.set(true)
        fun clearExpected() {
            expectedDefaultExtId = null
            expectedDefaultUri = null
            autoApproveDefaultPending.set(false)
        }
        runCatching {
            runtime.webExtensionController.install(installUrl).accept(
                { ext -> clearExpected(); onDone(ext, null) },
                { t -> clearExpected(); onDone(null, t) }
            )
        }.onFailure { t ->
            clearExpected()
            onDone(null, t)
        }
    }

    private fun handleAutoInstallFailure(
        runtime: GeckoRuntime,
        ctx: Context,
        spec: DefaultExtensionSpec,
        throwable: Throwable?,
        allowApiFallback: Boolean,
        onFinished: () -> Unit
    ) {
        if (!catalogClient.isNetworkAvailable(ctx)) {
            updateStatus(
                spec,
                DefaultExtensionPhase.WAITING_FOR_NETWORK,
                errorMessage = "Waiting for internet connection to install automatically"
            )
            registerConnectivityRetryIfNeeded(ctx)
            onFinished()
            return
        }
        if (allowApiFallback) {
            ioScope.launch {
                val resolvedUrl = catalogClient.resolveAmoApiXpiUrl(spec.amoSlug)
                if (!resolvedUrl.isNullOrBlank() && resolvedUrl != spec.downloadUrl) {
                    attemptAutoInstall(runtime, ctx, spec, resolvedUrl, allowApiFallback = false, onFinished)
                } else {
                    Log.w(TAG, "Default extension ${spec.id} install failed", throwable)
                    updateStatus(spec, DefaultExtensionPhase.FAILED, errorMessage = validator.mapInstallError(throwable))
                    onFinished()
                }
            }
        } else {
            Log.w(TAG, "Default extension ${spec.id} install failed after AMO API fallback", throwable)
            updateStatus(spec, DefaultExtensionPhase.FAILED, errorMessage = validator.mapInstallError(throwable))
            onFinished()
        }
    }

    private fun ensureEnabledByDefault(
        runtime: GeckoRuntime,
        extension: WebExtension,
        onComplete: (WebExtension) -> Unit
    ) {
        if (extension.metaData?.enabled != false) {
            onComplete(extension)
            return
        }
        runCatching {
            runtime.webExtensionController
                .enable(extension, WebExtensionController.EnableSource.USER)
                .accept(
                    { updated -> onComplete(updated ?: extension) },
                    { _ -> onComplete(extension) }
                )
        }.onFailure { onComplete(extension) }
    }

    private fun updateStatus(
        spec: DefaultExtensionSpec,
        phase: DefaultExtensionPhase,
        installedExtension: WebExtension? = null,
        errorMessage: String? = null
    ) {
        val current = _statuses.value.toMutableMap()
        current[spec.id] = DefaultExtensionStatus(spec, phase, installedExtension, errorMessage)
        _statuses.value = current
    }

    private fun updatePendingStatuses(
        appCtx: Context,
        phase: DefaultExtensionPhase,
        errorMessage: String? = null
    ) {
        val installedIds = installedExtensions().mapTo(HashSet()) { it.id }
        val current = _statuses.value.toMutableMap()
        defaultExtensions.forEach { spec ->
            if (spec.id !in installedIds && !prefsStore.isDefaultRemovedByUser(appCtx, spec.id)) {
                current[spec.id] = DefaultExtensionStatus(spec, phase, errorMessage = errorMessage)
            }
        }
        _statuses.value = current
    }

    private fun registerConnectivityRetryIfNeeded(context: Context) {
        if (networkCallbackRegistered) return
        val appCtx = context.applicationContext
        runCatching {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    mainHandler.post {
                        val rt = currentRuntime()
                        when {
                            rt != null -> seedIfNeeded(rt)
                            hasPendingDefaultExtensions(appCtx) -> ensureBound(appCtx)
                            else -> unregisterConnectivityRetry()
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            activeNetworkCallback = callback
            networkCallbackRegistered = true
        }
    }

    private fun unregisterConnectivityRetry() {
        val cb = activeNetworkCallback ?: return
        activeNetworkCallback = null
        networkCallbackRegistered = false
        val appCtx = appContext() ?: return
        runCatching {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        }
    }

    companion object {
        private const val TAG = "ExtensionSeeding"
    }
}
