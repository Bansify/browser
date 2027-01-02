package com.bansify.browser

import com.bansify.browser.ui.screens.BANSIFY_ACCOUNT_DELETION_URL
import com.bansify.browser.ui.screens.BANSIFY_PRIVACY_POLICY_URL
import com.bansify.browser.ui.screens.BANSIFY_TERMS_URL
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayStoreReadinessTest {

    @Test
    fun legalUrls_useHttpsOnBansifyDomain() {
        assertTrue(BANSIFY_PRIVACY_POLICY_URL.startsWith("https://browser.bansify.com/"))
        assertTrue(BANSIFY_TERMS_URL.startsWith("https://browser.bansify.com/"))
        assertTrue(BANSIFY_ACCOUNT_DELETION_URL.startsWith("https://browser.bansify.com/"))
        assertTrue(BANSIFY_ACCOUNT_DELETION_URL.contains("#account-deletion"))
    }

    @Test
    fun fastlanePlayMetadata_meetsCharacterLimits() {
        val root = findRepoRoot()
        val dir = File(root, "fastlane/metadata/android/en-US")
        val title = File(dir, "title.txt").readText().trim()
        val shortDesc = File(dir, "short_description.txt").readText().trim()
        val fullDesc = File(dir, "full_description.txt").readText().trim()

        assertTrue("title must be <= 30 chars (was ${title.length})", title.length in 1..30)
        assertTrue("short description must be <= 80 chars (was ${shortDesc.length})", shortDesc.length in 1..80)
        assertTrue("full description must be <= 4000 chars (was ${fullDesc.length})", fullDesc.length in 1..4000)
        assertFalse("title must not be ALL CAPS", title == title.uppercase())
        assertTrue("full description should clarify history privacy", fullDesc.contains("History is never synced", ignoreCase = true))
    }

    @Test
    fun playStoreManifestStripper_removesSelfUpdateAndShizukuOnly() {
        val sampleManifest = """
            <manifest>
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
                <queries>
                    <package android:name="moe.shizuku.privileged.api" />
                </queries>
                <application>
                    <provider
                        android:name="androidx.core.content.FileProvider"
                        android:authorities="com.bansify.browser.fileprovider"
                        android:exported="false" />
                    <provider
                        android:name="rikka.shizuku.ShizukuProvider"
                        android:authorities="com.bansify.browser.shizuku"
                        android:enabled="true"
                        android:exported="true"
                        android:multiprocess="false"
                        android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" />
                </application>
            </manifest>
        """.trimIndent()

        val stripped = sampleManifest
            .replace(Regex("""\s*<uses-permission\s+android:name="android\.permission\.REQUEST_INSTALL_PACKAGES"\s*/>"""), "")
            .replace(Regex("""\s*<package\s+android:name="moe\.shizuku\.privileged\.api"\s*/>"""), "")
            .replace(Regex("""\s*<provider\b[^>]*android:name="rikka\.shizuku\.ShizukuProvider"[^>]*/>""", RegexOption.DOT_MATCHES_ALL), "")

        assertFalse(stripped.contains("REQUEST_INSTALL_PACKAGES"))
        assertFalse(stripped.contains("moe.shizuku.privileged.api"))
        assertFalse(stripped.contains("ShizukuProvider"))
        assertTrue(stripped.contains("android.permission.INTERNET"))
        assertTrue(stripped.contains("androidx.core.content.FileProvider"))
    }

    @Test
    fun androidManifest_marksOptionalHardwareFeaturesNotRequired() {
        val root = findRepoRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        listOf(
            "android.hardware.camera",
            "android.hardware.microphone",
            "android.hardware.location.gps"
        ).forEach { feature ->
            val pattern = Regex(
                """<uses-feature\s+[^>]*android:name="$feature"\s+[^>]*android:required="false"\s*/>"""
            )
            assertTrue("Expected optional uses-feature for $feature", pattern.containsMatchIn(manifest))
        }
    }

    @Test
    fun playManagedUpdatePaths_routeToPlayStoreAndHideSelfUpdateControls() {
        val root = findRepoRoot()
        val vm = File(root, "app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelUpdates.kt").readText()
        val updateSection = File(root, "app/src/main/java/com/bansify/browser/ui/screens/settings/UpdateSection.kt").readText()
        val updateSheet = File(root, "app/src/main/java/com/bansify/browser/ui/components/UpdateAvailableSheet.kt").readText()
        val alertsCard = File(root, "app/src/main/java/com/bansify/browser/ui/screens/BrowserAlertsUpdateCard.kt").readText()
        val alertsScreen = File(root, "app/src/main/java/com/bansify/browser/ui/screens/BrowserAlertsScreen.kt").readText()

        assertTrue(vm.contains("internal fun BrowserViewModel.isPlayManagedUpdates()"))
        assertTrue(vm.contains("!BuildConfig.SELF_UPDATE_ENABLED || UpdateInstaller.isInstalledFromPlay(getApplication())"))
        assertTrue(updateSection.contains("val isPlayManaged = fromPlay || !selfUpdateEnabled"))
        assertTrue(updateSection.contains("if (!isPlayManaged)"))
        assertTrue(updateSheet.contains("val isPlayManaged = !BuildConfig.SELF_UPDATE_ENABLED"))
        assertTrue(updateSheet.contains("isPlayManaged -> stringResource(R.string.update_action_open_play)"))
        assertTrue(alertsCard.contains("val isPlayManaged = !BuildConfig.SELF_UPDATE_ENABLED"))
        assertTrue(alertsScreen.contains("if (BuildConfig.SELF_UPDATE_ENABLED)"))
    }

    @Test
    fun playStoreWorkflow_buildsOneAabTwoApksTagsAndPublishesNoRelease() {
        val root = findRepoRoot()
        val workflow = File(root, ".github/workflows/build_playstore_aab.yml").readText()

        assertTrue(workflow.contains("workflow_dispatch:"))
        assertTrue(workflow.contains("./gradlew bundleRelease"))
        assertTrue(workflow.contains("./gradlew assembleRelease verifyReleaseApkSize"))
        assertTrue(workflow.contains("-PselfUpdateEnabled=false"))
        assertTrue(workflow.contains("-PuniversalApk=false"))
        assertTrue(workflow.contains("TAG_NAME=\"play-v\${V_NAME}\""))
        assertTrue(workflow.contains("git push origin \"refs/tags/\${TAG_NAME}\""))
        assertTrue(workflow.contains("actions/upload-artifact@v4"))
        assertFalse(workflow.contains("softprops/action-gh-release"))
        assertFalse(workflow.contains("self_update_enabled:"))
    }

    private fun findRepoRoot(): File {
        var cur: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (cur != null) {
            if (File(cur, "fastlane/metadata/android/en-US/title.txt").exists()) {
                return cur
            }
            cur = cur.parentFile
        }
        return File("..").absoluteFile
    }
}
