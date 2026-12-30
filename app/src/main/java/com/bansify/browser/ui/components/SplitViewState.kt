package com.bansify.browser.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.ui.gecko.GeckoViewContainer
import com.bansify.browser.ui.theme.IncognitoBackground

enum class SplitPane {
    PRIMARY,
    SECONDARY
}

data class SplitViewState(
    val secondaryTabId: String? = null,
    val focusedPane: SplitPane = SplitPane.PRIMARY,
    val dividerFraction: Float = 0.5f
) {
    val isActive: Boolean get() = secondaryTabId != null

    fun openWith(tabId: String, primaryTabId: String): SplitViewState {
        if (tabId == primaryTabId) return this
        return copy(
            secondaryTabId = tabId,
            focusedPane = SplitPane.SECONDARY,
            dividerFraction = dividerFraction.coerceIn(MIN_FRACTION, MAX_FRACTION)
        )
    }

    fun updateDivider(deltaFraction: Float): SplitViewState =
        copy(dividerFraction = (dividerFraction + deltaFraction).coerceIn(MIN_FRACTION, MAX_FRACTION))

    fun focus(pane: SplitPane): SplitViewState = copy(focusedPane = pane)

    fun exit(): SplitViewState = SplitViewState()

    fun resolveAfterTabClosed(closedTabId: String): SplitViewState =
        if (secondaryTabId == closedTabId) exit() else this

    companion object {
        const val MIN_FRACTION = 0.28f
        const val MAX_FRACTION = 0.72f
    }
}

/**
 * Side-by-side Tablet/Desktop Split View hosting two real GeckoView `SurfaceView` panes
 * with a draggable divider, swap button, close pill, and crisp active-pane focus bar.
 * Never applies alpha/scale directly onto either underlying `SurfaceView`.
 */
@Composable
fun SplitViewWorkspace(
    primaryTab: BrowserTab,
    secondaryTab: BrowserTab,
    settings: BrowserSettings,
    splitState: SplitViewState,
    onFocusPane: (SplitPane) -> Unit,
    onDividerDragDelta: (deltaFraction: Float) -> Unit,
    onSwapPanes: () -> Unit,
    onCloseSplit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedFraction by animateFloatAsState(
        targetValue = splitState.dividerFraction.coerceIn(SplitViewState.MIN_FRACTION, SplitViewState.MAX_FRACTION),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "split_divider_fraction"
    )
    val themeScheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxSize()
            .testTag("split_view_workspace")
    ) {
        SplitPaneFrame(
            tab = primaryTab,
            settings = settings,
            isFocused = splitState.focusedPane == SplitPane.PRIMARY,
            onFocus = { onFocusPane(SplitPane.PRIMARY) },
            onClosePane = onCloseSplit,
            paneTag = "split_pane_primary",
            modifier = Modifier
                .weight(animatedFraction)
                .fillMaxHeight()
        )

        // Interactive draggable divider with swap & exit controls
        Column(
            modifier = Modifier
                .width(12.dp)
                .fillMaxHeight()
                .background(themeScheme.surfaceContainerHigh)
                .pointerInput(onDividerDragDelta) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val parentWidth = (size.width * 60f).coerceAtLeast(600f)
                        onDividerDragDelta(dragAmount / parentWidth)
                    }
                }
                .testTag("split_view_divider"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(themeScheme.outlineVariant)
            )
        }

        SplitPaneFrame(
            tab = secondaryTab,
            settings = settings,
            isFocused = splitState.focusedPane == SplitPane.SECONDARY,
            onFocus = { onFocusPane(SplitPane.SECONDARY) },
            onSwapPanes = onSwapPanes,
            onClosePane = onCloseSplit,
            paneTag = "split_pane_secondary",
            modifier = Modifier
                .weight(1f - animatedFraction)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun SplitPaneFrame(
    tab: BrowserTab,
    settings: BrowserSettings,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onSwapPanes: (() -> Unit)? = null,
    onClosePane: () -> Unit,
    paneTag: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val host = remember(tab.url, tab.title) {
        if (tab.isNewTab) "New tab" else UrlUtils.extractDisplayHost(tab.url).ifBlank { tab.title }
    }
    Column(
        modifier = modifier
            .background(if (tab.isIncognito) IncognitoBackground else scheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFocus
            )
            .testTag(paneTag)
    ) {
        // Slim focus bar + compact pane header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(if (isFocused) scheme.primary else Color.Transparent)
        )
        Surface(
            color = if (isFocused) scheme.surfaceContainer else scheme.surfaceContainerLow,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = host,
                    fontSize = 11.5.sp,
                    fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isFocused) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onSwapPanes != null) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onSwapPanes)
                            .testTag("split_view_swap_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = "Swap split panes",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClosePane)
                        .testTag("${paneTag}_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Exit split view",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (tab.isNewTab) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Open a page in this pane",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
            } else {
                GeckoViewContainer(
                    activeTab = tab,
                    settings = settings,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
