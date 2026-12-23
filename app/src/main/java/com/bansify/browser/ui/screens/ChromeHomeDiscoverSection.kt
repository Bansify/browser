package com.bansify.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.bansify.browser.data.DiscoverArticle
import com.bansify.browser.data.DiscoverFeedState
import com.bansify.browser.ui.components.DiscoverArticleCard
import com.bansify.browser.ui.components.DiscoverEmptyErrorCard
import com.bansify.browser.ui.components.DiscoverLoadingPlaceholderCard
import com.bansify.browser.ui.components.DiscoverPullMoreFooterCard
import com.bansify.browser.ui.components.DiscoverSectionHeader

/**
 * Pull-more overscroll detector at the bottom of the Home Discover feed.
 * Only engages when the list is already resting at the bottom (`consumed.y == 0f`)
 * so normal scrolling never triggers an accidental refresh.
 */
@Composable
internal fun rememberDiscoverPullMoreConnection(
    showDiscoverSection: Boolean,
    isRefreshingMore: Boolean,
    isDiscoverVisible: Boolean,
    listState: LazyListState,
    pullMoreThresholdPx: Float,
    getOffsetPx: () -> Float,
    setOffsetPx: (Float) -> Unit,
    onRefreshDiscoverMore: (Boolean) -> Unit
): NestedScrollConnection = remember(
    showDiscoverSection,
    isRefreshingMore,
    isDiscoverVisible,
    listState,
    pullMoreThresholdPx
) {
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!showDiscoverSection) return Offset.Zero
            if (source != NestedScrollSource.UserInput) {
                if (getOffsetPx() != 0f) setOffsetPx(0f)
                return Offset.Zero
            }
            val current = getOffsetPx()
            if (current > 0f && available.y > 0f) {
                val consumed = minOf(current, available.y)
                setOffsetPx(current - consumed)
                return Offset(0f, consumed)
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (!showDiscoverSection || isRefreshingMore || source != NestedScrollSource.UserInput) {
                return Offset.Zero
            }
            if (!listState.canScrollForward &&
                consumed.y == 0f &&
                available.y < -1f &&
                isDiscoverVisible
            ) {
                val delta = (-available.y) * 0.45f
                setOffsetPx((getOffsetPx() + delta).coerceIn(0f, pullMoreThresholdPx * 1.2f))
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (showDiscoverSection &&
                getOffsetPx() >= pullMoreThresholdPx &&
                available.y <= 100f &&
                !isRefreshingMore
            ) {
                setOffsetPx(0f)
                onRefreshDiscoverMore(true)
            } else {
                setOffsetPx(0f)
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            setOffsetPx(0f)
            return Velocity.Zero
        }
    }
}

/**
 * Renders the Home Discover news header, loading skeleton, error card, 1-to-4-column article grid,
 * and pull-more footer inside [ChromeHomeScreen]'s `LazyColumn`.
 */
internal fun LazyListScope.chromeHomeDiscoverSection(
    discoverState: DiscoverFeedState,
    discoverColumns: Int,
    discoverRows: List<List<DiscoverArticle>>,
    pullMoreProgress: Float,
    onOpenUrl: (String) -> Unit,
    onRefreshDiscoverMore: (Boolean) -> Unit
) {
    item(key = "ntp_discover_header", contentType = "discover_header") {
        DiscoverSectionHeader(
            isRefreshing = discoverState.isRefreshingMore,
            onRefreshClick = { onRefreshDiscoverMore(false) }
        )
    }

    when {
        discoverState.isLoading && discoverState.articles.isEmpty() -> {
            item(key = "ntp_discover_loading", contentType = "discover_skeleton") {
                if (discoverColumns == 1) {
                    DiscoverLoadingPlaceholderCard()
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(discoverColumns) {
                            DiscoverLoadingPlaceholderCard(
                                modifier = Modifier.weight(1f),
                                applyOuterPadding = false,
                                compactDesktop = true
                            )
                        }
                    }
                }
            }
        }

        discoverState.articles.isEmpty() && discoverState.errorMessage != null -> {
            item(key = "ntp_discover_error", contentType = "discover_error") {
                DiscoverEmptyErrorCard(
                    message = discoverState.errorMessage,
                    onRetry = { onRefreshDiscoverMore(false) }
                )
            }
        }

        discoverState.articles.isNotEmpty() -> {
            if (discoverColumns == 1) {
                items(
                    items = discoverState.articles,
                    key = { article -> "ntp_discover_article_${article.id}" },
                    contentType = { "discover_article" }
                ) { article ->
                    DiscoverArticleCard(
                        article = article,
                        onClick = { onOpenUrl(article.url) }
                    )
                }
            } else {
                items(
                    items = discoverRows,
                    key = { row -> "ntp_discover_row_${row.first().id}" },
                    contentType = { "discover_article_row" }
                ) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        row.forEach { article ->
                            DiscoverArticleCard(
                                article = article,
                                onClick = { onOpenUrl(article.url) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                applyOuterPadding = false,
                                compactDesktop = true
                            )
                        }
                        repeat(discoverColumns - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            item(key = "ntp_discover_footer", contentType = "discover_footer") {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    DiscoverPullMoreFooterCard(
                        pullProgress = pullMoreProgress,
                        isRefreshing = discoverState.isRefreshingMore,
                        onTriggerRefresh = { onRefreshDiscoverMore(true) }
                    )
                }
            }
        }
    }
}
