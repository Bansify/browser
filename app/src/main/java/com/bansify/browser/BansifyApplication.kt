package com.bansify.browser

import android.app.Application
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

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (BuildConfig.HAS_GECKOVIEW && GeckoRuntimeProvider.isInitialized) {
            GeckoSessionRegistry.onTrimMemory(level)
        }
    }
}
