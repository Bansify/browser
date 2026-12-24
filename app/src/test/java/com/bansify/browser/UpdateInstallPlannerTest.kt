package com.bansify.browser

import com.bansify.browser.updater.ResolvedInstallAction
import com.bansify.browser.updater.ShizukuStatus
import com.bansify.browser.updater.UpdateInstallMethod
import com.bansify.browser.updater.UpdateInstallPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInstallPlannerTest {

    @Test
    fun fromStorageParsesKnownValuesAndDefaultsToAuto() {
        assertEquals(UpdateInstallMethod.AUTO, UpdateInstallMethod.fromStorage("auto"))
        assertEquals(UpdateInstallMethod.SYSTEM_INSTALLER, UpdateInstallMethod.fromStorage("SYSTEM"))
        assertEquals(UpdateInstallMethod.SHIZUKU, UpdateInstallMethod.fromStorage(" shizuku "))
        assertEquals(UpdateInstallMethod.RELEASE_PAGE, UpdateInstallMethod.fromStorage("release_page"))
        assertEquals(UpdateInstallMethod.AUTO, UpdateInstallMethod.fromStorage(null))
        assertEquals(UpdateInstallMethod.AUTO, UpdateInstallMethod.fromStorage("unknown_value"))
    }

    @Test
    fun disabledSelfUpdateAlwaysOpensReleasePage() {
        UpdateInstallMethod.entries.forEach { method ->
            ShizukuStatus.entries.forEach { status ->
                val action = UpdateInstallPlanner.resolve(
                    preferred = method,
                    selfUpdateEnabled = false,
                    canDirectInstall = true,
                    isTvMode = true,
                    shizukuStatus = status
                )
                assertEquals(ResolvedInstallAction.OpenReleasePage, action)
            }
        }
    }

    @Test
    fun releasePageMethodAlwaysOpensReleasePage() {
        ShizukuStatus.entries.forEach { status ->
            val action = UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.RELEASE_PAGE,
                selfUpdateEnabled = true,
                canDirectInstall = true,
                isTvMode = false,
                shizukuStatus = status
            )
            assertEquals(ResolvedInstallAction.OpenReleasePage, action)
        }
    }

    @Test
    fun systemInstallerMethodAlwaysUsesSystemInstaller() {
        ShizukuStatus.entries.forEach { status ->
            val action = UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.SYSTEM_INSTALLER,
                selfUpdateEnabled = true,
                canDirectInstall = false,
                isTvMode = true,
                shizukuStatus = status
            )
            assertEquals(ResolvedInstallAction.UseSystemInstaller, action)
        }
    }

    @Test
    fun shizukuMethodMapsEveryStatusProperly() {
        assertEquals(
            ResolvedInstallAction.UseShizuku,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.SHIZUKU,
                selfUpdateEnabled = true,
                canDirectInstall = true,
                isTvMode = false,
                shizukuStatus = ShizukuStatus.READY
            )
        )
        assertEquals(
            ResolvedInstallAction.RequestShizukuPermission,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.SHIZUKU,
                selfUpdateEnabled = true,
                canDirectInstall = false,
                isTvMode = true,
                shizukuStatus = ShizukuStatus.PERMISSION_REQUIRED
            )
        )
        val notInstalled = UpdateInstallPlanner.resolve(
            preferred = UpdateInstallMethod.SHIZUKU,
            selfUpdateEnabled = true,
            canDirectInstall = false,
            isTvMode = true,
            shizukuStatus = ShizukuStatus.NOT_INSTALLED
        )
        assertTrue(notInstalled is ResolvedInstallAction.ShowError)
        assertTrue((notInstalled as ResolvedInstallAction.ShowError).reason.contains("installed", ignoreCase = true))

        val notRunning = UpdateInstallPlanner.resolve(
            preferred = UpdateInstallMethod.SHIZUKU,
            selfUpdateEnabled = true,
            canDirectInstall = false,
            isTvMode = true,
            shizukuStatus = ShizukuStatus.NOT_RUNNING
        )
        assertTrue(notRunning is ResolvedInstallAction.ShowError)
        assertTrue((notRunning as ResolvedInstallAction.ShowError).reason.contains("running", ignoreCase = true))
    }

    @Test
    fun autoMethodPrefersShizukuOnTvOrWhenDirectInstallBlocked() {
        // TV with Shizuku ready -> prefer Shizuku even if direct install allowed
        assertEquals(
            ResolvedInstallAction.UseShizuku,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.AUTO,
                selfUpdateEnabled = true,
                canDirectInstall = true,
                isTvMode = true,
                shizukuStatus = ShizukuStatus.READY
            )
        )
        // Phone with direct install blocked & Shizuku ready -> use Shizuku
        assertEquals(
            ResolvedInstallAction.UseShizuku,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.AUTO,
                selfUpdateEnabled = true,
                canDirectInstall = false,
                isTvMode = false,
                shizukuStatus = ShizukuStatus.READY
            )
        )
        // Phone with direct install allowed & Shizuku ready -> keep standard system installer
        assertEquals(
            ResolvedInstallAction.UseSystemInstaller,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.AUTO,
                selfUpdateEnabled = true,
                canDirectInstall = true,
                isTvMode = false,
                shizukuStatus = ShizukuStatus.READY
            )
        )
        // Direct install blocked & Shizuku permission required -> request permission
        assertEquals(
            ResolvedInstallAction.RequestShizukuPermission,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.AUTO,
                selfUpdateEnabled = true,
                canDirectInstall = false,
                isTvMode = false,
                shizukuStatus = ShizukuStatus.PERMISSION_REQUIRED
            )
        )
        // Direct install allowed & Shizuku permission required -> use system installer without nagging
        assertEquals(
            ResolvedInstallAction.UseSystemInstaller,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.AUTO,
                selfUpdateEnabled = true,
                canDirectInstall = true,
                isTvMode = true,
                shizukuStatus = ShizukuStatus.PERMISSION_REQUIRED
            )
        )
        // Shizuku stopped/missing -> fall back cleanly to system installer
        assertEquals(
            ResolvedInstallAction.UseSystemInstaller,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.AUTO,
                selfUpdateEnabled = true,
                canDirectInstall = false,
                isTvMode = true,
                shizukuStatus = ShizukuStatus.NOT_RUNNING
            )
        )
        assertEquals(
            ResolvedInstallAction.UseSystemInstaller,
            UpdateInstallPlanner.resolve(
                preferred = UpdateInstallMethod.AUTO,
                selfUpdateEnabled = true,
                canDirectInstall = false,
                isTvMode = true,
                shizukuStatus = ShizukuStatus.NOT_INSTALLED
            )
        )
    }
}
