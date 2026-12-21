package com.bansify.browser.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.ServiceId
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

/**
 * Six built-in Home starter bookmarks displayed when the user has not saved any bookmarks yet.
 * Kept strictly separate from the Room [BookmarkEntity] table so they are NEVER synced to cloud accounts.
 */
private val HOME_DEFAULT_BOOKMARKS = listOf(
    HomeDefaultBookmarkItem(title = "Maps", url = "https://maps.google.com"),
    HomeDefaultBookmarkItem(title = "News", url = "https://news.google.com"),
    HomeDefaultBookmarkItem(title = "Weather", url = "https://weather.com"),
    HomeDefaultBookmarkItem(title = "Canva", url = "https://www.canva.com"),
    HomeDefaultBookmarkItem(title = "Notion", url = "https://www.notion.so"),
    HomeDefaultBookmarkItem(title = "IMDb", url = "https://www.imdb.com")
)

/**
 * Bansify Apps Dock Card placed below Bookmarks.
 * Houses the 6 Bansify apps in a single horizontal row:
 * 1. Mail (`mail.bansify.com`)
 * 2. Drive (`drive.bansify.com`)
 * 3. Accounts (`accounts.bansify.com`)
 * 4. Notes (`notes.bansify.com`)
 * 5. Pay (`pay.bansify.com`)
 * 6. Files (File Manager)
 */
@Composable
internal fun BansifyWorkspaceSuiteSection(
    onOpenService: (ServiceId) -> Unit,
    onOpenFiles: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.78f else 0.9f)
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.20f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val dockShape = RoundedCornerShape(24.dp)

    val services = remember {
        listOf(
            ServiceId.MAIL,
            ServiceId.DRIVE,
            ServiceId.ACCOUNTS,
            ServiceId.NOTES,
            ServiceId.PAY
        )
    }

    Surface(
        shape = dockShape,
        color = cardContainer,
        shadowElevation = if (isSimple && !isDark) 2.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val waveColor = if (isDark) {
                            BansifyTokens.CardMint.copy(alpha = 0.07f)
                        } else {
                            BansifyTokens.CardMint.copy(alpha = 0.38f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.42f,
                                crestRatio = 0.26f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            services.forEach { service ->
                val pastel = service.pastel()
                val fill = when {
                    isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.92f else 0.85f)
                    isDark -> BansifyTokens.DarkContainerHighest
                    else -> pastel.container.copy(alpha = 0.85f)
                }
                val stroke = when {
                    isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.58f else 0.78f)
                    isDark -> pastel.container.copy(alpha = 0.28f)
                    else -> pastel.onContainer.copy(alpha = 0.14f)
                }
                val iconTint = when {
                    isSimple -> MaterialTheme.colorScheme.primary
                    isDark -> pastel.container
                    else -> pastel.onContainer
                }
                val simpleIconShape = RoundedCornerShape(13.dp)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            BansifyFeedback.click()
                            onOpenService(service)
                        }
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                        .testTag("ntp_service_${service.name.lowercase()}_tile"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .then(
                                if (isSimple) {
                                    Modifier
                                        .clip(simpleIconShape)
                                        .background(fill, simpleIconShape)
                                        .border(0.8.dp, stroke, simpleIconShape)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!isSimple) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val flowerPath = buildScallop12Path(this.size)
                                drawPath(path = flowerPath, color = fill)
                                drawPath(
                                    path = flowerPath,
                                    color = stroke,
                                    style = Stroke(width = 1.1.dp.toPx())
                                )
                            }
                        }
                        Icon(
                            imageVector = service.icon(),
                            contentDescription = stringResource(service.labelRes()),
                            tint = iconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = stringResource(service.labelRes()),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 6th item: Files (File Manager)
            val filesPastel = BansifyPastelPalette.Rose
            val filesFill = when {
                isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.92f else 0.85f)
                isDark -> BansifyTokens.DarkContainerHighest
                else -> filesPastel.container.copy(alpha = 0.85f)
            }
            val filesStroke = when {
                isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.58f else 0.78f)
                isDark -> filesPastel.container.copy(alpha = 0.28f)
                else -> filesPastel.onContainer.copy(alpha = 0.14f)
            }
            val filesTint = when {
                isSimple -> MaterialTheme.colorScheme.primary
                isDark -> filesPastel.container
                else -> filesPastel.onContainer
            }
            val simpleFilesShape = RoundedCornerShape(13.dp)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        BansifyFeedback.click()
                        onOpenFiles()
                    }
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .testTag("ntp_service_files_tile"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .then(
                            if (isSimple) {
                                Modifier
                                    .clip(simpleFilesShape)
                                    .background(filesFill, simpleFilesShape)
                                    .border(0.8.dp, filesStroke, simpleFilesShape)
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isSimple) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flowerPath = buildScallop12Path(this.size)
                            drawPath(path = flowerPath, color = filesFill)
                            drawPath(
                                path = flowerPath,
                                color = filesStroke,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = stringResource(R.string.service_files),
                        tint = filesTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(R.string.service_files),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Quick Shortcuts Part 2 — Bookmarks Dock Card:
 * - External heading ("Bookmarks" + "See all") lives cleanly outside above this card.
 * - Controlled independently by `settings.showNtpBookmarks` (OFF by default).
 * - When the user has saved bookmarks, displays them (6 per row, swipeable if > 6).
 * - When no user bookmarks exist yet, displays 6 built-in local starter bookmarks (`HOME_DEFAULT_BOOKMARKS`)
 *   that remain strictly local and are NEVER inserted into Room or synced to any cloud account.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeBookmarksDockCard(
    bookmarks: List<BookmarkEntity>,
    onOpenUrl: (String) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.78f else 0.9f)
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.20f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val activeDotColor = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val inactiveDotColor = if (isSimple) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    } else if (isDark) {
        BansifyTokens.DarkOnSurfaceVariant.copy(alpha = 0.35f)
    } else {
        BansifyTokens.LightOnSurfaceVariant.copy(alpha = 0.30f)
    }
    val dockShape = RoundedCornerShape(24.dp)

    val columnsPerRow = 6
    val displayItems: List<HomeDefaultBookmarkItem> = remember(bookmarks) {
        if (bookmarks.isNotEmpty()) {
            bookmarks.map { bm ->
                HomeDefaultBookmarkItem(
                    title = bm.title.ifBlank { bm.url.hostLabel() },
                    url = bm.url
                )
            }
        } else {
            HOME_DEFAULT_BOOKMARKS
        }
    }
    val pages: List<List<HomeDefaultBookmarkItem>> = remember(displayItems) {
        displayItems.chunked(columnsPerRow)
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size.coerceAtLeast(1) })
    LaunchedEffect(pages.size) {
        val safeMax = (pages.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > safeMax) {
            pagerState.scrollToPage(safeMax)
        }
    }

    Surface(
        shape = dockShape,
        color = cardContainer,
        shadowElevation = if (isSimple && !isDark) 2.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val waveColor = if (isDark) {
                            BansifyTokens.CardPurple.copy(alpha = 0.07f)
                        } else {
                            BansifyTokens.CardPurple.copy(alpha = 0.32f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.52f,
                                crestRatio = 0.28f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
            .testTag("ntp_bookmarks_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (pages.size <= 1) {
                BookmarkSingleRowPage(
                    pageItems = pages.first(),
                    columnsPerRow = columnsPerRow,
                    labelColor = labelColor,
                    onOpenUrl = onOpenUrl
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(61.dp)
                        .testTag("ntp_bookmarks_pager"),
                    verticalAlignment = Alignment.CenterVertically
                ) { pageIndex ->
                    BookmarkSingleRowPage(
                        pageItems = pages[pageIndex],
                        columnsPerRow = columnsPerRow,
                        labelColor = labelColor,
                        onOpenUrl = onOpenUrl
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .testTag("ntp_bookmarks_pager_dots")
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pages.size) { index ->
                        val isSelected = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (isSelected) 20.dp else 7.dp,
                            label = "bookmark_page_dot_width"
                        )
                        Box(
                            modifier = Modifier
                                .width(dotWidth)
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) activeDotColor else inactiveDotColor)
                                .testTag("ntp_bookmark_page_dot_$index")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkSingleRowPage(
    pageItems: List<HomeDefaultBookmarkItem>,
    columnsPerRow: Int,
    labelColor: Color,
    onOpenUrl: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(61.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        pageItems.forEach { bookmark ->
            val shortLabel = bookmark.title.firstWordLabel()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(61.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        BansifyFeedback.click()
                        onOpenUrl(bookmark.url)
                    }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                SiteAvatar(
                    title = bookmark.title,
                    url = bookmark.url,
                    size = 40.dp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = shortLabel,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        val emptySlots = (columnsPerRow - pageItems.size).coerceAtLeast(0)
        repeat(emptySlots) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
