package com.bansify.browser.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.buildOrganicFluidBlobPath
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.companionPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens

internal fun stepPastelPair(step: Int): BansifyPastelPair = when (step) {
    0 -> BansifyPastelPalette.Purple
    1 -> BansifyPastelPalette.Mint
    2 -> BansifyPastelPalette.Blue
    else -> BansifyPastelPalette.Cyan
}

@Composable
internal fun OnboardingExpressiveTopBar(
    step: Int,
    stepIndicatorText: String,
    pastel: BansifyPastelPair,
    isDark: Boolean,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    onBack: () -> Unit
) {
    val companion = companionPastelPair(pastel)
    val flowerFill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container
    val flowerStroke = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.15f)
    val flowerTint = if (isDark) pastel.container else pastel.onContainer
    val backFill = if (isDark) BansifyTokens.DarkContainerHighest else Color.White.copy(alpha = 0.92f)
    val pillBorder = if (isDark) pastel.container.copy(alpha = 0.20f) else pastel.onContainer.copy(alpha = 0.12f)

    val stepIcon: ImageVector = when (step) {
        0 -> Icons.Outlined.Language
        1 -> Icons.Outlined.OpenInBrowser
        2 -> Icons.Outlined.Shield
        else -> Icons.Outlined.AccountCircle
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (step > 0) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable {
                        BansifyFeedback.click()
                        onBack()
                    }
                    .testTag("onboarding_back_button"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val path = buildScallop12Path(size)
                    drawPath(path = path, color = backFill)
                    drawPath(path = path, color = flowerStroke, style = Stroke(width = 1.2.dp.toPx()))
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = flowerTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Scallop 12-lobe flower badge matching Settings sub-screens
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = buildScallop12Path(size)
                drawPath(path = path, color = flowerFill)
                drawPath(path = path, color = flowerStroke, style = Stroke(width = 1.2.dp.toPx()))
            }
            Icon(
                imageVector = stepIcon,
                contentDescription = null,
                tint = flowerTint,
                modifier = Modifier.size(22.dp)
            )
        }

        // Expressive Pill Title Bar with fluid wave & flower art inside
        Box(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(BansifyTokens.FullShape)
                .background(container, BansifyTokens.FullShape)
                .border(1.dp, pillBorder, BansifyTokens.FullShape)
                .drawBehind {
                    val waveColor = if (isDark) companion.container.copy(alpha = 0.11f) else companion.container.copy(alpha = 0.55f)
                    val bloomColor = if (isDark) pastel.container.copy(alpha = 0.15f) else pastel.container.copy(alpha = 0.75f)
                    drawPath(
                        path = buildWaveRibbonPath(size.width, size.height, startXRatio = 0.40f, crestRatio = 0.30f),
                        color = waveColor
                    )
                    drawPath(
                        path = buildPolarFlowerPath(
                            cx = size.width - 22.dp.toPx(),
                            cy = size.height * 0.5f,
                            baseRadius = 13.5.dp.toPx(),
                            amplitude = 2.4.dp.toPx(),
                            petals = 12,
                            phaseRad = 0.2f
                        ),
                        color = bloomColor
                    )
                }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.onboarding_welcome_brand),
                    color = onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stepIndicatorText,
                    color = onVariant,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
internal fun OnboardingExpressiveHeroCard(
    step: Int,
    pastel: BansifyPastelPair,
    isDark: Boolean,
    defaultBrowserHeld: Boolean,
    activePrivacyCount: Int,
    onSurface: Color,
    onVariant: Color
) {
    val companion = companionPastelPair(pastel)
    val cardBg = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val borderColor = if (isDark) pastel.container.copy(alpha = 0.22f) else pastel.onContainer.copy(alpha = 0.12f)
    val badgePillBg = if (isDark) BansifyTokens.DarkContainerHighest else Color.White.copy(alpha = 0.88f)
    val badgeTextColor = if (isDark) pastel.container else pastel.onContainer
    val emblemFill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container
    val emblemTint = if (isDark) pastel.container else pastel.onContainer

    val heroIcon: ImageVector = when (step) {
        0 -> Icons.Outlined.Language
        1 -> Icons.Outlined.CheckCircle
        2 -> Icons.Outlined.Shield
        else -> Icons.Outlined.AccountCircle
    }
    val statusBadge: String = when (step) {
        0 -> "Made In India ❤️"
        1 -> if (defaultBrowserHeld) stringResource(R.string.onboarding_default_already_set) else "1-Tap Setup"
        2 -> "$activePrivacyCount / 3 Active"
        else -> "E2E Encrypted"
    }

    Surface(
        shape = BansifyTokens.CardShape,
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(BansifyTokens.CardShape)
            .border(1.dp, borderColor, BansifyTokens.CardShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val washStart = if (isDark) pastel.container.copy(alpha = 0.12f) else pastel.container.copy(alpha = 0.58f)
                    val washEnd = if (isDark) companion.container.copy(alpha = 0.08f) else companion.container.copy(alpha = 0.42f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(washStart, Color.Transparent, washEnd),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        )
                    )
                    // Sculptural right-side 12-petal bloom watermark
                    val rightBloom = buildPolarFlowerPath(
                        cx = size.width * 0.90f,
                        cy = size.height * 0.26f,
                        baseRadius = 68.dp.toPx(),
                        amplitude = 11.dp.toPx(),
                        petals = 12,
                        phaseRad = 0.18f
                    )
                    drawPath(
                        path = rightBloom,
                        color = if (isDark) pastel.container.copy(alpha = 0.11f) else pastel.container.copy(alpha = 0.65f)
                    )
                    drawPath(
                        path = rightBloom,
                        color = borderColor,
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                    // Lower-left organic fluid blob watermark
                    val leftBlob = buildOrganicFluidBlobPath(
                        cx = size.width * 0.08f,
                        cy = size.height * 0.88f,
                        baseRadius = 56.dp.toPx(),
                        wobble1 = 10.dp.toPx(),
                        wobble2 = 6.dp.toPx(),
                        phaseRad = 0.4f
                    )
                    drawPath(
                        path = leftBlob,
                        color = if (isDark) companion.container.copy(alpha = 0.09f) else companion.container.copy(alpha = 0.48f)
                    )
                }
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 60.dp 12-lobe Scallop Flower Hero Emblem
                    Box(
                        modifier = Modifier.size(60.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flower = buildScallop12Path(size)
                            drawPath(path = flower, color = emblemFill)
                            drawPath(
                                path = flower,
                                color = borderColor,
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }
                        Icon(
                            imageVector = heroIcon,
                            contentDescription = null,
                            tint = emblemTint,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    // Expressive Status Pill Chip
                    Box(
                        modifier = Modifier
                            .clip(BansifyTokens.FullShape)
                            .background(badgePillBg)
                            .border(1.dp, borderColor, BansifyTokens.FullShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = statusBadge,
                            color = badgeTextColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = when (step) {
                        0 -> stringResource(R.string.onboarding_welcome_title)
                        1 -> stringResource(R.string.onboarding_default_title)
                        2 -> stringResource(R.string.onboarding_privacy_title)
                        else -> stringResource(R.string.onboarding_account_title)
                    },
                    color = onSurface,
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp
                )

                Text(
                    text = when (step) {
                        0 -> stringResource(R.string.onboarding_welcome_body)
                        1 -> stringResource(R.string.onboarding_default_body)
                        2 -> stringResource(R.string.onboarding_privacy_body)
                        else -> stringResource(R.string.onboarding_account_body)
                    },
                    color = onVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}
