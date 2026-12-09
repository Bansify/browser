package com.bansify.browser.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.bansify.browser.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Downloads a release APK into app-specific external files storage (falling back to cache dir),
 * verifies its expected byte size, optional SHA-256 checksum, and signing certificate, and hands
 * it to the system package installer via [FileProvider].
 */
object UpdateInstaller {

    private val PLAY_INSTALLERS = setOf(
        "com.android.vending",
        "com.google.android.feedback"
    )

    fun isInstalledFromPlay(context: Context): Boolean = runCatching {
        val pkg = context.packageName
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(pkg)
        }
        installer in PLAY_INSTALLERS
    }.getOrDefault(false)

    private fun resolveUpdatesDirectory(context: Context): File {
        val externalDir = runCatching { context.getExternalFilesDir("updates") }.getOrNull()
        val dir = if (externalDir != null && (externalDir.exists() || externalDir.mkdirs())) {
            externalDir
        } else {
            File(context.cacheDir, "updates").apply { mkdirs() }
        }
        return dir
    }

    suspend fun download(
        context: Context,
        release: RemoteRelease,
        onProgress: (progress: Float, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!BuildConfig.SELF_UPDATE_ENABLED) {
                error("Self-update is disabled in this build")
            }
            if (release.apkUrl.isBlank()) {
                error("Release has no matching APK asset for this build variant")
            }

            val dir = resolveUpdatesDirectory(context)
            val variantSuffix = if (release.isDebugAsset) "Debug" else "Release"
            val target = File(dir, "BansifyBrowser-v${release.versionName}-$variantSuffix.apk")
            val partFile = File(dir, "${target.name}.part")
            dir.listFiles()?.forEach { file ->
                if (file != target && file != partFile) {
                    runCatching { file.delete() }
                }
            }

            val expectedSha = release.sha256Url?.let { fetchExpectedSha256(it) }

            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "BansifyBrowser/${BuildConfig.VERSION_NAME}")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            try {
                if (conn.responseCode !in 200..299) {
                    error("Download server returned HTTP ${conn.responseCode}")
                }
                val contentLen = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            downloaded += n
                            val progress = if (contentLen > 0) {
                                (downloaded.toFloat() / contentLen).coerceIn(0f, 1f)
                            } else {
                                0.5f
                            }
                            onProgress(progress, downloaded, contentLen)
                        }
                        output.fd.sync()
                    }
                }
            } catch (ce: CancellationException) {
                partFile.delete()
                throw ce
            } catch (t: Throwable) {
                partFile.delete()
                throw t
            } finally {
                conn.disconnect()
            }

            // 1. Verify downloaded file size matches expected size from GitHub release metadata
            if (release.sizeBytes > 0L && partFile.length() != release.sizeBytes) {
                val actualLen = partFile.length()
                partFile.delete()
                error("Corrupt or incomplete download ($actualLen of ${release.sizeBytes} bytes)")
            }
            if (partFile.length() <= 0L) {
                partFile.delete()
                error("Downloaded APK file is empty")
            }

            // 2. Verify SHA-256 checksum when sidecar .sha256 is published
            if (expectedSha != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha, ignoreCase = true)) {
                    partFile.delete()
                    error("SHA-256 checksum mismatch for downloaded APK")
                }
            }

            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }
            target
        }
    }

    private fun fetchExpectedSha256(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode != 200) return null
            val token = conn.inputStream.bufferedReader().use { it.readText() }
                .trim()
                .split(Regex("\\s+"))
                .firstOrNull()
            token?.takeIf { it.length == 64 && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' } }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /**
     * Checks that [apk] is a valid package archive for this applicationId and is signed with the
     * exact same certificate as the running app so a tampered or mismatched asset is rejected.
     */
    fun verifySignature(context: Context, apk: File): Boolean = runCatching {
        if (!apk.exists() || apk.length() <= 0L) return false
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flag) ?: return false
        if (archive.packageName != context.packageName) return false
        val installed = pm.getPackageInfo(context.packageName, flag)
        val aSigs = signaturesOf(archive)
        val bSigs = signaturesOf(installed)
        aSigs.isNotEmpty() && aSigs == bSigs
    }.getOrDefault(false)

    /** Reads the archive's versionCode (`0` if unreadable). */
    fun apkVersionCode(context: Context, apk: File): Long = runCatching {
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0) ?: return 0L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }.getOrDefault(0L)

    private fun signaturesOf(info: android.content.pm.PackageInfo): Set<String> {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val s = info.signingInfo ?: return emptySet()
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return raw.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, context.packageName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }
}
