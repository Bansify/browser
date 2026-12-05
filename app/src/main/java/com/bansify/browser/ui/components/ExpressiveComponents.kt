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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalExpressivePastelCards
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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

/**
 * Ambient pastel theme provided by each Settings sub-screen so its grouped cards and
 * scrolling canvas automatically inherit cohesive floral & fluid artwork colors.
 */
val LocalExpressiveSurfacePastel = compositionLocalOf { BansifyPastelPalette.Purple }

fun bansifyPastelPair(index: Int): BansifyPastelPair {
    val safeIndex = abs(index) % BansifyPastelPalette.size
    return BansifyPastelPalette[safeIndex]
}

fun bansifyPastelPairForKey(key: String): BansifyPastelPair {
    return bansifyPastelPair(key.hashCode())
}

fun companionPastelPair(primary: BansifyPastelPair): BansifyPastelPair {
    val idx = BansifyPastelPalette.indexOfFirst { it.container == primary.container }
    val nextIdx = if (idx >= 0) (idx + 2) % BansifyPastelPalette.size else 1
    return BansifyPastelPalette[nextIdx]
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

/**
 * Shared grouped card container used across BOTH Main Settings and ALL Settings Sub-Screens.
 * Renders a unified, large, multi-card spanning fluid & floral composition across the entire
 * card stack (spanning seamlessly across 2-3+ cards on both left and right sides) instead of
 * isolated mini-stamps on every row.
 */
@Composable
fun ExpressiveGroupedCard(
    index: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = expressiveCardColor(),
    pastel: BansifyPastelPair = LocalExpressiveSurfacePastel.current,
    artSeed: Int = totalCount,
    showSpanningArt: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val expressiveEnabled = LocalExpressivePastelCards.current
    val cardShape = expressiveCardShape(index, totalCount)

    Surface(
        shape = cardShape,
        color = containerColor,
        modifier = modifier.clip(cardShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showSpanningArt && expressiveEnabled) {
                        Modifier.drawBehind {
                            drawSpanningGroupArtwork(
                                rowIndex = index,
                                totalRows = totalCount,
                                primaryPastel = pastel,
                                secondaryPastel = companionPastelPair(pastel),
                                artSeed = artSeed,
                                isDark = isDark
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            content()
        }
    }
}

/**
 * Draws ONE large, balanced, sculptural floral & fluid composition in the virtual coordinate
 * space of the ENTIRE card group (`0..width` x `0..groupHeight`), translated by `-rowOffsetY`
 * for each row so shapes flow continuously out of one card and pick up seamlessly inside
 * the next 2-3 cards across left, center-diagonal, and right regions.
 */
fun DrawScope.drawSpanningGroupArtwork(
    rowIndex: Int,
    totalRows: Int,
    primaryPastel: BansifyPastelPair,
    secondaryPastel: BansifyPastelPair,
    artSeed: Int,
    isDark: Boolean,
    rowGapDp: Dp = 2.dp
) {
    val safeTotal = totalRows.coerceAtLeast(1)
    val safeIndex = rowIndex.coerceIn(0, safeTotal - 1)
    val gapPx = rowGapDp.toPx()
    val rowPitch = size.height + gapPx
    val groupHeight = safeTotal * size.height + (safeTotal - 1) * gapPx
    val offsetY = safeIndex * rowPitch
    val w = size.width
    val flip = (abs(artSeed) % 2 == 1)

    fun fx(ratio: Float): Float = if (flip) w * (1f - ratio) else w * ratio

    // Refined, low-contrast translucent palette so large spanning art feels like silky etched glass
    val primaryFill = if (isDark) {
        primaryPastel.container.copy(alpha = 0.095f)
    } else {
        primaryPastel.container.copy(alpha = 0.68f)
    }
    val secondaryFill = if (isDark) {
        secondaryPastel.container.copy(alpha = 0.072f)
    } else {
        secondaryPastel.container.copy(alpha = 0.52f)
    }
    val softWashStart = if (isDark) {
        primaryPastel.container.copy(alpha = 0.045f)
    } else {
        primaryPastel.container.copy(alpha = 0.30f)
    }
    val softWashEnd = if (isDark) {
        secondaryPastel.container.copy(alpha = 0.040f)
    } else {
        secondaryPastel.container.copy(alpha = 0.24f)
    }
    val primaryStroke = if (isDark) {
        primaryPastel.container.copy(alpha = 0.16f)
    } else {
        primaryPastel.onContainer.copy(alpha = 0.085f)
    }
    val secondaryStroke = if (isDark) {
        secondaryPastel.container.copy(alpha = 0.13f)
    } else {
        secondaryPastel.onContainer.copy(alpha = 0.075f)
    }
    val pistilFill = if (isDark) {
        primaryPastel.container.copy(alpha = 0.14f)
    } else {
        primaryPastel.onContainer.copy(alpha = 0.07f)
    }

    drawContext.canvas.save()
    drawContext.canvas.translate(0f, -offsetY)

    // Subtle full-group diagonal ambient wash so the card stack feels unified
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(softWashStart, Color.Transparent, softWashEnd),
            start = Offset(fx(0f), 0f),
            end = Offset(fx(1f), groupHeight)
        ),
        topLeft = Offset.Zero,
        size = Size(w, groupHeight)
    )

    val variant = abs(artSeed) % 3

    when {
        safeTotal == 1 -> {
            // Standalone card: soft curved fluid wave hugging one side + gentle corner bloom on the other
            val sideWave = buildSoftEdgeFluidWave(
                width = w,
                startY = -groupHeight * 0.12f,
                endY = groupHeight * 1.12f,
                depthRatio = 0.34f,
                fromLeft = !flip
            )
            drawPath(path = sideWave, color = secondaryFill)

            val cx = fx(0.91f)
            val cy = groupHeight * 0.58f
            val bloom = buildPolarFlowerPath(
                cx = cx,
                cy = cy,
                baseRadius = 42.dp.toPx(),
                amplitude = 6.5.dp.toPx(),
                petals = if (variant == 0) 12 else 8,
                phaseRad = 0.2f
            )
            drawPath(path = bloom, color = primaryFill)
            drawPath(path = bloom, color = primaryStroke, style = Stroke(width = 1.dp.toPx()))
        }

        safeTotal == 2 -> {
            // 2-card group: smooth organic fluid curve flowing smoothly across BOTH cards on one side
            // + ONE large sculptural bloom straddling the seam between Card 0 and Card 1 on the other side
            val fluidWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.04f,
                endY = groupHeight * 1.02f,
                depthRatio = 0.38f,
                fromLeft = !flip
            )
            drawPath(path = fluidWave, color = secondaryFill)
            drawPath(path = fluidWave, color = secondaryStroke, style = Stroke(width = 0.9.dp.toPx()))

            val bloomCx = fx(0.89f)
            val bloomCy = groupHeight * 0.50f
            val bloom = buildPolarFlowerPath(
                cx = bloomCx,
                cy = bloomCy,
                baseRadius = 66.dp.toPx(),
                amplitude = 10.dp.toPx(),
                petals = if (variant == 1) 8 else 12,
                phaseRad = 0.15f
            )
            drawPath(path = bloom, color = primaryFill)
            drawPath(path = bloom, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilFill, radius = 14.dp.toPx(), center = Offset(bloomCx, bloomCy))
        }

        safeTotal <= 4 -> {
            // 3-4 card group: Smooth organic fluid blob + curved wave across Cards 0-1 on one side,
            // and ONE large bloom + hugging fluid arc across Cards 2-3 on the opposite side
            val topFluidWave = buildSoftEdgeFluidWave(
                width = w,
                startY = -groupHeight * 0.04f,
                endY = groupHeight * 0.54f,
                depthRatio = 0.40f,
                fromLeft = !flip
            )
            drawPath(path = topFluidWave, color = secondaryFill)

            val topCx = fx(0.09f)
            val topCy = groupHeight * 0.24f
            val topShape = if (variant == 2) {
                buildPolarFlowerPath(
                    cx = topCx,
                    cy = topCy,
                    baseRadius = 64.dp.toPx(),
                    amplitude = 16.dp.toPx(),
                    petals = 4,
                    phaseRad = (PI / 4.0).toFloat()
                )
            } else {
                buildOrganicFluidBlobPath(
                    cx = topCx,
                    cy = topCy,
                    baseRadius = 66.dp.toPx(),
                    wobble1 = 13.dp.toPx(),
                    wobble2 = 8.dp.toPx(),
                    phaseRad = 0.45f
                )
            }
            drawPath(path = topShape, color = secondaryFill)
            drawPath(path = topShape, color = secondaryStroke, style = Stroke(width = 1.dp.toPx()))

            // Smooth opposite-side fluid arc + large bloom straddling the lower 2 cards
            val botFluidWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.46f,
                endY = groupHeight * 1.04f,
                depthRatio = 0.36f,
                fromLeft = flip
            )
            drawPath(path = botFluidWave, color = secondaryFill.copy(alpha = secondaryFill.alpha * 0.8f))

            val botCx = fx(0.89f)
            val botCy = groupHeight * 0.76f
            val botBloom = buildPolarFlowerPath(
                cx = botCx,
                cy = botCy,
                baseRadius = 78.dp.toPx(),
                amplitude = 12.dp.toPx(),
                petals = if (variant == 1) 8 else 12,
                phaseRad = 0.25f
            )
            drawPath(path = botBloom, color = primaryFill)
            drawPath(path = botBloom, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(
                color = pistilFill,
                radius = 16.dp.toPx(),
                center = Offset(botCx, botCy),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        else -> {
            // 5-8 card group: Balanced left & right organic fluid curves + spanning flowers across pairs of cards
            val topRightWave = buildSoftEdgeFluidWave(
                width = w,
                startY = -groupHeight * 0.02f,
                endY = groupHeight * 0.34f,
                depthRatio = 0.36f,
                fromLeft = flip
            )
            drawPath(path = topRightWave, color = secondaryFill.copy(alpha = secondaryFill.alpha * 0.78f))

            val topCx = fx(0.90f)
            val topCy = groupHeight * 0.16f
            val topBloom = buildPolarFlowerPath(
                cx = topCx,
                cy = topCy,
                baseRadius = 76.dp.toPx(),
                amplitude = 11.dp.toPx(),
                petals = 12,
                phaseRad = 0.1f
            )
            drawPath(path = topBloom, color = primaryFill)
            drawPath(path = topBloom, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilFill, radius = 15.dp.toPx(), center = Offset(topCx, topCy))

            // Mid-opposite smooth fluid wave + organic clover spanning Cards 2-4
            val midWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.30f,
                endY = groupHeight * 0.70f,
                depthRatio = 0.42f,
                fromLeft = !flip
            )
            drawPath(path = midWave, color = secondaryFill)

            val midCx = fx(0.08f)
            val midCy = groupHeight * 0.49f
            val midClover = buildPolarFlowerPath(
                cx = midCx,
                cy = midCy,
                baseRadius = 70.dp.toPx(),
                amplitude = 17.dp.toPx(),
                petals = 4,
                phaseRad = (PI / 4.0).toFloat()
            )
            drawPath(path = midClover, color = secondaryFill)
            drawPath(path = midClover, color = secondaryStroke, style = Stroke(width = 1.1.dp.toPx()))

            // Lower sweeping lotus bloom + smooth fluid curve spanning the final 2-3 cards
            val lowWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.64f,
                endY = groupHeight * 1.04f,
                depthRatio = 0.35f,
                fromLeft = flip
            )
            drawPath(path = lowWave, color = secondaryFill.copy(alpha = secondaryFill.alpha * 0.75f))

            val lowCx = fx(0.88f)
            val lowCy = groupHeight * 0.81f
            val lowLotus = buildPolarFlowerPath(
                cx = lowCx,
                cy = lowCy,
                baseRadius = 82.dp.toPx(),
                amplitude = 16.dp.toPx(),
                petals = 8,
                phaseRad = (PI / 8.0).toFloat()
            )
            drawPath(path = lowLotus, color = primaryFill)
            drawPath(path = lowLotus, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilFill, radius = 16.dp.toPx(), center = Offset(lowCx, lowCy))
        }
    }

    drawContext.canvas.restore()
}

/**
 * Draws the shared ambient pastel canvas atmosphere (top gradient wash + large calm floral &
 * fluid canvas watermarks on both left and right sides) used by BOTH Main Settings and ALL
 * Settings Sub-Screens for a 100% cohesive look in Light and Dark themes.
 */
fun DrawScope.drawAmbientSettingsCanvas(
    isDark: Boolean,
    primaryPastel: BansifyPastelPair = BansifyPastelPalette.Purple,
    includeTopGradientWash: Boolean = true
) {
    val companion = companionPastelPair(primaryPastel)

    if (includeTopGradientWash) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = if (isDark) {
                    listOf(
                        BansifyTokens.DarkContainerHigh.copy(alpha = 0.88f),
                        BansifyTokens.DarkSurfaceContainerLow.copy(alpha = 0.45f),
                        Color.Transparent
                    )
                } else {
                    listOf(
                        primaryPastel.container.copy(alpha = 0.48f),
                        companion.container.copy(alpha = 0.16f),
                        Color.Transparent
                    )
                },
                startY = 0f,
                endY = 210.dp.toPx()
            )
        )
    }

    val topBlossomColor = if (isDark) {
        primaryPastel.container.copy(alpha = 0.06f)
    } else {
        primaryPastel.container.copy(alpha = 0.45f)
    }
    val midFluidColor = if (isDark) {
        companion.container.copy(alpha = 0.05f)
    } else {
        companion.container.copy(alpha = 0.36f)
    }
    val bottomBlossomColor = if (isDark) {
        primaryPastel.container.copy(alpha = 0.05f)
    } else {
        primaryPastel.container.copy(alpha = 0.36f)
    }

    if (includeTopGradientWash) {
        drawPath(
            path = buildPolarFlowerPath(
                cx = size.width * 0.93f,
                cy = 70.dp.toPx(),
                baseRadius = 92.dp.toPx(),
                amplitude = 14.dp.toPx(),
                petals = 12,
                phaseRad = 0.15f
            ),
            color = topBlossomColor
        )
    }

    // Large calm mid-left organic fluid bloom
    drawPath(
        path = buildOrganicFluidBlobPath(
            cx = size.width * 0.04f,
            cy = size.height * 0.44f,
            baseRadius = 116.dp.toPx(),
            wobble1 = 20.dp.toPx(),
            wobble2 = 12.dp.toPx(),
            phaseRad = 0.6f
        ),
        color = midFluidColor
    )

    // Large calm bottom-right 8-petal lotus
    drawPath(
        path = buildPolarFlowerPath(
            cx = size.width * 0.90f,
            cy = size.height * 0.84f,
            baseRadius = 98.dp.toPx(),
            amplitude = 19.dp.toPx(),
            petals = 8,
            phaseRad = 0.35f
        ),
        color = bottomBlossomColor
    )
}

fun buildPolarFlowerPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    amplitude: Float,
    petals: Int,
    phaseRad: Float
): Path {
    val path = Path()
    val steps = 144
    for (i in 0 until steps) {
        val theta = (i.toDouble() / steps) * 2.0 * PI
        val r = baseRadius + amplitude * cos(petals * theta + phaseRad).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    return path
}

fun buildOrganicFluidBlobPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    wobble1: Float,
    wobble2: Float,
    phaseRad: Float
): Path {
    val path = Path()
    val steps = 120
    for (i in 0 until steps) {
        val theta = (i.toDouble() / steps) * 2.0 * PI
        val r = baseRadius +
            wobble1 * sin(3.0 * theta + phaseRad).toFloat() +
            wobble2 * cos(5.0 * theta - phaseRad).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    return path
}

fun buildWaveRibbonPath(
    width: Float,
    height: Float,
    startXRatio: Float,
    crestRatio: Float
): Path {
    val startX = width * startXRatio
    return Path().apply {
        moveTo(startX, height)
        cubicTo(
            startX + (width - startX) * 0.28f,
            height * (1f - crestRatio),
            startX + (width - startX) * 0.65f,
            height * (1f - crestRatio * 0.25f),
            width,
            height * 0.18f
        )
        lineTo(width, height)
        close()
    }
}

/**
 * Soft organic fluid wave hugging the left or right edge across 2+ cards with curved S-contours
 * (no harsh straight-edged diagonal rectangles).
 */
private fun buildSoftEdgeFluidWave(
    width: Float,
    startY: Float,
    endY: Float,
    depthRatio: Float,
    fromLeft: Boolean
): Path {
    val span = (endY - startY).coerceAtLeast(1f)
    val midY = startY + span * 0.52f
    val edgeX = if (fromLeft) 0f else width
    val reachPrimary = if (fromLeft) width * depthRatio else width * (1f - depthRatio)
    val reachSecondary = if (fromLeft) width * (depthRatio * 0.62f) else width * (1f - depthRatio * 0.62f)

    return Path().apply {
        moveTo(edgeX, startY)
        cubicTo(
            reachSecondary, startY + span * 0.14f,
            reachPrimary, startY + span * 0.34f,
            reachPrimary * 0.92f + edgeX * 0.08f, midY
        )
        cubicTo(
            reachPrimary * 0.78f + edgeX * 0.22f, startY + span * 0.72f,
            reachSecondary, startY + span * 0.88f,
            edgeX, endY
        )
        close()
    }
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
 * Custom pill switch matching the Bansify HTML toggle track (`46.dp x 26.dp` rounded-full).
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
            .clickable(enabled = enabled) {
                BansifyFeedback.selection()
                onCheckedChange(!checked)
            }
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
