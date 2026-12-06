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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.companionPastelPair
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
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
 * Four-screen first-run onboarding flow specified in `docs/01-onboarding-spec.md`, styled with
 * the full Bansify Material 3 Expressive Settings aesthetic (ambient floral & fluid canvas,
 * 12-lobe scallop flower badges, spanning multi-card artwork, and custom pill switches).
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
    val containerHigh = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary

    var step by rememberSaveable { mutableIntStateOf(0) }
    var defaultBrowserHeld by remember { mutableStateOf(isAlreadyDefaultBrowser(context)) }
    val activePastel = stepPastelPair(step)
    val companionPastel = companionPastelPair(activePastel)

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
    val stepChipBg = if (isDark) BansifyTokens.DarkContainerHighest else Color.White.copy(alpha = 0.92f)
    val stepChipBorder = if (isDark) activePastel.container.copy(alpha = 0.28f) else activePastel.onContainer.copy(alpha = 0.16f)
    val backTint = if (isDark) activePastel.container else activePastel.onContainer

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvas)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDark,
                        primaryPastel = activePastel,
                        includeTopGradientWash = true
                    )
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = BansifyTokens.PageMargin, vertical = 8.dp)
                .testTag("onboarding_flow_root")
        ) {
            OnboardingExpressiveBrandCard(
                step = step,
                totalSteps = TOTAL_STEPS,
                pastel = activePastel,
                isDark = isDark,
                container = container,
                onSurface = onSurface
            )

            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "onboarding_step_transition"
                ) { targetStep ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OnboardingStepBody(
                            step = targetStep,
                            defaultBrowserHeld = defaultBrowserHeld,
                            settings = settings,
                            isDark = isDark,
                            onSurface = onSurface,
                            onVariant = onVariant,
                            onUpdateSettings = onUpdateSettings
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Balanced Progress Dock: Back scallop (step > 0) • Expressive dots • Step X of 4 pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            ) {
                if (step > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(40.dp)
                            .clickable {
                                BansifyFeedback.click()
                                step = if (step == 2 && defaultBrowserHeld) 0 else (step - 1).coerceAtLeast(0)
                            }
                            .testTag("onboarding_back_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val path = buildScallop12Path(size)
                            drawPath(path = path, color = stepChipBg)
                            drawPath(path = path, color = stepChipBorder, style = Stroke(width = 1.1.dp.toPx()))
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = backTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .semantics { contentDescription = stepIndicatorText }
                        .testTag("onboarding_page_indicator"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(TOTAL_STEPS) { index ->
                        val isCurrent = index == step
                        val isCompleted = index < step
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .width(30.dp)
                                    .height(9.dp)
                                    .clip(BansifyTokens.FullShape)
                                    .background(accent)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCompleted) {
                                            activePastel.container
                                        } else {
                                            onVariant.copy(alpha = 0.28f)
                                        }
                                    )
                                    .clickable(enabled = index < step) {
                                        BansifyFeedback.selection()
                                        step = index
                                    }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clip(BansifyTokens.FullShape)
                        .background(stepChipBg)
                        .border(1.dp, stepChipBorder, BansifyTokens.FullShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stepIndicatorText,
                        color = onSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Expressive Primary Pill CTA with subtle fluid wave & scallop flower emblem
            val primaryBg = if (isDark) BansifyTokens.DarkPrimaryContainer else BansifyTokens.LightPrimary
            val primaryFg = BansifyTokens.LightOnPrimary
            val primaryBorder = if (isDark) activePastel.container.copy(alpha = 0.35f) else activePastel.onContainer.copy(alpha = 0.18f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(primaryBg, BansifyTokens.FullShape)
                    .border(1.dp, primaryBorder, BansifyTokens.FullShape)
                    .drawBehind {
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.32f,
                                crestRatio = 0.34f
                            ),
                            color = activePastel.container.copy(alpha = if (isDark) 0.14f else 0.20f)
                        )
                        drawPath(
                            path = buildPolarFlowerPath(
                                cx = 28.dp.toPx(),
                                cy = size.height * 0.5f,
                                baseRadius = 18.dp.toPx(),
                                amplitude = 3.dp.toPx(),
                                petals = 12,
                                phaseRad = 0.2f
                            ),
                            color = companionPastel.container.copy(alpha = if (isDark) 0.12f else 0.18f)
                        )
                    }
                    .clickable {
                        BansifyFeedback.click()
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
                    }
                    .padding(horizontal = 18.dp)
                    .testTag("onboarding_primary_button"),
                contentAlignment = Alignment.Center
            ) {
                val buttonLabel = when (step) {
                    0 -> stringResource(R.string.onboarding_get_started)
                    1 -> stringResource(R.string.onboarding_set_default)
                    2 -> stringResource(R.string.onboarding_next)
                    else -> stringResource(R.string.account_continue_with_bansify)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.width(34.dp))
                    Text(
                        text = buttonLabel,
                        color = primaryFg,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier.size(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flower = buildScallop12Path(size)
                            drawPath(path = flower, color = activePastel.container.copy(alpha = 0.24f))
                            drawPath(
                                path = flower,
                                color = primaryFg.copy(alpha = 0.35f),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = primaryFg,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Secondary Action Row: Expressive tonal pill button(s)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (step == 1) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(BansifyTokens.FullShape)
                            .background(containerHigh, BansifyTokens.FullShape)
                            .clickable {
                                BansifyFeedback.click()
                                step = 2
                            }
                            .testTag("onboarding_not_now_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_not_now),
                            color = onSurface,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(BansifyTokens.FullShape)
                        .background(container, BansifyTokens.FullShape)
                        .clickable {
                            BansifyFeedback.click()
                            onFinish()
                        }
                        .testTag("onboarding_skip_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (step == TOTAL_STEPS - 1) {
                            stringResource(R.string.onboarding_skip_for_now)
                        } else {
                            stringResource(R.string.onboarding_skip)
                        },
                        color = onVariant,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
