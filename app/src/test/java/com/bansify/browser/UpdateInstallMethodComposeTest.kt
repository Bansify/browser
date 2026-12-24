package com.bansify.browser

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bansify.browser.ui.screens.settings.UpdateInstallMethodSelector
import com.bansify.browser.updater.ShizukuStatus
import com.bansify.browser.updater.UpdateInstallMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class UpdateInstallMethodComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allFourMethodChipsRenderAndInvokeCallback() {
        var picked: UpdateInstallMethod? = null
        composeRule.setContent {
            MaterialTheme {
                UpdateInstallMethodSelector(
                    selectedMethod = UpdateInstallMethod.AUTO,
                    shizukuStatus = ShizukuStatus.READY,
                    onSelectMethod = { picked = it },
                    onRequestShizukuPermission = {}
                )
            }
        }

        composeRule.onNodeWithTag("update_install_method_auto").assertIsDisplayed()
        composeRule.onNodeWithTag("update_install_method_system").assertIsDisplayed()
        composeRule.onNodeWithTag("update_install_method_shizuku").assertIsDisplayed()
        composeRule.onNodeWithTag("update_install_method_release_page").assertIsDisplayed()
        composeRule.onNodeWithText("Shizuku: Ready").assertIsDisplayed()
        composeRule.onNodeWithTag("update_shizuku_grant_button").assertDoesNotExist()

        composeRule.onNodeWithTag("update_install_method_shizuku").performClick()
        assertEquals(UpdateInstallMethod.SHIZUKU, picked)
    }

    @Test
    fun grantPermissionButtonAppearsOnlyWhenPermissionRequired() {
        var requested = false
        composeRule.setContent {
            MaterialTheme {
                UpdateInstallMethodSelector(
                    selectedMethod = UpdateInstallMethod.SHIZUKU,
                    shizukuStatus = ShizukuStatus.PERMISSION_REQUIRED,
                    onSelectMethod = {},
                    onRequestShizukuPermission = { requested = true },
                    compact = true
                )
            }
        }

        composeRule.onNodeWithText("Shizuku: Permission needed").assertIsDisplayed()
        composeRule.onNodeWithTag("update_shizuku_grant_button").assertIsDisplayed().performClick()
        assertTrue(requested)
    }
}
