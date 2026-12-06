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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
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
import androidx.compose.ui.text.font.FontFamily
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
    step: Int,
    totalSteps: Int,
    pastel: BansifyPastelPair,
    isDark: Boolean,
    container: Color,
    onSurface: Color
) {
    val companion = companionPastelPair(pastel)
    val accentPair = BansifyPastelPalette.Peach
    val cardBorder = if (isDark) pastel.container.copy(alpha = 0.36f) else pastel.onContainer.copy(alpha = 0.20f)
    val iconBorder = if (isDark) pastel.container.copy(alpha = 0.55f) else pastel.onContainer.copy(alpha = 0.22f)
    val badgeBg = if (isDark) BansifyTokens.DarkContainerHighest.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.90f)
    val badgeFg = if (isDark) pastel.container else pastel.onContainer
    val subtitleColor = if (isDark) BansifyTokens.DarkOnSurfaceVariant else pastel.onContainer.copy(alpha = 0.86f)
    val headerShape = RoundedCornerShape(30.dp)
    val iconShape = RoundedCornerShape(18.dp)

    Surface(
        shape = headerShape,
        color = container,
        tonalElevation = if (isDark) 4.dp else 2.dp,
        shadowElevation = if (isDark) 6.dp else 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(headerShape)
            .border(1.3.dp, cardBorder, headerShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val washTopLeft = if (isDark) pastel.container.copy(alpha = 0.24f) else pastel.container.copy(alpha = 0.82f)
                    val washMid = if (isDark) companion.container.copy(alpha = 0.14f) else companion.container.copy(alpha = 0.48f)
                    val washBottomRight = if (isDark) accentPair.container.copy(alpha = 0.16f) else accentPair.container.copy(alpha = 0.58f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(washTopLeft, washMid, washBottomRight),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        )
                    )
                    // Upper & lower fluid wave ribbons
                    drawPath(
                        path = buildWaveRibbonPath(
                            width = size.width,
                            height = size.height,
                            startXRatio = 0.18f,
                            crestRatio = 0.22f
                        ),
                        color = if (isDark) companion.container.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.42f)
                    )
                    drawPath(
                        path = buildWaveRibbonPath(
                            width = size.width,
                            height = size.height,
                            startXRatio = 0.52f,
                            crestRatio = 0.68f
                        ),
                        color = if (isDark) pastel.container.copy(alpha = 0.14f) else companion.container.copy(alpha = 0.46f)
                    )
                    // Top-right 12-petal expressive polar blossom + concentric halo ring
                    val rightBloomCenter = Offset(size.width - 22.dp.toPx(), size.height * 0.34f)
                    drawCircle(
                        color = cardBorder,
                        radius = 66.dp.toPx(),
                        center = rightBloomCenter,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    val rightBloom = buildPolarFlowerPath(
                        cx = rightBloomCenter.x,
                        cy = rightBloomCenter.y,
                        baseRadius = 52.dp.toPx(),
                        amplitude = 8.dp.toPx(),
                        petals = 12,
                        phaseRad = 0.22f
                    )
                    drawPath(
                        path = rightBloom,
                        color = if (isDark) pastel.container.copy(alpha = 0.20f) else pastel.container.copy(alpha = 0.78f)
                    )
                    drawPath(
                        path = rightBloom,
                        color = cardBorder,
                        style = Stroke(width = 1.15.dp.toPx())
                    )
                    // Bottom-left organic blossom behind app icon
                    val leftBloom = buildPolarFlowerPath(
                        cx = 44.dp.toPx(),
                        cy = size.height * 0.72f,
                        baseRadius = 42.dp.toPx(),
                        amplitude = 6.dp.toPx(),
                        petals = 12,
                        phaseRad = 0.48f
                    )
                    drawPath(
                        path = leftBloom,
                        color = if (isDark) companion.container.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.48f)
                    )
                }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Showcase Banner Row: Origin Pill + Active Step Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(BansifyTokens.FullShape)
                            .background(badgeBg)
                            .border(1.dp, cardBorder, BansifyTokens.FullShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(badgeFg)
                        )
                        Text(
                            text = "MADE IN INDIA ❤️ FOR INDIA",
                            color = badgeFg,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(BansifyTokens.FullShape)
                            .background(badgeBg)
                            .border(1.dp, cardBorder, BansifyTokens.FullShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_step_indicator_fmt, step + 1, totalSteps),
                            color = badgeFg,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                    }
                }

                // Main Brand Centerpiece: 12-Petal Scallop Halo + App Icon + Display Title & Feature Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(76.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val halo = buildScallop12Path(size)
                            drawPath(
                                path = halo,
                                color = if (isDark) pastel.container.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.82f)
                            )
                            drawPath(
                                path = halo,
                                color = iconBorder,
                                style = Stroke(width = 1.3.dp.toPx())
                            )
                        }
                        Surface(
                            shape = iconShape,
                            color = Color.White,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .size(56.dp)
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
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_welcome_brand),
                            color = onSurface,
                            fontSize = 25.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Fast, Private & Expressive Web",
                            color = subtitleColor,
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BrandCapabilityChip(
                                icon = Icons.Outlined.Shield,
                                label = "AdBlock",
                                bg = badgeBg,
                                fg = badgeFg,
                                border = cardBorder
                            )
                            BrandCapabilityChip(
                                icon = Icons.Outlined.Lock,
                                label = "HTTPS",
                                bg = badgeBg,
                                fg = badgeFg,
                                border = cardBorder
                            )
                            BrandCapabilityChip(
                                icon = Icons.Outlined.VerifiedUser,
                                label = "E2E Sync",
                                bg = badgeBg,
                                fg = badgeFg,
                                border = cardBorder
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandCapabilityChip(
    icon: ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    border: Color
) {
    Row(
        modifier = Modifier
            .clip(BansifyTokens.FullShape)
            .background(bg)
            .border(0.9.dp, border, BansifyTokens.FullShape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = label,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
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
                    val washStart = if (isDark) pastel.container.copy(alpha = 0.12f) else pastel.container.copy(alpha = 0.54f)
                    val washEnd = if (isDark) companion.container.copy(alpha = 0.08f) else companion.container.copy(alpha = 0.38f)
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
                        baseRadius = 48.dp.toPx(),
                        amplitude = 7.dp.toPx(),
                        petals = 12,
                        phaseRad = 0.18f
                    )
                    drawPath(
                        path = rightBloom,
                        color = if (isDark) pastel.container.copy(alpha = 0.11f) else pastel.container.copy(alpha = 0.60f)
                    )
                    val leftBlob = buildOrganicFluidBlobPath(
                        cx = size.width * 0.08f,
                        cy = size.height * 0.88f,
                        baseRadius = 38.dp.toPx(),
                        wobble1 = 7.dp.toPx(),
                        wobble2 = 4.dp.toPx(),
                        phaseRad = 0.4f
                    )
                    drawPath(
                        path = leftBlob,
                        color = if (isDark) companion.container.copy(alpha = 0.09f) else companion.container.copy(alpha = 0.42f)
                    )
                }
                .padding(horizontal = 15.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val flower = buildScallop12Path(size)
                                drawPath(path = flower, color = emblemFill)
                                drawPath(
                                    path = flower,
                                    color = borderColor,
                                    style = Stroke(width = 1.1.dp.toPx())
                                )
                            }
                            Icon(
                                imageVector = heroIcon,
                                contentDescription = null,
                                tint = emblemTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Text(
                            text = when (step) {
                                0 -> stringResource(R.string.onboarding_welcome_title)
                                1 -> stringResource(R.string.onboarding_default_title)
                                2 -> stringResource(R.string.onboarding_privacy_title)
                                else -> stringResource(R.string.onboarding_account_title)
                            },
                            color = onSurface,
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(BansifyTokens.FullShape)
                            .background(badgePillBg)
                            .border(1.dp, borderColor, BansifyTokens.FullShape)
                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                    ) {
                        Text(
                            text = statusBadge,
                            color = badgeTextColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = when (step) {
                        0 -> stringResource(R.string.onboarding_welcome_body)
                        1 -> stringResource(R.string.onboarding_default_body)
                        2 -> stringResource(R.string.onboarding_privacy_body)
                        else -> stringResource(R.string.onboarding_account_body)
                    },
                    color = onVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
