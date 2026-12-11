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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ServiceId
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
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

internal data class BansifyDiscoverFeedItem(
    val id: String,
    val imageRes: Int,
    val category: String,
    val badge: String,
    val title: String,
    val description: String,
    val onClick: () -> Unit
)

/**
 * Chrome Discover / News-style vertical feed placed below the home dock cards.
 * Showcases all 5 official Bansify 16:9 feature & announcement cards with a publisher row,
 * bold article headline, and rich description underneath each banner image.
 */
@Composable
internal fun BansifyDiscoverFeedSection(
    onOpenUrl: (String) -> Unit,
    onOpenService: (ServiceId) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val cardContainer = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainer else if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = when {
        isSimpleTheme -> MaterialTheme.colorScheme.outlineVariant
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.22f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val titleColor = if (isSimpleTheme) MaterialTheme.colorScheme.onSurface else if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val bodyColor = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accentColor = if (isSimpleTheme) MaterialTheme.colorScheme.primary else if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val badgeBg = when {
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> BansifyTokens.DarkContainerHighest
        else -> BansifyPastelPalette.Purple.container.copy(alpha = 0.75f)
    }

    val feedItems = remember(onOpenUrl, onOpenService) {
        listOf(
            BansifyDiscoverFeedItem(
                id = "browser_next_gen",
                imageRes = R.drawable.home_banner_browser,
                category = "Flagship Release",
                badge = "Made in India",
                title = "Bansify Browser: The Next-Gen Browser Built in India, for India",
                description = "Experience a faster, smarter, and seamless web experience with built-in privacy protection, expressive Material design, and deep integration across the Bansify ecosystem.",
                onClick = { onOpenUrl("https://bansify.com") }
            ),
            BansifyDiscoverFeedItem(
                id = "bansify_mail",
                imageRes = R.drawable.home_banner_mail,
                category = "Bansify Ecosystem",
                badge = "Encrypted",
                title = "Bansify Mail: India's Secure & End-to-End Encrypted Email System",
                description = "Upgrade to a zero-spam smart inbox with lightning-fast delivery, end-to-end encryption, and multi-language Indian support crafted for privacy-first communication.",
                onClick = { onOpenService(ServiceId.MAIL) }
            ),
            BansifyDiscoverFeedItem(
                id = "launch_offer_free",
                imageRes = R.drawable.home_banner_offer,
                category = "Limited-Time Offer",
                badge = "₹0 Free",
                title = "All Is Free for Now: Unlock Lifetime Pro Access & Verified Blue Tick at ₹0",
                description = "Early users get unlimited cloud storage, a verified Blue Tick on Bansify accounts, and lifetime Pro membership benefits at zero rupees with no hidden charges.",
                onClick = { onOpenService(ServiceId.ACCOUNTS) }
            ),
            BansifyDiscoverFeedItem(
                id = "building_fast_updates",
                imageRes = R.drawable.home_banner_updates,
                category = "Rapid Engineering",
                badge = "5–10x Daily",
                title = "Building Fast for You: 5 to 10 Daily Updates & Non-Stop New Features",
                description = "Our developers push 5–10 live updates every day to bring you instant speed boosts, audio upgrades, and fresh interface polish. Thank you for your support as we craft India's browser!",
                onClick = { onOpenUrl("https://bansify.com") }
            ),
            BansifyDiscoverFeedItem(
                id = "help_us_improve",
                imageRes = R.drawable.home_banner_feedback,
                category = "Community & Support",
                badge = "1–3 Days Fix",
                title = "Help Us Improve Bansify: Report Bugs & Get Fixes Within 1 to 3 Days",
                description = "Found a bug or have a feature idea? Submit a report via Menu > Help & Feedback with optional screenshots and our team will resolve it within 24 to 72 hours.",
                onClick = { onOpenUrl("https://bansify.com") }
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("ntp_discover_feed_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        feedItems.forEach { item ->
            val cardShape = RoundedCornerShape(24.dp)
            Surface(
                shape = cardShape,
                color = cardContainer,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .border(1.dp, cardBorder, cardShape)
                    .clickable {
                        BansifyFeedback.click()
                        item.onClick()
                    }
                    .testTag("ntp_discover_card_${item.id}")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top 16:9 Discover Article Image
                    Image(
                        painter = painterResource(id = item.imageRes),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )

                    // Bottom Article Metadata, Headline & Description
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.bansify_logo),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                                Text(
                                    text = "Bansify • ${item.category}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(BansifyTokens.FullShape)
                                    .background(badgeBg, BansifyTokens.FullShape)
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = item.badge,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = item.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 21.sp,
                            color = titleColor
                        )

                        Spacer(Modifier.height(6.dp))

                        Text(
                            text = item.description,
                            fontSize = 13.sp,
                            lineHeight = 18.5.sp,
                            color = bodyColor
                        )

                        Spacer(Modifier.height(10.dp))

                        // Subtle normal-styled pill at the bottom of the description: "Image by Bansify AI"
                        Box(
                            modifier = Modifier
                                .clip(BansifyTokens.FullShape)
                                .background(
                                    color = when {
                                        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        isDark -> BansifyTokens.DarkContainerHigh
                                        else -> BansifyTokens.LightSurfaceContainerLow
                                    },
                                    shape = BansifyTokens.FullShape
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = cardBorder,
                                    shape = BansifyTokens.FullShape
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("ntp_discover_ai_pill_${item.id}")
                        ) {
                            Text(
                                text = "Image by Bansify AI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = bodyColor
                            )
                        }
                    }
                }
            }
        }
    }
}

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
