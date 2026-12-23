package com.bansify.browser.ui.crash

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.bansify.browser.MainActivity
import com.bansify.browser.browser.BansifyCrashGuardian
import org.json.JSONObject

/**
 * Isolated crash recovery screen launched in `:crash_recovery` process whenever an unhandled
 * runtime exception occurs. Runs with zero dependency on Room or DataStore so it always opens
 * even if the database or preferences caused the crash.
 */
class CrashRecoveryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }

        val isPreview = intent?.getBooleanExtra(BansifyCrashGuardian.EXTRA_IS_PREVIEW, false) == true
        val reportJson = intent?.getStringExtra(BansifyCrashGuardian.EXTRA_CRASH_JSON)
        val report = runCatching {
            if (!reportJson.isNullOrBlank()) {
                BansifyCrashGuardian.CrashReportEntry.fromJson(JSONObject(reportJson))
            } else {
                BansifyCrashGuardian.readLastFatalReport(applicationContext)
            }
        }.getOrNull() ?: BansifyCrashGuardian.CrashReportEntry(
            id = System.currentTimeMillis(),
            timestampMs = System.currentTimeMillis(),
            isFatal = !isPreview,
            tag = "RUNTIME_CRASH",
            exceptionClass = "java.lang.RuntimeException",
            message = "Unexpected runtime failure captured by Bansify Crash Guardian.",
            primaryLocation = "Unknown source location",
            threadName = "main",
            appVersion = "Bansify Browser",
            deviceInfo = "Android",
            stackTrace = "No stack trace available."
        )

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0E0D14),
                    surface = Color(0xFF181622),
                    surfaceVariant = Color(0xFF232031),
                    primary = Color(0xFFFFB4AB),
                    onPrimary = Color(0xFF690005),
                    errorContainer = Color(0xFF5C1922),
                    onErrorContainer = Color(0xFFFFDAD6)
                )
            ) {
                CrashRecoveryScreenContent(
                    report = report,
                    isPreview = isPreview,
                    onRestartNormal = {
                        if (isPreview) {
                            finish()
                        } else {
                            restartMainActivity()
                        }
                    },
                    onRestartSafeMode = {
                        BansifyCrashGuardian.performSafeModeCleanup(applicationContext)
                        restartMainActivity()
                    },
                    onClosePreview = { finish() }
                )
            }
        }
    }

    private fun restartMainActivity() {
        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
        }
        finish()
    }
}
