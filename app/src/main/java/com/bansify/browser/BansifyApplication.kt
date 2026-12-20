package com.bansify.browser

import android.app.Application
import android.content.res.Configuration
import com.bansify.browser.browser.BansifyCrashGuardian
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry

class BansifyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!BansifyCrashGuardian.isCrashRecoveryProcess(this)) {
            BansifyCrashGuardian.install(this)
            BansifyCrashGuardian.onAppBootStart(this)
            runCatching { com.bansify.browser.browser.FaviconCache.init(this) }
            runCatching { com.bansify.browser.browser.ExitDataCleaner.runColdStartCleanupIfNeeded(this) }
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
        if (GeckoRuntimeProvider.isInitialized) {
            runCatching { GeckoSessionRegistry.onTrimMemory(level) }
        }
    }
}
