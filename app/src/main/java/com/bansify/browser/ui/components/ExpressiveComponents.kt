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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
 * Circular or rounded-square pastel icon badge used inside grouped list rows and Bento cards.
 */
@Composable
fun ExpressivePastelIconBadge(
    icon: ImageVector,
    pastel: BansifyPastelPair,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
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
 * Expressive Pastel Hero Header used on sub-screens (Appearance, Site Settings, Privacy, etc.).
 * Features a rounded 24.dp bottom container, organic decorative blob in the bottom-right,
 * circular back button, optional top-right status pill badge, and large title + subtitle.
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
    backButtonTestTag: String = ""
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(pastel.container)
    ) {
        // Decorative organic blob in the bottom-right corner
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(150.dp)
        ) {
            val w = size.width
            val h = size.height
            val blobPath = Path().apply {
                moveTo(w * 0.65f, h * 0.08f)
                cubicTo(w * 0.95f, h * 0.12f, w * 1.15f, h * 0.45f, w * 1.05f, h * 0.78f)
                cubicTo(w * 0.95f, h * 1.08f, w * 0.55f, h * 1.15f, w * 0.25f, h * 0.95f)
                cubicTo(w * 0.02f, h * 0.78f, w * 0.12f, h * 0.35f, w * 0.35f, h * 0.16f)
                cubicTo(w * 0.48f, h * 0.06f, w * 0.55f, h * 0.06f, w * 0.65f, h * 0.08f)
                close()
            }
            drawPath(
                path = blobPath,
                color = pastel.onContainer.copy(alpha = 0.08f)
            )
            drawCircle(
                color = pastel.onContainer.copy(alpha = 0.05f),
                radius = w * 0.28f,
                center = Offset(w * 0.75f, h * 0.68f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.58f))
                        .clickable(onClick = onBack)
                        .then(if (backButtonTestTag.isNotEmpty()) Modifier.testTag(backButtonTestTag) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = pastel.onContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.62f)
                    ) {
                        Text(
                            text = badgeText,
                            color = pastel.onContainer,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.68f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = pastel.onContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = pastel.onContainer,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            color = pastel.onContainer.copy(alpha = 0.82f),
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Standard Bansify Expressive Top Header with circular surfaceContainer back button,
 * 24.sp Medium title, and customizable right-side pill button or icon actions.
 */
@Composable
fun ExpressiveTopHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTestTag: String = "",
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onBack)
                .then(if (backTestTag.isNotEmpty()) Modifier.testTag(backTestTag) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 24.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions
        )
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
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer,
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
                tint = MaterialTheme.colorScheme.primary,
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
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.5.sp
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
