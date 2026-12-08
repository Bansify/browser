package com.bansify.browser

import android.app.Application
import com.bansify.browser.browser.BansifyCrashGuardian

class BansifyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!BansifyCrashGuardian.isCrashRecoveryProcess(this)) {
            BansifyCrashGuardian.install(this)
            BansifyCrashGuardian.onAppBootStart(this)
        }
    }
}
