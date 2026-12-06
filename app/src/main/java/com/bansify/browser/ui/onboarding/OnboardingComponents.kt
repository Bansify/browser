package com.bansify.browser.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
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
internal fun OnboardingExpressiveBrandCard(
    pastel: BansifyPastelPair,
    isDark: Boolean,
    container: Color,
    onSurface: Color
) {
    val companion = companionPastelPair(pastel)
    val cardBorder = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.16f)
    val iconBorder = if (isDark) pastel.container.copy(alpha = 0.42f) else pastel.onContainer.copy(alpha = 0.14f)
    val taglineColor = if (isDark) pastel.container else pastel.onContainer
    val headerShape = RoundedCornerShape(26.dp)
    val iconShape = RoundedCornerShape(18.dp)

    Surface(
        shape = headerShape,
        color = container,
        tonalElevation = if (isDark) 2.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(headerShape)
            .border(1.1.dp, cardBorder, headerShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val washStart = if (isDark) pastel.container.copy(alpha = 0.16f) else pastel.container.copy(alpha = 0.62f)
                    val washEnd = if (isDark) companion.container.copy(alpha = 0.12f) else companion.container.copy(alpha = 0.44f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(washStart, Color.Transparent, washEnd),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        )
                    )
                    drawPath(
                        path = buildWaveRibbonPath(
                            width = size.width,
                            height = size.height,
                            startXRatio = 0.28f,
                            crestRatio = 0.26f
                        ),
                        color = if (isDark) companion.container.copy(alpha = 0.13f) else companion.container.copy(alpha = 0.52f)
                    )
                    val rightBloom = buildPolarFlowerPath(
                        cx = size.width - 18.dp.toPx(),
                        cy = size.height * 0.50f,
                        baseRadius = 40.dp.toPx(),
                        amplitude = 6.5.dp.toPx(),
                        petals = 12,
                        phaseRad = 0.20f
                    )
                    drawPath(
                        path = rightBloom,
                        color = if (isDark) pastel.container.copy(alpha = 0.16f) else pastel.container.copy(alpha = 0.72f)
                    )
                    drawPath(
                        path = rightBloom,
                        color = cardBorder,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    val leftAccentBlob = buildOrganicFluidBlobPath(
                        cx = 26.dp.toPx(),
                        cy = size.height * 0.92f,
                        baseRadius = 26.dp.toPx(),
                        wobble1 = 5.dp.toPx(),
                        wobble2 = 3.5.dp.toPx(),
                        phaseRad = 0.35f
                    )
                    drawPath(
                        path = leftAccentBlob,
                        color = if (isDark) pastel.container.copy(alpha = 0.10f) else pastel.container.copy(alpha = 0.40f)
                    )
                }
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Real Bansify Browser App Icon matching @mipmap/ic_launcher adaptive icon
                Surface(
                    shape = iconShape,
                    color = Color.White,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(62.dp)
                        .border(1.2.dp, iconBorder, iconShape)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(iconShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                            contentDescription = stringResource(R.string.onboarding_welcome_brand),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .scale(1.34f)
                        )
                    }
                }

                Spacer(Modifier.width(15.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onboarding_welcome_brand),
                        color = onSurface,
                        fontSize = 23.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Made In India ❤️ Made For India",
                        color = taglineColor,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
        0 -> "Fast • Private • Expressive"
        1 -> if (defaultBrowserHeld) stringResource(R.string.onboarding_default_already_set) else "1-Tap Default"
        2 -> "$activePrivacyCount / 3 Shields Active"
        else -> "E2E Encrypted Sync"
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
                    val rightBloom = buildPolarFlowerPath(
                        cx = size.width * 0.90f,
                        cy = size.height * 0.28f,
                        baseRadius = 56.dp.toPx(),
                        amplitude = 9.dp.toPx(),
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
                    val leftBlob = buildOrganicFluidBlobPath(
                        cx = size.width * 0.08f,
                        cy = size.height * 0.88f,
                        baseRadius = 46.dp.toPx(),
                        wobble1 = 8.dp.toPx(),
                        wobble2 = 5.dp.toPx(),
                        phaseRad = 0.4f
                    )
                    drawPath(
                        path = leftBlob,
                        color = if (isDark) companion.container.copy(alpha = 0.09f) else companion.container.copy(alpha = 0.48f)
                    )
                }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flower = buildScallop12Path(size)
                            drawPath(path = flower, color = emblemFill)
                            drawPath(
                                path = flower,
                                color = borderColor,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                        }
                        Icon(
                            imageVector = heroIcon,
                            contentDescription = null,
                            tint = emblemTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(BansifyTokens.FullShape)
                            .background(badgePillBg)
                            .border(1.dp, borderColor, BansifyTokens.FullShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = statusBadge,
                            color = badgeTextColor,
                            fontSize = 11.sp,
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
                    fontSize = 20.5.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                )

                Text(
                    text = when (step) {
                        0 -> stringResource(R.string.onboarding_welcome_body)
                        1 -> stringResource(R.string.onboarding_default_body)
                        2 -> stringResource(R.string.onboarding_privacy_body)
                        else -> stringResource(R.string.onboarding_account_body)
                    },
                    color = onVariant,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
