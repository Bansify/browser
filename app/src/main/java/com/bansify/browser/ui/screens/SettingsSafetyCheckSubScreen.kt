package com.bansify.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class PasswordSecurityAudit(
    val totalCount: Int = 0,
    val weakCount: Int = 0,
    val reusedCount: Int = 0,
    val insecureHttpCount: Int = 0
) {
    val hasIssues: Boolean
        get() = weakCount > 0 || reusedCount > 0 || insecureHttpCount > 0
}

internal fun LazyListScope.settingsSafetyCheckItems(
    settings: BrowserSettings,
    credentials: List<CredentialEntity>,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit
) {
    item {
        val context = LocalContext.current
        var auditRunNonce by remember { mutableIntStateOf(0) }
        var isChecking by remember { mutableStateOf(true) }
        var hasCompletedOnce by remember { mutableStateOf(false) }
        var lastCheckedAtMs by remember { mutableLongStateOf(0L) }
        var passwordAudit by remember { mutableStateOf(PasswordSecurityAudit()) }

        val installedExtensions by ExtensionManager.extensions.collectAsState()
        val enabledExtensions = remember(installedExtensions) {
            installedExtensions.filter { it.metaData?.enabled ?: true }
        }
        val privateExtensionsCount = remember(enabledExtensions) {
            enabledExtensions.count { it.metaData?.allowedInPrivateBrowsing == true }
        }

        LaunchedEffect(auditRunNonce, credentials) {
            isChecking = true
            ExtensionManager.ensureBound(context)
            if (auditRunNonce > 0) {
                delay(180L)
            }
            val computed = withContext(Dispatchers.Default) {
                var weak = 0
                var insecureHttp = 0
                val digest = runCatching { MessageDigest.getInstance("SHA-256") }.getOrNull()
                val hashCounts = HashMap<String, Int>()
                val credentialHashes = ArrayList<String>(credentials.size)
                credentials.forEach { cred ->
                    if (cred.origin.trim().startsWith("http://", ignoreCase = true)) {
                        insecureHttp++
                    }
                    val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
                    if (plain != null) {
                        if (plain.length < 8) weak++
                        val key = if (digest != null) {
                            digest.digest(plain.toByteArray(Charsets.UTF_8))
                                .joinToString("") { "%02x".format(it) }
                        } else {
                            plain.hashCode().toString()
                        }
                        hashCounts[key] = (hashCounts[key] ?: 0) + 1
                        credentialHashes.add(key)
                    }
                }
                val reused = credentialHashes.count { (hashCounts[it] ?: 0) > 1 }
                PasswordSecurityAudit(
                    totalCount = credentials.size,
                    weakCount = weak,
                    reusedCount = reused,
                    insecureHttpCount = insecureHttp
                )
            }
            passwordAudit = computed
            lastCheckedAtMs = System.currentTimeMillis()
            hasCompletedOnce = true
            isChecking = false
        }

        val okColor = if (LocalIsDarkBrowserTheme.current) SecureGreenDark else SecureGreen
        val safeBrowsingOk = settings.safeBrowsingLevel != SafeBrowsingLevel.NONE
        val httpsOk = settings.httpsFirstEnabled || settings.geckoHttpsOnlyMode
        val trackingOk = settings.geckoEtpLevel != GeckoEtpLevel.OFF &&
            (settings.geckoTotalCookieProtection || settings.thirdPartyCookiePolicy != ThirdPartyCookiePolicy.ALLOW)

        val issueCount = listOf(
            !safeBrowsingOk,
            !httpsOk,
            !trackingOk,
            passwordAudit.hasIssues
        ).count { it }

        ExpressiveGroupedCard(index = 0, totalCount = 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = when {
                        isChecking -> stringResource(R.string.safety_check_running)
                        issueCount == 0 -> stringResource(R.string.safety_check_all_good)
                        else -> stringResource(R.string.safety_check_issues_found_fmt, issueCount)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (issueCount == 0 && !isChecking) okColor else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.safety_check_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isChecking) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("safety_check_progress")
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { auditRunNonce++ },
                        enabled = !isChecking,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.testTag("safety_check_run_button")
                    ) {
                        Text(
                            stringResource(
                                if (hasCompletedOnce) {
                                    R.string.safety_check_check_again
                                } else {
                                    R.string.safety_check_check_now
                                }
                            )
                        )
                    }
                    if (lastCheckedAtMs > 0L && !isChecking) {
                        val timeText = remember(lastCheckedAtMs) {
                            android.text.format.DateFormat.getTimeFormat(context).format(lastCheckedAtMs)
                        }
                        Text(
                            text = stringResource(R.string.safety_check_last_checked_fmt, timeText),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (hasCompletedOnce) {
            val passwordSubtitle = when {
                passwordAudit.totalCount == 0 -> stringResource(R.string.safety_check_passwords_none)
                !passwordAudit.hasIssues -> stringResource(
                    R.string.safety_check_passwords_ok_fmt,
                    passwordAudit.totalCount
                )
                else -> buildList {
                    if (passwordAudit.weakCount > 0) add("${passwordAudit.weakCount} weak")
                    if (passwordAudit.reusedCount > 0) add("${passwordAudit.reusedCount} reused")
                    if (passwordAudit.insecureHttpCount > 0) add("${passwordAudit.insecureHttpCount} HTTP-only")
                }.joinToString(" • ")
            }

            val extensionsSubtitle = when {
                installedExtensions.isEmpty() -> stringResource(R.string.safety_check_extensions_none)
                privateExtensionsCount > 0 -> stringResource(
                    R.string.safety_check_extensions_private_fmt,
                    enabledExtensions.size,
                    privateExtensionsCount
                )
                else -> stringResource(
                    R.string.safety_check_extensions_ok_fmt,
                    enabledExtensions.size
                )
            }

            val trackingSubtitle = buildString {
                append("ETP: ${settings.geckoEtpLevel.label}")
                append(" • ")
                append(
                    if (settings.geckoTotalCookieProtection) {
                        "Total Cookie Protection on"
                    } else {
                        thirdPartyCookiePolicyLabel(settings.thirdPartyCookiePolicy)
                    }
                )
            }

            SafetyCheckItemCard(
                index = 0,
                totalCount = 5,
                title = stringResource(R.string.safe_browsing_title),
                subtitle = safeBrowsingLevelLabel(settings.safeBrowsingLevel),
                isSafe = safeBrowsingOk,
                safeColor = okColor,
                onClick = { onNavigateSubScreen(SettingsSubScreen.SAFE_BROWSING) }
            )
            Spacer(modifier = Modifier.height(2.dp))
            SafetyCheckItemCard(
                index = 1,
                totalCount = 5,
                title = stringResource(R.string.privacy_always_secure_connections),
                subtitle = stringResource(
                    if (httpsOk) {
                        R.string.safety_check_https_active
                    } else {
                        R.string.safety_check_https_tap_enable
                    }
                ),
                isSafe = httpsOk,
                safeColor = okColor,
                onClick = { onNavigateSubScreen(SettingsSubScreen.PRIVACY_SECURITY) }
            )
            Spacer(modifier = Modifier.height(2.dp))
            SafetyCheckItemCard(
                index = 2,
                totalCount = 5,
                title = stringResource(R.string.safety_check_tracking_title),
                subtitle = trackingSubtitle,
                isSafe = trackingOk,
                safeColor = okColor,
                onClick = { onNavigateSubScreen(SettingsSubScreen.BLOCKING_PERMISSIONS) }
            )
            Spacer(modifier = Modifier.height(2.dp))
            SafetyCheckItemCard(
                index = 3,
                totalCount = 5,
                title = stringResource(R.string.safety_check_passwords_title),
                subtitle = passwordSubtitle,
                isSafe = !passwordAudit.hasIssues,
                safeColor = okColor,
                onClick = { onNavigateSubScreen(SettingsSubScreen.AUTOFILL) }
            )
            Spacer(modifier = Modifier.height(2.dp))
            SafetyCheckItemCard(
                index = 4,
                totalCount = 5,
                title = stringResource(R.string.safety_check_extensions_title),
                subtitle = extensionsSubtitle,
                isSafe = true,
                safeColor = okColor,
                onClick = { onNavigateSubScreen(SettingsSubScreen.EXTENSIONS) }
            )
        }
    }
}
