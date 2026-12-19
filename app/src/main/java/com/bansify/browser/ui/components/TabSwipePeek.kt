package com.bansify.browser.ui.components

import androidx.core.net.toUri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Compact header bar preview that slides in seamlessly alongside the active header
 * during a Chrome-style horizontal full-header tab swipe.
 */
@Composable
internal fun AdjacentHeaderPeekStrip(
    tab: BrowserTab,
    height: Dp,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val pillBg = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    val label = remember(tab.url, tab.title, tab.isNewTab, tab.isIncognito) {
        when {
            tab.isNewTab && tab.isIncognito -> "New Incognito tab"
            tab.isNewTab -> "Home"
            else -> tab.url
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .trimEnd('/')
                .ifBlank { tab.title.ifBlank { "Tab" } }
        }
    }
    val faviconBitmap = remember(tab.favicon) { tab.favicon?.asImageBitmap() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(21.dp),
            color = pillBg,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .border(1.dp, borderColor, RoundedCornerShape(21.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        faviconBitmap != null && !tab.isNewTab -> {
                            Image(
                                bitmap = faviconBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(16.dp).clip(CircleShape)
                            )
                        }
                        tab.isIncognito -> IncognitoIcon(size = 13.dp, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        tab.isNewTab -> Icon(
                            imageVector = Icons.Outlined.Home,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Full-viewport peeking preview of the adjacent tab shown during horizontal header swiping.
 * Displays the captured tab thumbnail when available, or a clean branded page card fallback.
 */
@Composable
internal fun AdjacentTabPeekCard(
    tab: BrowserTab,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val thumbBitmap = remember(tab.thumbnail) { tab.thumbnail?.asImageBitmap() }
    val faviconBitmap = remember(tab.favicon) { tab.favicon?.asImageBitmap() }
    val host = remember(tab.url) {
        runCatching { tab.url.toUri().host?.removePrefix("www.").orEmpty() }.getOrDefault("")
    }
    val displayTitle = remember(tab.title, host, tab.isNewTab, tab.isIncognito) {
        when {
            tab.isNewTab && tab.isIncognito -> "Incognito Tab"
            tab.isNewTab -> "Home"
            tab.title.isNotBlank() -> tab.title
            host.isNotBlank() -> host
            else -> "Open Tab"
        }
    }
    val bgColor = if (tab.isIncognito) {
        com.bansify.browser.ui.theme.IncognitoBackground
    } else {
        expressiveCanvasColor()
    }
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .border(0.75.dp, borderColor)
    ) {
        if (thumbBitmap != null && !tab.isNewTab) {
            Image(
                bitmap = thumbBitmap,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle top title pill so the user can clearly identify the incoming tab
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = if (isDark) 0.45f else 0.18f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (faviconBitmap != null) {
                            Image(
                                bitmap = faviconBitmap,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).clip(CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (tab.isIncognito) {
                        Color.White.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    },
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            faviconBitmap != null && !tab.isNewTab -> Image(
                                bitmap = faviconBitmap,
                                contentDescription = null,
                                modifier = Modifier.size(34.dp).clip(CircleShape)
                            )
                            tab.isIncognito -> IncognitoIcon(size = 30.dp, tint = Color.White)
                            tab.isNewTab -> Icon(
                                imageVector = Icons.Outlined.Home,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (tab.isIncognito) Color.White else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (host.isNotBlank() && !tab.isNewTab) {
                    Text(
                        text = host,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tab.isIncognito) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
