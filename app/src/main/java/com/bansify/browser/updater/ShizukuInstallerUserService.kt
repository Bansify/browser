package com.bansify.browser.updater

import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.annotation.Keep
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService that installs an already-verified APK by streaming bytes from
 * a [ParcelFileDescriptor] directly into `pm install -r -S <sizeBytes>`.
 *
 * Uses [ProcessBuilder] with an explicit argument list (no shell invocation) and validates
 * `installerPackage` strictly so filenames or untrusted inputs can never inject commands.
 */
@Keep
class ShizukuInstallerUserService : IShizukuApkInstaller.Stub() {

    @Volatile
    private var lastError: String = ""

    override fun installApk(
        pfd: ParcelFileDescriptor?,
        sizeBytes: Long,
        installerPackage: String?
    ): Int {
        lastError = ""
        if (pfd == null) {
            lastError = "Missing APK file descriptor"
            return -1
        }
        if (sizeBytes <= 0L || sizeBytes > MAX_APK_BYTES) {
            runCatching { pfd.close() }
            lastError = "Invalid APK size: $sizeBytes bytes"
            return -2
        }

        val command = buildList {
            add("pm")
            add("install")
            add("-r")
            val sanitizedInstaller = installerPackage?.trim().orEmpty()
            if (sanitizedInstaller.isNotEmpty() && SAFE_PACKAGE_REGEX.matches(sanitizedInstaller)) {
                add("-i")
                add(sanitizedInstaller)
            }
            add("-S")
            add(sizeBytes.toString())
        }

        val process = try {
            ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (t is VirtualMachineError) throw t
            runCatching { pfd.close() }
            lastError = "Failed to start pm install: ${t.message.orEmpty().ifBlank { t.javaClass.simpleName }}"
            Log.e(TAG, lastError, t)
            return -3
        }

        val outputBuffer = ByteArrayOutputStream()
        val readerThread = Thread {
            try {
                process.inputStream.use { input ->
                    val buf = ByteArray(4 * 1024)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        val remaining = MAX_OUTPUT_BYTES - total
                        if (remaining > 0) {
                            val toWrite = minOf(n, remaining)
                            outputBuffer.write(buf, 0, toWrite)
                            total += toWrite
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (t is VirtualMachineError) throw t
                Log.w(TAG, "Error draining pm install output", t)
            }
        }.apply {
            isDaemon = true
            name = "ShizukuPmOutputReader"
            start()
        }

        try {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { apkStream ->
                process.outputStream.use { pmStdin ->
                    val buf = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = apkStream.read(buf)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_APK_BYTES) {
                            process.destroy()
                            lastError = "APK stream exceeded maximum allowed size"
                            return -4
                        }
                        pmStdin.write(buf, 0, read)
                    }
                    pmStdin.flush()
                }
            }

            val exitCode = process.waitFor()
            readerThread.join(OUTPUT_JOIN_TIMEOUT_MS)
            val outputText = outputBuffer.toString(Charsets.UTF_8.name()).trim()
            if (exitCode != 0) {
                lastError = outputText.ifBlank { "pm install exited with code $exitCode" }
                Log.w(TAG, "Shizuku pm install failed ($exitCode): $lastError")
            }
            return exitCode
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (t is VirtualMachineError) throw t
            runCatching { process.destroy() }
            readerThread.join(OUTPUT_JOIN_TIMEOUT_MS)
            val outputText = outputBuffer.toString(Charsets.UTF_8.name()).trim()
            lastError = outputText.ifBlank {
                t.message.orEmpty().ifBlank { "Shizuku install failed (${t.javaClass.simpleName})" }
            }
            Log.e(TAG, "Shizuku installApk exception", t)
            return -5
        }
    }

    override fun getLastError(): String = lastError

    override fun destroy() {
        exitProcess(0)
    }

    companion object {
        private const val TAG = "ShizukuInstallerSvc"
        private const val MAX_APK_BYTES = 180L * 1024L * 1024L
        private const val MAX_OUTPUT_BYTES = 16 * 1024
        private const val OUTPUT_JOIN_TIMEOUT_MS = 3_000L
        private val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]{1,128}$")
    }
}
