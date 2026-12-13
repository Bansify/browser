package com.bansify.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.bansifyPastelPairForKey
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.companionPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoSurface
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

/**
 * Open / Recent Tabs row at the bottom of the Home Page, rendering each tab using the exact same
 * Tab Switcher Grid Card preview design (`[Favicon] [Title] [×]` header + full live portrait page
 * screenshot or expressive preview surface) with NO section heading above the row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecentTabsPreviewRow(
    recentTabs: List<BrowserTab>,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit
) {
    if (recentTabs.isEmpty()) return

    val isDark = LocalIsDarkBrowserTheme.current

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ntp_recent_tabs_section"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(
            items = recentTabs,
            key = { _, tab -> "recent_tab_${tab.id}" }
        ) { index, tab ->
            HomeTabPreviewCard(
                tab = tab,
                cardIndex = index,
                isDark = isDark,
                onClick = { onSelectTab(tab.id) },
                onClose = { onCloseTab(tab.id) }
            )
        }
    }
}

@Composable
private fun HomeTabPreviewCard(
    tab: BrowserTab,
    cardIndex: Int,
    isDark: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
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
        tab.isIncognito -> IncognitoSurface
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> lerp(BansifyTokens.DarkContainerHigh, cardPastel.container, 0.15f)
        else -> lerp(BansifyTokens.LightContainer, cardPastel.container, 0.52f)
    }

    val headerTextColor = when {
        tab.isIncognito -> Color(0xFFF3F2F8)
        isSimpleTheme -> MaterialTheme.colorScheme.onSurface
        isDark -> BansifyTokens.DarkOnSurface
        else -> cardPastel.onContainer
    }
    val headerIconTint = when {
        tab.isIncognito -> Color(0xFFBDB9CD)
        isSimpleTheme -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> cardPastel.container
        else -> cardPastel.onContainer.copy(alpha = 0.82f)
    }

    val borderStroke = when {
        groupAccent != null -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.75f))
        isSimpleTheme -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        isDark -> BorderStroke(1.dp, cardPastel.container.copy(alpha = 0.24f))
        else -> BorderStroke(1.dp, cardPastel.onContainer.copy(alpha = 0.14f))
    }

    val rawTitle = remember(tab.title, tab.url, defaultTabTitle) {
        tab.title.ifBlank {
            if (tab.isNewTab) defaultTabTitle else tab.url.hostLabel()
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = expressiveCardBg),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .width(164.dp)
            .height(220.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                BansifyFeedback.click()
                onClick()
            }
            .testTag("ntp_recent_tab_${tab.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!isSimpleTheme) {
                        Modifier.drawBehind {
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
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(start = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    tab.isIncognito && tab.isNewTab -> {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh
                                    else cardPastel.container.copy(alpha = 0.22f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            IncognitoIcon(size = 15.dp, tint = headerTextColor)
                        }
                    }
                    tab.isNewTab -> {
                        NewTabHeaderBadge(
                            pastel = cardPastel,
                            isDark = isDark,
                            size = 24.dp
                        )
                    }
                    else -> {
                        SiteAvatar(
                            title = rawTitle,
                            url = tab.url,
                            favicon = tab.favicon,
                            size = 24.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = rawTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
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
                        .testTag("ntp_recent_tab_close_${tab.id}"),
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
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val innerPreviewBg = when {
                tab.isIncognito -> IncognitoBackground
                isSimpleTheme && isDark -> MaterialTheme.colorScheme.background
                isDark -> BansifyTokens.DarkBackground
                else -> Color.White
            }
            val innerBorderColor = when {
                isSimpleTheme -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                isDark -> cardPastel.container.copy(alpha = 0.18f)
                else -> cardPastel.onContainer.copy(alpha = 0.10f)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(innerPreviewBg)
                    .border(1.dp, innerBorderColor, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.TopCenter
            ) {
                val thumb = remember(tab.thumbnail) { tab.thumbnail?.asImageBitmap() }
                when {
                    tab.isNewTab -> {
                        NewTabPageCardPreview(
                            isIncognito = tab.isIncognito,
                            isDark = isDark
                        )
                    }
                    thumb != null -> {
                        Image(
                            bitmap = thumb,
                            contentDescription = rawTitle,
                            contentScale = ContentScale.FillWidth,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        NeutralPagePreviewPlaceholder(
                            pastel = cardPastel,
                            isDark = isDark
                        )
                    }
                }
            }
        }
    }
}
