package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.abs

data class BansifyPastelPair(
    val container: Color,
    val onContainer: Color
) {
    fun containerColor(): Color = container
    fun contentColor(): Color = onContainer
}

object BansifyPastelPalette : List<BansifyPastelPair> by listOf(
    BansifyPastelPair(BansifyTokens.CardPurple, BansifyTokens.OnCardPurple),
    BansifyPastelPair(BansifyTokens.CardBlue, BansifyTokens.OnCardBlue),
    BansifyPastelPair(BansifyTokens.CardMint, BansifyTokens.OnCardMint),
    BansifyPastelPair(BansifyTokens.CardPeach, BansifyTokens.OnCardPeach),
    BansifyPastelPair(BansifyTokens.CardCyan, BansifyTokens.OnCardCyan),
    BansifyPastelPair(BansifyTokens.CardRose, BansifyTokens.OnCardRose)
) {
    val Purple: BansifyPastelPair = get(0)
    val Blue: BansifyPastelPair = get(1)
    val Mint: BansifyPastelPair = get(2)
    val Peach: BansifyPastelPair = get(3)
    val Cyan: BansifyPastelPair = get(4)
    val Rose: BansifyPastelPair = get(5)
}

fun bansifyPastelPair(index: Int): BansifyPastelPair {
    val safeIndex = abs(index) % BansifyPastelPalette.size
    return BansifyPastelPalette[safeIndex]
}

fun bansifyPastelPairForKey(key: String): BansifyPastelPair {
    return bansifyPastelPair(key.hashCode())
}

/**
 * Computes Bansify Material 3 Expressive segmented card corners:
 * - Single item: 20.dp all around
 * - First item in group: 20.dp top, 4.dp bottom
 * - Middle item: 4.dp all around
 * - Last item in group: 4.dp top, 20.dp bottom
 */
fun expressiveCardShape(index: Int, totalCount: Int): Shape {
    val outer = 20.dp
    val inner = 4.dp
    return when {
        totalCount <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == totalCount - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

@Composable
fun expressiveCanvasColor(): Color {
    val isDark = LocalIsDarkBrowserTheme.current
    return if (isDark) {
        BansifyTokens.DarkBackground
    } else {
        BansifyTokens.LightBackground
    }
}

@Composable
fun expressiveCardColor(): Color {
    val isDark = LocalIsDarkBrowserTheme.current
    return if (isDark) {
        BansifyTokens.DarkContainer
    } else {
        BansifyTokens.LightContainer
    }
}

@Composable
fun ExpressiveGroupedCard(
    index: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = expressiveCardColor(),
    content: @Composable () -> Unit
) {
    Surface(
        shape = expressiveCardShape(index, totalCount),
        color = containerColor,
        modifier = modifier,
        content = content
    )
}

/**
 * Circular 40.dp pastel icon badge matching Appearance & Site Settings rows (`w-10 h-10 rounded-full`).
 */
@Composable
fun ExpressivePastelIconBadge(
    icon: ImageVector,
    pastel: BansifyPastelPair,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    shape: Shape = CircleShape
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(pastel.container),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = pastel.onContainer,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Custom pill switch matching the Bansify HTML toggle track (`w-12 h-7` / `48.dp x 28.dp` rounded-full).
 */
@Composable
fun BansifyPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val uncheckedTrack = if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
    val uncheckedThumb = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val trackColor = if (checked) {
        if (enabled) primary else primary.copy(alpha = 0.45f)
    } else {
        if (enabled) uncheckedTrack else uncheckedTrack.copy(alpha = 0.5f)
    }
    val thumbColor = if (checked) onPrimary else uncheckedThumb

    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(BansifyTokens.FullShape)
            .background(trackColor)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Builds the exact 12-lobe scallop path from the Bansify Orion sub-page HTML SVG:
 * `M50 4 C56 4 59 11 65 13 ... Z`
 */
fun buildScallop12Path(size: Size): Path {
    val sx = size.width / 100f
    val sy = size.height / 100f
    return Path().apply {
        moveTo(50f * sx, 4f * sy)
        cubicTo(56f * sx, 4f * sy, 59f * sx, 11f * sy, 65f * sx, 13f * sy)
        cubicTo(71f * sx, 15f * sy, 78f * sx, 11f * sy, 82f * sx, 16f * sy)
        cubicTo(87f * sx, 20f * sy, 84f * sx, 27f * sy, 86f * sx, 33f * sy)
        cubicTo(88f * sx, 39f * sy, 96f * sx, 42f * sy, 96f * sx, 48f * sy)
        cubicTo(96f * sx, 54f * sy, 89f * sx, 58f * sy, 87f * sx, 64f * sy)
        cubicTo(85f * sx, 70f * sy, 89f * sx, 77f * sy, 84f * sx, 82f * sy)
        cubicTo(79f * sx, 87f * sy, 72f * sx, 84f * sy, 66f * sx, 86f * sy)
        cubicTo(60f * sx, 88f * sy, 57f * sx, 96f * sy, 50f * sx, 96f * sy)
        cubicTo(43f * sx, 96f * sy, 40f * sx, 88f * sy, 34f * sx, 86f * sy)
        cubicTo(28f * sx, 84f * sy, 21f * sx, 87f * sy, 16f * sx, 82f * sy)
        cubicTo(11f * sx, 77f * sy, 15f * sx, 70f * sy, 13f * sx, 64f * sy)
        cubicTo(11f * sx, 58f * sy, 4f * sx, 54f * sy, 4f * sx, 48f * sy)
        cubicTo(4f * sx, 42f * sy, 12f * sx, 39f * sy, 14f * sx, 33f * sy)
        cubicTo(16f * sx, 27f * sy, 13f * sx, 20f * sy, 18f * sx, 16f * sy)
        cubicTo(22f * sx, 11f * sy, 29f * sx, 15f * sy, 35f * sx, 13f * sy)
        cubicTo(41f * sx, 11f * sy, 44f * sx, 4f * sy, 50f * sx, 4f * sy)
        close()
    }
}

/**
 * Expressive Orion Sub-Page Header matching both Light and Dark themes with a compact layout:
 * - Row 1: Scallop Back button + Scallop Sub-Screen Icon Badge on the left; Status Pill (+ optional Scallop Help button) on the right.
 * - Row 2: Title + Subtitle shifted directly below Row 1 (no separate middle row for the icon).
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
    onHelpClick: (() -> Unit)? = null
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
            pastel.container.copy(alpha = 0.62f),
            pastel.container.copy(alpha = 0.22f),
            BansifyTokens.LightBackground
        )
    }

    val watermarkColor = if (isDark) {
        pastel.container.copy(alpha = 0.11f)
    } else {
        pastel.container.copy(alpha = 0.60f)
    }

    val topPillBg = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        Color.White.copy(alpha = 0.85f)
    }

    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val badgeTextColor = if (isDark) pastel.container else pastel.onContainer
    val scallopBadgeFill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container
    val scallopIconTint = if (isDark) pastel.container else pastel.onContainer
    val backScallopFill = if (isDark) BansifyTokens.DarkContainerHighest else Color.White.copy(alpha = 0.88f)
    val backScallopTint = if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .background(Brush.verticalGradient(gradientColors))
            .statusBarsPadding()
    ) {
        // Decorative top-right 12-lobe scallop drawn within matchParentSize so it never inflates Box height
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            .clickable(onClick = onBack)
                            .then(if (backButtonTestTag.isNotEmpty()) Modifier.testTag(backButtonTestTag) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawPath(
                                path = buildScallop12Path(size),
                                color = backScallopFill
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = backScallopTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Sub-screen Icon Badge shifted into the same top row right next to Back button
                    Box(
                        modifier = Modifier.size(46.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawPath(
                                path = buildScallop12Path(size),
                                color = scallopBadgeFill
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
                                .size(42.dp)
                                .clickable(onClick = onHelpClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawPath(
                                    path = buildScallop12Path(size),
                                    color = backScallopFill
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = stringResource(R.string.cd_help_and_about),
                                tint = onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // Row 2: Title + Subtitle shifted right up underneath Row 1
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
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
 * - Left: 52.dp circular container back button
 * - Middle: 52.dp full-rounded pill container with title + optional baseline-aligned badgeText
 * - Right: custom actions OR 52.dp circular Help & feedback button (Icons.Outlined.HelpOutline)
 */
@Composable
fun ExpressiveTopHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTestTag: String = "",
    badgeText: String? = null,
    onHelpClick: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(container)
                .clickable(onClick = onBack)
                .then(if (backTestTag.isNotEmpty()) Modifier.testTag(backTestTag) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = onSurface,
                modifier = Modifier.size(22.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .clip(BansifyTokens.FullShape)
                .background(container)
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
                    .clip(CircleShape)
                    .background(container)
                    .clickable(onClick = onHelpClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.HelpOutline,
                    contentDescription = stringResource(R.string.cd_help_and_about),
                    tint = onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Full-rounded 50.dp pill search bar used in Bookmarks, History, Downloads, and Settings.
 */
@Composable
fun ExpressivePillSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary

    Surface(
        shape = BansifyTokens.FullShape,
        color = container,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = onVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = onSurface,
                        fontSize = 15.sp
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                color = onVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_clear),
                        tint = onVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
