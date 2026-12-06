package com.bansify.browser.ui.onboarding

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

private const val TOTAL_STEPS = 4

/**
 * Checks whether Bansify Browser currently holds the system default browser role.
 */
fun isAlreadyDefaultBrowser(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
            if (roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                return true
            }
        }
    }
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://bansify.com"))
    val resolved = runCatching {
        context.packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrNull()
    return resolved?.activityInfo?.packageName == context.packageName
}

/**
 * Four-screen first-run onboarding flow specified in `docs/01-onboarding-spec.md`:
 * 0. Welcome
 * 1. Default browser (skipped automatically with a check badge if already default)
 * 2. Privacy (Block ads & trackers, Upgrade connections to HTTPS, Send "Do Not Track" — all on by default)
 * 3. Account (optional Bansify sync; notes that history is never synced)
 *
 * Pure Compose: never allocates a WebView.
 */
@Composable
fun OnboardingFlow(
    onFinish: () -> Unit,
    onSignIn: () -> Unit,
    onSetDefaultBrowser: () -> Unit,
    settings: BrowserSettings = BrowserSettings(),
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvas = if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val onAccent = if (isDark) BansifyTokens.DarkOnPrimary else BansifyTokens.LightOnPrimary

    var step by rememberSaveable { mutableIntStateOf(0) }
    var defaultBrowserHeld by remember { mutableStateOf(isAlreadyDefaultBrowser(context)) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        defaultBrowserHeld = isAlreadyDefaultBrowser(context)
        step = 2
    }

    BackHandler(enabled = step > 0) {
        step = if (step == 2 && defaultBrowserHeld) 0 else (step - 1).coerceAtLeast(0)
    }

    fun launchDefaultBrowserRequest() {
        onSetDefaultBrowser()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                if (roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                    defaultBrowserHeld = true
                    step = 2
                    return
                }
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
                runCatching { roleLauncher.launch(intent) }.onFailure { step = 2 }
                return
            }
        }
        val fallback = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
        step = 2
    }

    val stepIndicatorText = stringResource(R.string.onboarding_step_indicator_fmt, step + 1, TOTAL_STEPS)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = BansifyTokens.PageMargin, vertical = 16.dp)
            .testTag("onboarding_flow_root")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            OnboardingStepBody(
                step = step,
                stepIndicatorText = stepIndicatorText,
                defaultBrowserHeld = defaultBrowserHeld,
                settings = settings,
                container = container,
                onSurface = onSurface,
                onVariant = onVariant,
                accent = accent,
                onUpdateSettings = onUpdateSettings
            )
        }

        // Page indicator, announced for TalkBack.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = stepIndicatorText }
                .testTag("onboarding_page_indicator"),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(TOTAL_STEPS) { index ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(6.dp)
                        .background(
                            if (index == step) accent else onVariant.copy(alpha = 0.3f),
                            CircleShape
                        )
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                when (step) {
                    0 -> {
                        defaultBrowserHeld = isAlreadyDefaultBrowser(context)
                        step = if (defaultBrowserHeld) 2 else 1
                    }
                    1 -> launchDefaultBrowserRequest()
                    2 -> step = 3
                    else -> {
                        onSignIn()
                        onFinish()
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("onboarding_primary_button"),
            shape = BansifyTokens.PillShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = onAccent
            )
        ) {
            val buttonLabel = when (step) {
                0 -> stringResource(R.string.onboarding_get_started)
                1 -> stringResource(R.string.onboarding_set_default)
                2 -> stringResource(R.string.onboarding_next)
                else -> stringResource(R.string.account_continue_with_bansify)
            }
            Text(
                text = buttonLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (step == 1) {
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { step = 2 },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("onboarding_not_now_button")
            ) {
                Text(
                    text = stringResource(R.string.onboarding_not_now),
                    color = onVariant,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = onFinish,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("onboarding_skip_button")
        ) {
            Text(
                text = if (step == TOTAL_STEPS - 1) {
                    stringResource(R.string.onboarding_skip_for_now)
                } else {
                    stringResource(R.string.onboarding_skip)
                },
                color = onVariant,
                fontSize = 14.sp
            )
        }
    }
}
