package com.bansify.browser.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads and installs a sideloaded update — only ever for a build that did not come from
 * Google Play. A Play-installed app must update through Play (Device and Network Abuse
 * policy), so [isInstalledFromPlay] gates every install path.
 *
 * The APK is never trusted: its signing certificate has to match the running app byte for
 * byte, and its version code has to be newer. A tampered file fails both checks and is deleted.
 */
object UpdateInstaller {

    private const val PLAY_PACKAGE = "com.android.vending"

    fun isInstalledFromPlay(context: Context): Boolean {
        val pm = context.packageManager
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(context.packageName)
        }
        return installer == PLAY_PACKAGE
    }

    /** True when the user has allowed this app to install packages. */
    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /** Screen where the user grants "install unknown apps" for this browser. */
    fun unknownSourcesSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Play listing for the app, falling back to the web page when Play is not installed. */
    fun playListingIntent(context: Context): Intent {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (market.resolveActivity(context.packageManager) != null) market else web
    }

    suspend fun download(
        context: Context,
        release: RemoteRelease,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // A stale APK from an earlier attempt must not be installable by mistake.
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, "bansify-${release.versionName}.apk")

            val connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "BansifyBrowser")
            }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0) {
                            val percent = ((copied * 100) / total).toInt()
                            if (percent != lastReported) {
                                lastReported = percent
                                onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            connection.disconnect()

            if (target.length() <= 0L) {
                target.delete()
                error("The downloaded file is empty")
            }
            release.sha256Url?.let { checksumUrl ->
                val expected = fetchChecksum(checksumUrl)
                if (expected != null && !expected.equals(sha256(target), ignoreCase = true)) {
                    target.delete()
                    error("The update file did not match its published checksum")
                }
            }
            target
        }
    }

    /**
     * True only when the APK is signed by the same key as the running app. This is the check
     * that makes self-updating safe: anything else is refused and deleted by the caller.
     */
    fun verifySignature(context: Context, apk: File): Boolean {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNATURES)
            ?: return false
        if (archive.packageName != context.packageName) return false

        @Suppress("DEPRECATION")
        val apkSignatures = archive.signatures ?: return false
        @Suppress("DEPRECATION")
        val selfSignatures = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            .signatures ?: return false

        val apkFingerprints = apkSignatures.map { sha256(it.toByteArray()) }.toSet()
        val selfFingerprints = selfSignatures.map { sha256(it.toByteArray()) }.toSet()
        return apkFingerprints.intersect(selfFingerprints).isNotEmpty()
    }

    fun apkVersionCode(context: Context, apk: File): Long {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(apk.absolutePath, 0) ?: return -1L
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun fetchChecksum(url: String): String? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "BansifyBrowser")
        }
        val text = connection.inputStream.bufferedReader().use { it.readText() }
        connection.disconnect()
        // Accept "abc123", "abc123  filename" and "SHA256 (file) = abc123".
        Regex("[a-fA-F0-9]{64}").find(text)?.value
    }.getOrNull()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
