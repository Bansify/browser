package com.bansify.browser

import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.UserAgentUtils
import com.bansify.browser.data.GeckoEtpLevel
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

/**
 * Phase 1 safety-net contract tests locking repository-wide invariants from AGENTS.md
 * before decomposing any legacy monoliths in Phases 2–4.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchitectureInvariantsContractTest {

    private fun appFile(relativeFromApp: String): File =
        File(relativeFromApp).takeIf { it.exists() }
            ?: File("app/$relativeFromApp").also {
                assertTrue("Expected file not found: $relativeFromApp", it.exists())
            }

    private fun parseExcludes(parent: Element): Set<Pair<String, String>> {
        val nodes = parent.getElementsByTagName("exclude")
        return buildSet {
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as Element
                add(el.getAttribute("domain") to el.getAttribute("path"))
            }
        }
    }

    @Test
    fun backupRulesAndDataExtractionRulesExcludeAllSensitiveStoresWithFullParity() {
        val factory = DocumentBuilderFactory.newInstance()
        val backupDoc = factory.newDocumentBuilder().parse(appFile("src/main/res/xml/backup_rules.xml"))
        val extractDoc = factory.newDocumentBuilder().parse(appFile("src/main/res/xml/data_extraction_rules.xml"))

        val autoBackup = parseExcludes(backupDoc.documentElement)
        val cloudBackup = parseExcludes(
            extractDoc.getElementsByTagName("cloud-backup").item(0) as Element
        )
        val deviceTransfer = parseExcludes(
            extractDoc.getElementsByTagName("device-transfer").item(0) as Element
        )

        val required = setOf(
            "database" to "bansify_browser.db",
            "database" to "bansify_browser.db-shm",
            "database" to "bansify_browser.db-wal",
            "file" to "datastore/bansify_account_store.preferences_pb",
            "file" to "datastore/bansify_sync_state.preferences_pb",
            "file" to "datastore/browser_sync_store.preferences_pb",
            "file" to "datastore/site_permissions.preferences_pb",
            "file" to "mozilla",
            "file" to "bansify_crash_reports.json",
            "file" to "bansify_last_fatal_crash.json",
            "file" to "saved_pages",
            "root" to "app_mozilla",
            "sharedpref" to "bansify_profiles_store.xml",
            "sharedpref" to "bansify_app_lock_prefs.xml",
            "sharedpref" to "bansify_addresses_store.xml",
            "sharedpref" to "bansify_installed_webapps.xml",
            "sharedpref" to "bansify_crash_guardian_prefs.xml",
            "sharedpref" to "bansify_recovery_vault_v1.xml",
            "sharedpref" to "bansify_report_tracking.xml",
            "sharedpref" to "bansify_boot_cache.xml",
            "sharedpref" to "bansify_recent_uploads.xml",
            "sharedpref" to "bansify_support_store.xml",
            "sharedpref" to "bansify_gecko_ext_prefs.xml"
        )

        assertTrue("backup_rules.xml missing: ${required - autoBackup}", autoBackup.containsAll(required))
        assertTrue("cloud-backup missing: ${required - cloudBackup}", cloudBackup.containsAll(required))
        assertTrue("device-transfer missing: ${required - deviceTransfer}", deviceTransfer.containsAll(required))
        assertEquals("cloud-backup and device-transfer must stay identical", cloudBackup, deviceTransfer)
        assertEquals("backup_rules.xml and cloud-backup must stay identical", autoBackup, cloudBackup)
    }

    @Test
    fun roomDatabaseNeverUsesDestructiveMigrationAndWiresExplicitMigrations() {
        val dbSource = appFile("src/main/java/com/bansify/browser/data/BrowserDatabase.kt").readText()
        assertFalse(
            "AGENTS.md §5 forbids fallbackToDestructiveMigration",
            dbSource.contains("fallbackToDestructiveMigration")
        )
        val versionMatch = Regex("""version\s*=\s*(\d+)""").find(dbSource)
        assertTrue("Expected Room @Database version declaration", versionMatch != null)
        val version = versionMatch!!.groupValues[1].toInt()
        assertTrue("Room version should be >= 9 (found $version)", version >= 9)
        for (from in 1 until version) {
            val migrationName = "MIGRATION_${from}_${from + 1}"
            assertTrue("Missing explicit migration $migrationName", dbSource.contains(migrationName))
        }
    }

    @Test
    fun syncLayerNeverReadsOrUploadsBrowsingHistory() {
        val syncEngineFiles = appFile("src/main/java/com/bansify/browser/sync/engine")
            .listFiles { f -> f.isFile && f.extension == "kt" }
            ?.sortedBy { it.name }
            .orEmpty()
        assertTrue("Expected extracted sync/engine/*.kt collaborators", syncEngineFiles.isNotEmpty())
        val syncFiles = listOf(
            appFile("src/main/java/com/bansify/browser/sync/SyncEngine.kt"),
            appFile("src/main/java/com/bansify/browser/sync/SyncApi.kt"),
            appFile("src/main/java/com/bansify/browser/sync/SyncApiJsonCodec.kt")
        ) + syncEngineFiles
        val forbiddenRefs = listOf("historyDao", "getHistory", "observeHistory", "HistoryEntity", "\"history\"")
        for (file in syncFiles) {
            val content = file.readText()
            for (token in forbiddenRefs) {
                assertFalse("AGENTS.md §9 violation: ${file.path} references $token", content.contains(token))
            }
        }
    }

    @Test
    fun hardenedEngineAndVaultFilesNeverSwallowCancellationOrVmErrors() {
        val collaboratorDirs = listOf(
            "src/main/java/com/bansify/browser/browser/gecko/extensions",
            "src/main/java/com/bansify/browser/browser/gecko/session",
            "src/main/java/com/bansify/browser/sync/engine"
        )
        val collaboratorFiles = collaboratorDirs.flatMap { dir ->
            val files = appFile(dir).listFiles { f -> f.isFile && f.extension == "kt" }
                ?.sortedBy { it.name }
                .orEmpty()
            assertTrue("Expected extracted collaborator files in $dir", files.isNotEmpty())
            files
        }
        val files = listOf(
            appFile("src/main/java/com/bansify/browser/browser/gecko/GeckoSessionRegistry.kt"),
            appFile("src/main/java/com/bansify/browser/browser/gecko/GeckoRuntimeProvider.kt"),
            appFile("src/main/java/com/bansify/browser/browser/gecko/GeckoDownloadHelper.kt"),
            appFile("src/main/java/com/bansify/browser/browser/gecko/GeckoDownloadStreamWriter.kt"),
            appFile("src/main/java/com/bansify/browser/browser/gecko/UserscriptManager.kt"),
            appFile("src/main/java/com/bansify/browser/browser/gecko/UserscriptStoreAndParser.kt"),
            appFile("src/main/java/com/bansify/browser/browser/gecko/FilePickerStagingAndMeta.kt"),
            appFile("src/main/java/com/bansify/browser/browser/gecko/ExtensionManager.kt"),
            appFile("src/main/java/com/bansify/browser/sync/SyncEngine.kt"),
            appFile("src/main/java/com/bansify/browser/viewmodel/BrowserViewModelAccountAndVault.kt"),
            appFile("src/main/java/com/bansify/browser/viewmodel/BrowserViewModelProfiles.kt"),
            appFile("src/main/java/com/bansify/browser/viewmodel/BrowserViewModelPasswords.kt"),
            appFile("src/main/java/com/bansify/browser/viewmodel/BrowserViewModelDownloadFiles.kt")
        ) + collaboratorFiles
        val catchRegex = Regex("""catch\s*\(\s*\w+\s*:\s*Throwable\s*\)""")
        for (file in files) {
            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                if (catchRegex.containsMatchIn(line)) {
                    val window = lines.subList(idx, minOf(idx + 6, lines.size)).joinToString("\n")
                    val guarded = window.contains("CancellationException") ||
                        window.contains("VirtualMachineError") ||
                        window.contains("throw t")
                    assertTrue(
                        "Unguarded catch (t: Throwable) at ${file.path}:${idx + 1}: $line",
                        guarded
                    )
                }
            }
        }
    }

    @Test
    fun etpNeverBlocksMainFrameNavigationsEvenForKnownTrackers() {
        val trackerUrls = listOf(
            "https://coinhive.com/",
            "https://fpjs.io/",
            "https://authedmine.com/miner.js",
            "https://openfpcdn.io/fingerprintjs/v4"
        )
        for (level in GeckoEtpLevel.entries) {
            for (url in trackerUrls) {
                assertFalse(
                    "AGENTS.md §8 violation: main frame blocked for $url at $level",
                    GeckoEngineController.shouldBlockWithGeckoEtp(
                        url = url,
                        isMainFrame = true,
                        level = level,
                        pageHost = "example.com"
                    )
                )
            }
        }
        // Sanity check: third-party subresource IS still blocked under STRICT.
        assertTrue(
            GeckoEngineController.shouldBlockWithGeckoEtp(
                url = "https://coinhive.com/lib/coinhive.min.js",
                isMainFrame = false,
                level = GeckoEtpLevel.STRICT,
                pageHost = "example.com"
            )
        )
    }

    @Test
    fun botVerificationKeepsNormalizedGeckoUserAgentAndDesktopParity() {
        val raw = "Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Mobile Safari/537.36"
        val normalized = UserAgentUtils.normalize(raw)
        assertFalse(normalized.contains("; wv"))
        assertFalse(normalized.contains("Version/4.0"))

        val desktop = UserAgentUtils.toDesktop(normalized)
        assertFalse(desktop.contains("Mobile"))
        assertFalse(desktop.contains("; wv"))

        val mapperSource = appFile("src/main/java/com/bansify/browser/browser/gecko/GeckoSessionSettingsMapper.kt").readText()
        assertTrue(mapperSource.contains("USER_AGENT_MODE_DESKTOP"))
        assertTrue(mapperSource.contains("VIEWPORT_MODE_DESKTOP"))
        assertTrue(mapperSource.contains("USER_AGENT_MODE_MOBILE"))
        assertTrue(mapperSource.contains("VIEWPORT_MODE_MOBILE"))
    }
}
