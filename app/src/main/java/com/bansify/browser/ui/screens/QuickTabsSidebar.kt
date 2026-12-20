package com.bansify.browser.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.bansifyPastelPairForKey
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoPrimary
import com.bansify.browser.ui.theme.IncognitoSurface
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Fast right-edge swipe-in Quick Tabs Sidebar for the Home page.
 *
 * Opens smoothly from the right edge to ~66% of the screen width (`248.dp..368.dp`),
 * showing a crisp list-wise tab view with persistent fallback thumbnails, one-tap switching,
 * quick close, Normal/Incognito toggle, and shortcut to the full Tab Switcher grid.
 */
@Composable
fun HomeQuickTabsSidebarOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    activeIsIncognito: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (isIncognito: Boolean) -> Unit,
    onOpenFullTabSwitcher: (showIncognito: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current

    var showingIncognito by remember(activeIsIncognito) { mutableStateOf(activeIsIncognito) }
    var isOpen by remember { mutableStateOf(false) }

    // 0f = closed, 1f = fully open
    val progress = remember { Animatable(0f) }

    fun animateToOpen() {
        isOpen = true
        BansifyFeedback.selection()
        scope.launch {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.84f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    fun animateToClosed() {
        isOpen = false
        scope.launch {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    LaunchedEffect(activeIsIncognito) {
        showingIncognito = activeIsIncognito
    }

    BackHandler(enabled = isOpen || progress.value > 0.05f) {
        animateToClosed()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val sidebarWidthDp = (maxWidth * 0.66f).coerceIn(248.dp, 368.dp)
        val sidebarWidthPx = with(density) { sidebarWidthDp.toPx() }.coerceAtLeast(1f)
        val openFraction = progress.value.coerceIn(0f, 1f)

        // Right-edge swipe trigger strip + sleek tappable pill handle when closed
        if (openFraction < 0.02f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(0.72f)
                    .width(26.dp)
                    .pointerInput("quick_tabs_edge_open") {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount < 0f || totalDrag < 0f) {
                                    change.consume()
                                    totalDrag += dragAmount
                                    val next = (-totalDrag / sidebarWidthPx).coerceIn(0f, 1f)
                                    scope.launch { progress.snapTo(next) }
                                }
                            },
                            onDragEnd = {
                                if (progress.value >= 0.20f || totalDrag <= -56f) {
                                    animateToOpen()
                                } else {
                                    animateToClosed()
                                }
                            },
                            onDragCancel = { animateToClosed() }
                        )
                    }
                    .testTag("home_quick_tabs_edge_zone"),
                contentAlignment = Alignment.CenterEnd
            ) {
                // Sleek vertical edge pill (48.dp minimum touch target wrapper via Box)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(width = 24.dp, height = 64.dp)
                        .clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { animateToOpen() }
                        )
                        .testTag("home_quick_tabs_handle"),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    val handleColor = when {
                        activeIsIncognito -> IncognitoPrimary.copy(alpha = 0.65f)
                        isDark -> BansifyTokens.DarkPrimary.copy(alpha = 0.55f)
                        else -> BansifyTokens.LightPrimary.copy(alpha = 0.45f)
                    }
                    Box(
                        modifier = Modifier
                            .padding(end = 3.dp)
                            .width(4.dp)
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(handleColor)
                    )
                }
            }
        }

        // Dimmed scrim backdrop while sidebar is dragging or open
        if (openFraction > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f * openFraction))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { animateToClosed() }
                    )
                    .testTag("home_quick_tabs_scrim")
            )
        }

        // Sliding 66%-width Quick Tabs panel anchored to right edge
        if (openFraction > 0.005f) {
            val offsetX = ((1f - openFraction) * sidebarWidthPx).roundToInt()
            val normalTabs = remember(tabs) { tabs.filter { !it.isIncognito } }
            val incognitoTabs = remember(tabs) { tabs.filter { it.isIncognito } }
            val visibleTabs = if (showingIncognito) incognitoTabs else normalTabs

            val panelBg = when {
                showingIncognito -> IncognitoSurface
                isSimple -> MaterialTheme.colorScheme.surfaceContainerLow
                isDark -> BansifyTokens.DarkSurfaceContainerLow
                else -> BansifyTokens.LightBackground
            }
            val panelBorder = when {
                showingIncognito -> IncognitoPrimary.copy(alpha = 0.25f)
                isDark -> Color.White.copy(alpha = 0.10f)
                else -> Color.Black.copy(alpha = 0.08f)
            }
            val onPanel = if (showingIncognito) Color.White else MaterialTheme.colorScheme.onSurface
            val mutedOnPanel = if (showingIncognito) {
                Color.White.copy(alpha = 0.68f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            val accentColor = if (showingIncognito) {
                IncognitoPrimary
            } else if (isSimple) {
                MaterialTheme.colorScheme.primary
            } else if (isDark) {
                BansifyTokens.DarkPrimary
            } else {
                BansifyTokens.LightPrimary
            }

            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                color = panelBg,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, panelBorder),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(sidebarWidthDp)
                    .fillMaxHeight()
                    .offset { IntOffset(offsetX, 0) }
                    .pointerInput("quick_tabs_panel_drag") {
                        var dragSum = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragSum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount > 0f || dragSum > 0f) {
                                    change.consume()
                                    dragSum += dragAmount
                                    val next = (1f - dragSum / sidebarWidthPx).coerceIn(0f, 1f)
                                    scope.launch { progress.snapTo(next) }
                                }
                            },
                            onDragEnd = {
                                if (progress.value < 0.72f || dragSum >= 90f) {
                                    animateToClosed()
                                } else {
                                    animateToOpen()
                                }
                            },
                            onDragCancel = { animateToOpen() }
                        )
                    }
                    .testTag("home_quick_tabs_sidebar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (showingIncognito) "Incognito" else "Quick Tabs",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp
                                    ),
                                    color = onPanel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "${visibleTabs.size}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor
                                    )
                                }
                            }
                            Text(
                                text = "Swipe right to close",
                                fontSize = 11.sp,
                                color = mutedOnPanel
                            )
                        }
                        IconButton(
                            onClick = {
                                animateToClosed()
                                onOpenFullTabSwitcher(showingIncognito)
                            },
                            modifier = Modifier.testTag("quick_tabs_open_grid_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GridView,
                                contentDescription = "Open full tab grid",
                                tint = onPanel,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Normal / Incognito quick mode chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SidebarModePill(
                            label = "Tabs (${normalTabs.size})",
                            selected = !showingIncognito,
                            accentColor = accentColor,
                            onPanel = onPanel,
                            onClick = { showingIncognito = false },
                            modifier = Modifier.weight(1f).testTag("quick_tabs_mode_normal")
                        )
                        SidebarModePill(
                            label = "Private (${incognitoTabs.size})",
                            selected = showingIncognito,
                            accentColor = IncognitoPrimary,
                            onPanel = onPanel,
                            onClick = { showingIncognito = true },
                            modifier = Modifier.weight(1f).testTag("quick_tabs_mode_incognito")
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = mutedOnPanel.copy(alpha = 0.18f),
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    // Fast list-wise tab rows
                    if (visibleTabs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tab,
                                    contentDescription = null,
                                    tint = mutedOnPanel.copy(alpha = 0.55f),
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = if (showingIncognito) "No private tabs open" else "No open tabs",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = mutedOnPanel
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("quick_tabs_list"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = visibleTabs,
                                key = { _, tab -> "qt_${tab.id}" }
                            ) { idx, tab ->
                                QuickTabListRow(
                                    tab = tab,
                                    index = idx,
                                    isActive = tab.id == activeTabId,
                                    isDark = isDark || showingIncognito,
                                    accentColor = accentColor,
                                    onSelect = {
                                        BansifyFeedback.click()
                                        animateToClosed()
                                        onSelectTab(tab.id)
                                    },
                                    onClose = {
                                        BansifyFeedback.click()
                                        onCloseTab(tab.id)
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = mutedOnPanel.copy(alpha = 0.18f)
                    )

                    // Bottom fast actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                BansifyFeedback.click()
                                animateToClosed()
                                onNewTab(showingIncognito)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = if (showingIncognito) IncognitoBackground else MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_tabs_new_tab_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (showingIncognito) "New Private" else "New Tab",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarModePill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onPanel: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.18f) else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor.copy(alpha = 0.55f) else onPanel.copy(alpha = 0.12f)
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else onPanel.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickTabListRow(
    tab: BrowserTab,
    index: Int,
    isActive: Boolean,
    isDark: Boolean,
    accentColor: Color,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val pastel = remember(tab.id, tab.url, index) {
        if (tab.isNewTab) bansifyPastelPair(index) else bansifyPastelPairForKey(tab.url.ifBlank { tab.id })
    }
    val host = remember(tab.url) {
        runCatching { Uri.parse(tab.url).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
    }
    val title = remember(tab.title, host, tab.isNewTab, tab.isIncognito) {
        when {
            tab.isNewTab && tab.isIncognito -> "Incognito Tab"
            tab.isNewTab -> "Home"
            tab.title.isNotBlank() && !tab.title.equals("about:blank", ignoreCase = true) -> tab.title
            host.isNotBlank() -> host
            else -> "Open Tab"
        }
    }
    val cardBg = when {
        tab.isIncognito && isActive -> IncognitoPrimary.copy(alpha = 0.16f)
        tab.isIncognito -> IncognitoBackground.copy(alpha = 0.72f)
        isActive -> accentColor.copy(alpha = if (isDark) 0.18f else 0.12f)
        isDark -> BansifyTokens.DarkContainer
        else -> Color.White
    }
    val borderColor = if (isActive) {
        accentColor.copy(alpha = 0.75f)
    } else if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(if (isActive) 1.5.dp else 0.75.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .testTag("quick_tab_row_${tab.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, top = 7.dp, bottom = 7.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Compact persistent fallback thumbnail preview
            Box(
                modifier = Modifier
                    .width(50.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.75.dp, borderColor, RoundedCornerShape(10.dp))
            ) {
                TabThumbnailImage(
                    tab = tab,
                    pastel = pastel,
                    isDark = isDark,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    compact = true,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (tab.isIncognito) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (tab.isIncognito && tab.isNewTab) {
                        IncognitoIcon(size = 12.dp, tint = IncognitoPrimary)
                    } else if (!tab.isNewTab) {
                        SiteAvatar(
                            title = title,
                            url = tab.url,
                            favicon = tab.favicon,
                            size = 14.dp
                        )
                    }
                    Text(
                        text = when {
                            tab.isNewTab -> stringResource(R.string.new_tab)
                            host.isNotBlank() -> host
                            else -> tab.url.take(32)
                        },
                        fontSize = 11.sp,
                        color = if (tab.isIncognito) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("quick_tab_close_${tab.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close tab",
                    tint = if (tab.isIncognito) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
