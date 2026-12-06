package com.bansify.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.bansifyPastelPairForKey
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.companionPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Chrome Android Tab Switcher Grid Card layout (`[Circular Favicon] [Single-line Title] [×]` header
 * + tall portrait inner live webpage screenshot) combined with Bansify's colorful Material 3
 * Expressive pastel card frames and floral/fluid watermarks.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TabGridCard(
    tab: BrowserTab,
    isActive: Boolean,
    cardBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    activeBorderColor: Color,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onMoveOrGroupClick: () -> Unit,
    onUngroupClick: (() -> Unit)?,
    cardIndex: Int = 0
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val defaultTabTitle = if (tab.isIncognito) {
        stringResource(R.string.new_incognito_tab)
    } else {
        stringResource(R.string.new_tab)
    }

    val cardPastel: BansifyPastelPair = remember(tab.id, tab.url, cardIndex) {
        if (tab.isNewTab) {
            bansifyPastelPair(cardIndex)
        } else {
            bansifyPastelPairForKey(tab.url.ifBlank { tab.id })
        }
    }
    val companionPastel = remember(cardPastel) { companionPastelPair(cardPastel) }
    val groupAccent = tab.groupColor?.let { Color(it) }

    val expressiveCardBg = when {
        tab.isIncognito -> if (isActive) lerp(cardBgColor, cardPastel.container, 0.16f) else cardBgColor
        isDark -> lerp(BansifyTokens.DarkContainerHigh, cardPastel.container, if (isActive) 0.24f else 0.15f)
        else -> lerp(BansifyTokens.LightContainer, cardPastel.container, if (isActive) 0.72f else 0.52f)
    }

    val headerTextColor = when {
        tab.isIncognito -> textColor
        isDark -> BansifyTokens.DarkOnSurface
        else -> cardPastel.onContainer
    }
    val headerIconTint = when {
        tab.isIncognito -> mutedColor
        isDark -> cardPastel.container
        else -> cardPastel.onContainer.copy(alpha = 0.82f)
    }

    val borderStroke = when {
        isActive -> BorderStroke(
            width = 2.5.dp,
            color = if (tab.isIncognito) activeBorderColor else if (isDark) cardPastel.container else cardPastel.onContainer
        )
        groupAccent != null -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.75f))
        isDark -> BorderStroke(1.dp, cardPastel.container.copy(alpha = 0.24f))
        else -> BorderStroke(1.dp, cardPastel.onContainer.copy(alpha = 0.14f))
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = expressiveCardBg),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 6.dp else 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(238.dp)
            .clip(RoundedCornerShape(22.dp))
            .combinedClickable(
                onClick = {
                    BansifyFeedback.click()
                    onSelect()
                },
                onLongClick = {
                    BansifyFeedback.selection()
                    onMoveOrGroupClick()
                }
            )
            .testTag("tab_card_${tab.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val waveAlpha = if (isDark) 0.12f else 0.35f
                    val flowerAlpha = if (isDark) 0.14f else 0.42f
                    drawPath(
                        path = buildWaveRibbonPath(
                            width = size.width,
                            height = 46.dp.toPx(),
                            startXRatio = 0.25f,
                            crestRatio = 0.35f
                        ),
                        color = companionPastel.container.copy(alpha = waveAlpha)
                    )
                    drawPath(
                        path = buildPolarFlowerPath(
                            cx = size.width - 20.dp.toPx(),
                            cy = 21.dp.toPx(),
                            baseRadius = 16.dp.toPx(),
                            amplitude = 2.8.dp.toPx(),
                            petals = 12,
                            phaseRad = 0.2f
                        ),
                        color = cardPastel.container.copy(alpha = flowerAlpha)
                    )
                }
        ) {
            // Exact Chrome Screenshot Header Bar: [Circular Favicon] [Single-line Title] [Close X]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(start = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clickable { onMoveOrGroupClick() }
                        .testTag("tab_card_group_btn_${tab.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (tab.isIncognito && tab.isNewTab) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(cardPastel.container.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            IncognitoIcon(size = 15.dp, tint = headerTextColor)
                        }
                    } else {
                        SiteAvatar(
                            title = tab.title,
                            url = tab.url,
                            favicon = tab.favicon,
                            size = 24.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = tab.title.ifBlank { defaultTabTitle },
                    fontSize = 14.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    color = headerTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(4.dp))

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable {
                            BansifyFeedback.click()
                            onClose()
                        }
                        .testTag("tab_card_close_btn_${tab.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close_tab),
                        tint = headerIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!tab.groupName.isNullOrBlank()) {
                val badgeColor = Color(tab.groupColor ?: 0xFF8AB4F8L)
                Row(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeColor.copy(alpha = 0.24f))
                        .clickable { onUngroupClick?.invoke() }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = tab.groupName,
                        style = MaterialTheme.typography.labelSmall,
                        color = headerTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onUngroupClick != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.tab_group_action_remove_from_group),
                            tint = headerTextColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            val innerPreviewBg = when {
                tab.isIncognito -> IncognitoBackground
                isDark -> BansifyTokens.DarkBackground
                else -> Color.White
            }
            val innerBorderColor = if (isDark) {
                cardPastel.container.copy(alpha = 0.18f)
            } else {
                cardPastel.onContainer.copy(alpha = 0.10f)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(innerPreviewBg)
                    .border(1.dp, innerBorderColor, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                val thumb = remember(tab.thumbnail) { tab.thumbnail?.asImageBitmap() }
                if (thumb != null && !tab.isNewTab) {
                    Image(
                        bitmap = thumb,
                        contentDescription = tab.title.ifBlank { defaultTabTitle },
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ExpressiveTabFallbackPreview(
                        tab = tab,
                        pastel = cardPastel,
                        companion = companionPastel,
                        isDark = isDark,
                        defaultTitle = defaultTabTitle
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressiveTabFallbackPreview(
    tab: BrowserTab,
    pastel: BansifyPastelPair,
    companion: BansifyPastelPair,
    isDark: Boolean,
    defaultTitle: String
) {
    val flowerFill = if (isDark) pastel.container.copy(alpha = 0.16f) else pastel.container.copy(alpha = 0.72f)
    val flowerStroke = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.14f)
    val pillBg = if (isDark) BansifyTokens.DarkContainerHigh else pastel.container.copy(alpha = 0.48f)
    val pillText = if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val washTop = if (isDark) pastel.container.copy(alpha = 0.10f) else pastel.container.copy(alpha = 0.36f)
                val washBot = if (isDark) companion.container.copy(alpha = 0.06f) else companion.container.copy(alpha = 0.22f)
                drawRect(
                    brush = Brush.verticalGradient(listOf(washTop, Color.Transparent, washBot))
                )
                drawPath(
                    path = buildPolarFlowerPath(
                        cx = size.width * 0.85f,
                        cy = size.height * 0.18f,
                        baseRadius = 38.dp.toPx(),
                        amplitude = 6.dp.toPx(),
                        petals = 12,
                        phaseRad = 0.2f
                    ),
                    color = if (isDark) pastel.container.copy(alpha = 0.08f) else pastel.container.copy(alpha = 0.35f)
                )
                drawPath(
                    path = buildPolarFlowerPath(
                        cx = size.width * 0.15f,
                        cy = size.height * 0.84f,
                        baseRadius = 34.dp.toPx(),
                        amplitude = 7.dp.toPx(),
                        petals = 8,
                        phaseRad = 0.4f
                    ),
                    color = if (isDark) companion.container.copy(alpha = 0.07f) else companion.container.copy(alpha = 0.30f)
                )
            }
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val path = buildScallop12Path(size)
                    drawPath(path = path, color = flowerFill)
                    drawPath(path = path, color = flowerStroke, style = Stroke(width = 1.2.dp.toPx()))
                }
                if (tab.isIncognito) {
                    IncognitoIcon(size = 26.dp, tint = pillText)
                } else {
                    SiteAvatar(
                        title = tab.title,
                        url = tab.url,
                        favicon = tab.favicon,
                        size = 34.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .clip(BansifyTokens.FullShape)
                    .background(pillBg)
                    .border(1.dp, flowerStroke, BansifyTokens.FullShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = when {
                        tab.isIncognito && tab.isNewTab -> stringResource(R.string.incognito_badge)
                        tab.isNewTab -> stringResource(R.string.brand_short_name)
                        else -> UrlUtils.extractShortDomain(tab.url).ifBlank { defaultTitle }
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pillText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
