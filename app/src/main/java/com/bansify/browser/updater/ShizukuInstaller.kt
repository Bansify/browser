package com.bansify.browser.updater

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import com.bansify.browser.BuildConfig
import com.bansify.browser.util.suspendRunCatching
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/**
 * Plain-class wrapper around the official Shizuku API (13.1.5) for checking runtime readiness,
 * requesting permission, and installing a verified APK via [ShizukuInstallerUserService].
 */
class ShizukuInstaller(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE_UPDATE_INSTALL = 7401
        private const val BIND_TIMEOUT_MS = 12_000L
        private const val TAG = "ShizukuInstaller"
    }

    private var permissionListener: Shizuku.OnRequestPermissionResultListener? = null
    private var binderReceivedListener: Shizuku.OnBinderReceivedListener? = null
    private var binderDeadListener: Shizuku.OnBinderDeadListener? = null
    private var activePermissionCallback: ((Boolean) -> Unit)? = null

    fun isShizukuPackageInstalled(): Boolean = try {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(SHIZUKU_PACKAGE, 0)
        }
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        if (t is VirtualMachineError) throw t
        Log.w(TAG, "Unable to query Shizuku package", t)
        false
    }

    fun getStatus(): ShizukuStatus {
        val installed = isShizukuPackageInstalled()
        val binderAlive = try {
            Shizuku.pingBinder()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (t is VirtualMachineError) throw t
            Log.w(TAG, "Shizuku.pingBinder failed", t)
            false
        }
        if (!binderAlive) {
            return if (installed) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
        }
        return try {
            if (Shizuku.isPreV11()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.READY
            } else {
                ShizukuStatus.PERMISSION_REQUIRED
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (t is VirtualMachineError) throw t
            Log.w(TAG, "Shizuku.checkSelfPermission failed", t)
            ShizukuStatus.NOT_RUNNING
        }
    }

    fun registerLifecycleListeners(
        onStatusChanged: () -> Unit,
        onPermissionResult: (Boolean) -> Unit
    ) {
        unregisterListeners()
        val received = Shizuku.OnBinderReceivedListener { onStatusChanged() }
        val dead = Shizuku.OnBinderDeadListener { onStatusChanged() }
        val perm = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_UPDATE_INSTALL) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                onStatusChanged()
                activePermissionCallback?.invoke(granted)
                activePermissionCallback = null
                onPermissionResult(granted)
            }
        }
        binderReceivedListener = received
        binderDeadListener = dead
        permissionListener = perm
        runCatching {
            Shizuku.addBinderReceivedListener(received)
            Shizuku.addBinderDeadListener(dead)
            Shizuku.addRequestPermissionResultListener(perm)
        }.onFailure { t ->
            if (t is CancellationException) throw t
            if (t is VirtualMachineError) throw t
            Log.w(TAG, "Failed registering Shizuku listeners", t)
        }
    }

    fun unregisterListeners() {
        activePermissionCallback = null
        binderReceivedListener?.let { listener ->
            runCatching { Shizuku.removeBinderReceivedListener(listener) }
        }
        binderDeadListener?.let { listener ->
            runCatching { Shizuku.removeBinderDeadListener(listener) }
        }
        permissionListener?.let { listener ->
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
        }
        binderReceivedListener = null
        binderDeadListener = null
        permissionListener = null
    }

    fun requestPermission(onResult: ((Boolean) -> Unit)? = null): Boolean {
        val status = getStatus()
        if (status == ShizukuStatus.READY) {
            onResult?.invoke(true)
            return true
        }
        if (status != ShizukuStatus.PERMISSION_REQUIRED) {
            return false
        }
        return try {
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                // Still trigger the Shizuku prompt; caller handles denial gracefully.
                Log.i(TAG, "Requesting Shizuku permission after prior denial")
            }
            activePermissionCallback = onResult
            Shizuku.requestPermission(REQUEST_CODE_UPDATE_INSTALL)
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (t is VirtualMachineError) throw t
            activePermissionCallback = null
            Log.w(TAG, "Shizuku.requestPermission failed", t)
            false
        }
    }

    /**
     * Binds [ShizukuInstallerUserService], streams [apk] over a read-only [ParcelFileDescriptor],
     * runs `pm install -r -S <sizeBytes>`, and unbinds the service afterward.
     */
    suspend fun installApk(apk: File): Result<Unit> = withContext(Dispatchers.IO) {
        suspendRunCatching {
            check(BuildConfig.SELF_UPDATE_ENABLED) {
                "Self-update is disabled in this build"
            }
            check(apk.exists() && apk.length() > 0L) {
                "Downloaded APK is missing or empty"
            }
            check(getStatus() == ShizukuStatus.READY) {
                "Shizuku is not ready or permission was not granted"
            }

            val serviceDeferred = CompletableDeferred<IShizukuApkInstaller>()
            val isBound = AtomicBoolean(false)
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    val binder = IShizukuApkInstaller.Stub.asInterface(service)
                    if (binder != null) {
                        serviceDeferred.complete(binder)
                    } else {
                        serviceDeferred.completeExceptionally(
                            IllegalStateException("Shizuku returned a null installer binder")
                        )
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    if (!serviceDeferred.isCompleted) {
                        serviceDeferred.completeExceptionally(
                            IllegalStateException("Shizuku installer service disconnected")
                        )
                    }
                }
            }

            val args = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, ShizukuInstallerUserService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shizuku_installer")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE)

            try {
                withContext(Dispatchers.Main) {
                    Shizuku.bindUserService(args, connection)
                    isBound.set(true)
                }

                val service = withTimeoutOrNull(BIND_TIMEOUT_MS) {
                    serviceDeferred.await()
                } ?: error("Timed out connecting to Shizuku installer service")

                val pfd = ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY)
                val exitCode = pfd.use { descriptor ->
                    service.installApk(descriptor, apk.length(), context.packageName)
                }
                if (exitCode != 0) {
                    val detail = runCatching { service.lastError }.getOrNull().orEmpty().trim()
                    error(detail.ifBlank { "Shizuku install failed (exit code $exitCode)" })
                }
            } finally {
                if (isBound.getAndSet(false)) {
                    runCatching {
                        withContext(NonCancellable + Dispatchers.Main) {
                            Shizuku.unbindUserService(args, connection, true)
                        }
                    }.onFailure { t ->
                        if (t is CancellationException) throw t
                        if (t is VirtualMachineError) throw t
                        Log.w(TAG, "Failed unbinding Shizuku UserService", t)
                    }
                }
            }
        }
    }
}
