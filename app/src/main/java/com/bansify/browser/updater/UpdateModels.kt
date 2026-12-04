package com.bansify.browser.updater

/** A newer build found on the release server. */
data class RemoteRelease(
    val versionName: String,
    val apkUrl: String,
    val sha256Url: String?,
    val sizeBytes: Long,
    val releasePageUrl: String
)

/**
 * Everything the "Check for updates" row can show.
 *
 * [Available.fromPlay] decides the only path that is allowed: an app installed by Google
 * Play must be updated through Play (Play policy, Device and Network Abuse), so the Play
 * path opens the listing instead of installing an APK. A sideloaded build may install the
 * verified APK itself.
 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val release: RemoteRelease, val fromPlay: Boolean) : UpdateState
    data class Downloading(val progress: Float) : UpdateState
    /** An APK is downloaded and verified but not installed yet. Survives a restart. */
    data class ReadyToInstall(val version: String, val apkPath: String) : UpdateState
    data class Failed(val message: String) : UpdateState
}
