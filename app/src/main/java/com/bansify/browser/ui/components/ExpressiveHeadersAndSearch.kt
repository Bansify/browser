package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Expressive Orion Sub-Page Header matching Main Settings in both Light and Dark themes:
 * - Row 1: Scallop Back button + Scallop Sub-Screen Icon Badge on the left; Status Pill + Scallop Help button on the right (all with matching crisp petal strokes).
 * - Row 2: Title + Subtitle directly below Row 1 with compact vertical spacing.
 */
@Composable
fun ExpressivePastelHeroHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    pastel: BansifyPastelPair,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    backButtonTestTag: String = "",
    onHelpClick: (() -> Unit)? = null,
    inScrollableList: Boolean = false
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val gradientColors = if (isDark) {
        listOf(
            BansifyTokens.DarkContainerHigh,
            BansifyTokens.DarkSurfaceContainerLow,
            BansifyTokens.DarkBackground
        )
    } else {
        listOf(
            pastel.container.copy(alpha = 0.60f),
            pastel.container.copy(alpha = 0.22f),
            BansifyTokens.LightBackground
        )
    }

    val watermarkColor = if (isDark) {
        pastel.container.copy(alpha = 0.11f)
    } else {
        pastel.container.copy(alpha = 0.58f)
    }

    val topPillBg = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        Color.White.copy(alpha = 0.86f)
    }

    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val badgeTextColor = if (isDark) pastel.container else pastel.onContainer
    val scallopBadgeFill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container
    val scallopIconTint = if (isDark) pastel.container else pastel.onContainer
    val backScallopFill = if (isDark) BansifyTokens.DarkContainerHighest else Color.White.copy(alpha = 0.90f)
    val backScallopTint = if (isDark) pastel.container else pastel.onContainer
    val petalStrokeColor = if (isDark) pastel.container.copy(alpha = 0.26f) else pastel.onContainer.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (inScrollableList) {
                    Modifier
                } else {
                    Modifier
                        .clipToBounds()
                        .background(Brush.verticalGradient(gradientColors))
                        .statusBarsPadding()
                }
            )
    ) {
        if (!inScrollableList) {
            // Standalone topBar mode draws its own watermark; scrollable mode uses the seamless full-page canvas
            Canvas(modifier = Modifier.matchParentSize()) {
                val flowerDim = 168.dp.toPx()
                val tx = size.width - flowerDim + 36.dp.toPx()
                val ty = (-32).dp.toPx()
                drawContext.canvas.save()
                drawContext.canvas.translate(tx, ty)
                drawPath(
                    path = buildScallop12Path(Size(flowerDim, flowerDim)),
                    color = watermarkColor
                )
                drawContext.canvas.restore()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (inScrollableList) 0.dp else 16.dp,
                    end = if (inScrollableList) 0.dp else 16.dp,
                    top = if (inScrollableList) 2.dp else 8.dp,
                    bottom = 8.dp
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: [Scallop Back Button + Scallop Sub-Screen Icon Badge] on left, [Status Pill + Scallop Help Button] on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Back button in the same 12-lobe scallop flower shape & style
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clickable {
                                BansifyFeedback.click()
                                onBack()
                            }
                            .then(if (backButtonTestTag.isNotEmpty()) Modifier.testTag(backButtonTestTag) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flowerPath = buildScallop12Path(size)
                            drawPath(path = flowerPath, color = backScallopFill)
                            drawPath(
                                path = flowerPath,
                                color = petalStrokeColor,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = backScallopTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Sub-screen Icon Badge on the same top row right next to Back button
                    Box(
                        modifier = Modifier.size(46.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flowerPath = buildScallop12Path(size)
                            drawPath(path = flowerPath, color = scallopBadgeFill)
                            drawPath(
                                path = flowerPath,
                                color = petalStrokeColor,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = scallopIconTint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!badgeText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(BansifyTokens.FullShape)
                                .background(topPillBg)
                                .border(1.dp, petalStrokeColor, BansifyTokens.FullShape)
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badgeText,
                                color = badgeTextColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.3.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (onHelpClick != null) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clickable {
                                    BansifyFeedback.click()
                                    onHelpClick()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val flowerPath = buildScallop12Path(size)
                                drawPath(path = flowerPath, color = backScallopFill)
                                drawPath(
                                    path = flowerPath,
                                    color = petalStrokeColor,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = stringResource(R.string.cd_help_and_about),
                                tint = backScallopTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Row 2: Title + Subtitle directly underneath Row 1
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 27.sp,
                    lineHeight = 33.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.35).sp
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = onVariant,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

/**
 * Standard Bansify Pill Top Header matching SettingsHomeScreen:
 * - Left: 52.dp 12-petal flower Back button
 * - Middle: 52.dp full-rounded pill container with title + optional baseline-aligned badgeText + subtle fluid/flower art
 * - Right: custom actions OR 52.dp 12-petal flower Help & feedback button
 */
@Composable
fun ExpressiveTopHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTestTag: String = "",
    badgeText: String? = null,
    onHelpClick: (() -> Unit)? = null,
    inScrollableList: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val pastel = LocalExpressiveSurfacePastel.current
    val companion = companionPastelPair(pastel)
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val flowerBackFill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.78f)
    val flowerBackStroke = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.14f)
    val flowerBackTint = if (isDark) pastel.container else pastel.onContainer

    val flowerHelpFill = if (isDark) BansifyTokens.DarkContainerHighest else companion.container.copy(alpha = 0.78f)
    val flowerHelpStroke = if (isDark) companion.container.copy(alpha = 0.28f) else companion.onContainer.copy(alpha = 0.14f)
    val flowerHelpTint = if (isDark) companion.container else companion.onContainer

    val pillBorder = if (isDark) pastel.container.copy(alpha = 0.18f) else pastel.onContainer.copy(alpha = 0.10f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (inScrollableList) {
                    Modifier.padding(bottom = 8.dp)
                } else {
                    Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clickable {
                    BansifyFeedback.click()
                    onBack()
                }
                .then(if (backTestTag.isNotEmpty()) Modifier.testTag(backTestTag) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val flowerPath = buildScallop12Path(size)
                drawPath(path = flowerPath, color = flowerBackFill)
                drawPath(path = flowerPath, color = flowerBackStroke, style = Stroke(width = 1.2.dp.toPx()))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = flowerBackTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .clip(BansifyTokens.FullShape)
                .background(container)
                .border(1.dp, pillBorder, BansifyTokens.FullShape)
                .drawBehind {
                    val pillWave = if (isDark) companion.container.copy(alpha = 0.10f) else companion.container.copy(alpha = 0.55f)
                    val pillBloom = if (isDark) pastel.container.copy(alpha = 0.14f) else pastel.container.copy(alpha = 0.72f)
                    drawPath(
                        path = buildWaveRibbonPath(size.width, size.height, startXRatio = 0.46f, crestRatio = 0.28f),
                        color = pillWave
                    )
                    drawPath(
                        path = buildPolarFlowerPath(
                            cx = size.width - 23.dp.toPx(),
                            cy = size.height * 0.50f,
                            baseRadius = 14.5.dp.toPx(),
                            amplitude = 2.6.dp.toPx(),
                            petals = 12,
                            phaseRad = 0.2f
                        ),
                        color = pillBloom
                    )
                }
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .alignByBaseline()
                )
                if (!badgeText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = badgeText,
                        color = onVariant,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }
        }

        if (actions != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = actions
            )
        } else if (onHelpClick != null) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clickable(onClick = onHelpClick),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(size)
                    drawPath(path = flowerPath, color = flowerHelpFill)
                    drawPath(path = flowerPath, color = flowerHelpStroke, style = Stroke(width = 1.2.dp.toPx()))
                }
                Icon(
                    imageVector = Icons.Outlined.HelpOutline,
                    contentDescription = stringResource(R.string.cd_help_and_about),
                    tint = flowerHelpTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

