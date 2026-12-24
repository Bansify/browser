package com.bansify.browser.updater

/**
 * User-selectable strategy for installing downloaded Bansify Browser updates.
 *
 * Especially useful on Android TV boxes and restricted OEM ROMs where direct
 * "Install unknown apps" / PackageInstaller is blocked and users run Shizuku instead.
 */
enum class UpdateInstallMethod(val storageKey: String) {
    AUTO("auto"),
    SYSTEM_INSTALLER("system"),
    SHIZUKU("shizuku"),
    RELEASE_PAGE("release_page");

    companion object {
        fun fromStorage(raw: String?): UpdateInstallMethod =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

/** Live runtime availability of the Shizuku privileged service. */
enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY
}

/** Pure outcome computed by [UpdateInstallPlanner.resolve]. */
sealed interface ResolvedInstallAction {
    data object UseSystemInstaller : ResolvedInstallAction
    data object UseShizuku : ResolvedInstallAction
    data object RequestShizukuPermission : ResolvedInstallAction
    data object OpenReleasePage : ResolvedInstallAction
    data class ShowError(val reason: String) : ResolvedInstallAction
}

/**
 * Pure, JVM unit-testable decision table for choosing how an update APK is installed.
 */
object UpdateInstallPlanner {

    fun resolve(
        preferred: UpdateInstallMethod,
        selfUpdateEnabled: Boolean,
        canDirectInstall: Boolean,
        isTvMode: Boolean,
        shizukuStatus: ShizukuStatus
    ): ResolvedInstallAction {
        if (!selfUpdateEnabled || preferred == UpdateInstallMethod.RELEASE_PAGE) {
            return ResolvedInstallAction.OpenReleasePage
        }

        return when (preferred) {
            UpdateInstallMethod.SYSTEM_INSTALLER -> ResolvedInstallAction.UseSystemInstaller

            UpdateInstallMethod.SHIZUKU -> when (shizukuStatus) {
                ShizukuStatus.READY -> ResolvedInstallAction.UseShizuku
                ShizukuStatus.PERMISSION_REQUIRED -> ResolvedInstallAction.RequestShizukuPermission
                ShizukuStatus.NOT_INSTALLED -> ResolvedInstallAction.ShowError(
                    "Shizuku isn't installed on this device. Install Shizuku or pick another update method."
                )
                ShizukuStatus.NOT_RUNNING -> ResolvedInstallAction.ShowError(
                    "Shizuku isn't running. Start the Shizuku service or switch to Auto / System."
                )
            }

            UpdateInstallMethod.AUTO -> when {
                shizukuStatus == ShizukuStatus.READY && (!canDirectInstall || isTvMode) -> {
                    ResolvedInstallAction.UseShizuku
                }
                !canDirectInstall && shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED -> {
                    ResolvedInstallAction.RequestShizukuPermission
                }
                else -> ResolvedInstallAction.UseSystemInstaller
            }

            UpdateInstallMethod.RELEASE_PAGE -> ResolvedInstallAction.OpenReleasePage
        }
    }
}
