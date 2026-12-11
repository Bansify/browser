package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

/**
 * Unified Sub-Screen Header delegating directly to [ExpressiveTopHeader] so every sub-screen
 * across the app uses the exact same first pill as the Settings main screen:
 * `[52dp Scallop Back Button] + [52dp Title Pill] + [Optional 52dp Scallop Action/Help Button]`,
 * followed immediately by the screen content below it.
 */
@Suppress("UNUSED_PARAMETER")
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
    CompositionLocalProvider(LocalExpressiveSurfacePastel provides pastel) {
        ExpressiveTopHeader(
            title = title,
            onBack = onBack,
            modifier = modifier,
            backTestTag = backButtonTestTag,
            badgeText = badgeText,
            onHelpClick = onHelpClick,
            inScrollableList = inScrollableList
        )
    }
}

/**
 * Standard Bansify Pill Top Header matching Pill 1 of SettingsHomeScreen (`SettingsHomeHeaderRow`):
 * - Left: 52.dp 12-petal scallop flower Back button
 * - Middle: 52.dp full-rounded pill container with title + optional baseline-aligned badgeText + wave ribbon & 12-petal flower artwork
 * - Right: optional custom actions OR 52.dp 12-petal scallop flower Help button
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
    val isSimple = LocalIsSimpleTheme.current
    val pastel = LocalExpressiveSurfacePastel.current
    val companion = companionPastelPair(pastel)
    val container = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val flowerBackFill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.72f)
    val flowerBackStroke = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.14f)
    val flowerBackTint = if (isSimple) onSurface else if (isDark) pastel.container else pastel.onContainer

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
        horizontalArrangement = Arrangement.spacedBy(if (isSimple) 4.dp else 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (isSimple) 48.dp else 52.dp)
                .clip(CircleShape)
                .clickable {
                    BansifyFeedback.click()
                    onBack()
                }
                .then(if (backTestTag.isNotEmpty()) Modifier.testTag(backTestTag) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (!isSimple) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(size)
                    drawPath(path = flowerPath, color = flowerBackFill)
                    drawPath(path = flowerPath, color = flowerBackStroke, style = Stroke(width = 1.2.dp.toPx()))
                }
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
                .height(if (isSimple) 48.dp else 52.dp)
                .then(
                    if (isSimple) {
                        Modifier.padding(horizontal = 6.dp)
                    } else {
                        Modifier
                            .clip(BansifyTokens.FullShape)
                            .background(container, BansifyTokens.FullShape)
                            .border(1.dp, pillBorder, BansifyTokens.FullShape)
                            .drawBehind {
                                val pillWave = if (isDark) {
                                    companion.container.copy(alpha = 0.10f)
                                } else {
                                    companion.container.copy(alpha = 0.55f)
                                }
                                val pillBloom = if (isDark) {
                                    pastel.container.copy(alpha = 0.14f)
                                } else {
                                    pastel.container.copy(alpha = 0.72f)
                                }
                                val pillOutline = if (isDark) {
                                    pastel.container.copy(alpha = 0.22f)
                                } else {
                                    pastel.onContainer.copy(alpha = 0.10f)
                                }
                                drawPath(
                                    path = buildWaveRibbonPath(
                                        width = size.width,
                                        height = size.height,
                                        startXRatio = 0.42f,
                                        crestRatio = 0.30f
                                    ),
                                    color = pillWave
                                )
                                val headerFlower = buildPolarFlowerPath(
                                    cx = size.width - 23.dp.toPx(),
                                    cy = size.height * 0.50f,
                                    baseRadius = 14.5.dp.toPx(),
                                    amplitude = 2.6.dp.toPx(),
                                    petals = 12,
                                    phaseRad = 0.2f
                                )
                                drawPath(path = headerFlower, color = pillBloom)
                                drawPath(
                                    path = headerFlower,
                                    color = pillOutline,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                            .padding(horizontal = 22.dp)
                    }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 22.sp,
                    fontWeight = if (isSimple) FontWeight.SemiBold else FontWeight.Medium,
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
                        fontSize = 12.sp,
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
            ExpressiveHeaderScallopAction(
                icon = Icons.Outlined.HelpOutline,
                contentDescription = stringResource(R.string.cd_help_and_about),
                onClick = onHelpClick,
                pastel = companion
            )
        }
    }
}

/**
 * 52.dp 12-petal scallop flower action button for the right side of [ExpressiveTopHeader],
 * matching the right-side Help button in the Settings main screen's first header pill.
 */
@Composable
fun ExpressiveHeaderScallopAction(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    pastel: BansifyPastelPair? = null
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val activePastel = pastel ?: companionPastelPair(LocalExpressiveSurfacePastel.current)
    val fill = if (isDark) BansifyTokens.DarkContainerHighest else activePastel.container.copy(alpha = 0.78f)
    val stroke = if (isDark) activePastel.container.copy(alpha = 0.28f) else activePastel.onContainer.copy(alpha = 0.14f)
    val tint = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) activePastel.container else activePastel.onContainer

    Box(
        modifier = modifier
            .size(if (isSimple) 48.dp else 52.dp)
            .clip(CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) {
                BansifyFeedback.click()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (!isSimple) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val flowerPath = buildScallop12Path(size)
                drawPath(path = flowerPath, color = fill)
                drawPath(path = flowerPath, color = stroke, style = Stroke(width = 1.2.dp.toPx()))
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}
