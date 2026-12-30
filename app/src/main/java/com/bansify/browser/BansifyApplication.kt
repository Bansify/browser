package com.bansify.browser

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import com.bansify.browser.browser.BansifyCrashGuardian
import com.bansify.browser.browser.ExitDataCleaner
import com.bansify.browser.browser.FaviconCache
import com.bansify.browser.browser.ReportReplyCheckJobService
import com.bansify.browser.browser.ThumbnailStore
import com.bansify.browser.browser.gecko.GeckoFaviconFetcher
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry

class BansifyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!BansifyCrashGuardian.isCrashRecoveryProcess(this)) {
            BansifyCrashGuardian.install(this)
            BansifyCrashGuardian.onAppBootStart(this)
            runCatching { FaviconCache.init(this) }
            runCatching { ExitDataCleaner.runColdStartCleanupIfNeeded(this) }
            runCatching {
                val bgChecksEnabled = getSharedPreferences("bansify_boot_cache", MODE_PRIVATE)
                    .getBoolean("background_report_checks_enabled", false)
                ReportReplyCheckJobService.syncSchedule(this, bgChecksEnabled)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!BansifyCrashGuardian.isCrashRecoveryProcess(this)) {
            runCatching { GeckoRuntimeProvider.onConfigurationChanged(newConfig) }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            runCatching { ThumbnailStore.trimMemory() }
            runCatching { GeckoFaviconFetcher.clearCache() }
        }
        if (GeckoRuntimeProvider.isInitialized) {
            runCatching { GeckoSessionRegistry.onTrimMemory(level) }
        }
    }
}
