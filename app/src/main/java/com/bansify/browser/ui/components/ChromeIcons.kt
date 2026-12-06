package com.bansify.browser.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.UrlUtils

/**
 * Authentic Chrome Android Incognito Hat & Glasses vector drawn crisp on Canvas.
 */
@Composable
fun IncognitoIcon(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Hat crown (trapezoid)
        val hatPath = Path().apply {
            moveTo(w * 0.27f, h * 0.44f)
            lineTo(w * 0.35f, h * 0.14f)
            lineTo(w * 0.65f, h * 0.14f)
            lineTo(w * 0.73f, h * 0.44f)
            close()
        }
        drawPath(path = hatPath, color = tint)

        // Hat brim
        drawLine(
            color = tint,
            start = Offset(w * 0.10f, h * 0.48f),
            end = Offset(w * 0.90f, h * 0.48f),
            strokeWidth = h * 0.085f,
            cap = StrokeCap.Round
        )

        // Glasses left & right lenses
        val lensRadius = w * 0.145f
        val lensY = h * 0.72f
        val leftCenter = Offset(w * 0.31f, lensY)
        val rightCenter = Offset(w * 0.69f, lensY)
        val strokeW = h * 0.075f

        drawCircle(
            color = tint,
            radius = lensRadius,
            center = leftCenter,
            style = Stroke(width = strokeW)
        )
        drawCircle(
            color = tint,
            radius = lensRadius,
            center = rightCenter,
            style = Stroke(width = strokeW)
        )

        // Glasses bridge
        drawLine(
            color = tint,
            start = Offset(leftCenter.x + lensRadius, lensY - h * 0.02f),
            end = Offset(rightCenter.x - lensRadius, lensY - h * 0.02f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Authentic Chrome Android rounded-square tab counter badge.
 * Displays ":D" when count >= 100 just like real Chrome!
 */
@Composable
fun ChromeTabCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    filled: Boolean = false,
    contentColor: Color = color
) {
    val label = if (count > 99) ":D" else count.coerceAtLeast(0).toString()
    val fontSize = when {
        count > 99 -> 10.sp
        count >= 10 -> 10.5.sp
        else -> 12.sp
    }

    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .then(
                if (filled) {
                    Modifier.background(color)
                } else {
                    Modifier.border(
                        border = BorderStroke(1.8.dp, color),
                        shape = RoundedCornerShape(5.dp)
                    )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Renders a live WebView or cached website favicon bitmap if present, or a crisp Bansify
 * Expressive pastel monogram badge while loading / offline.
 */
@Composable
fun SiteAvatar(
    title: String,
    url: String,
    favicon: Bitmap? = null,
    accentColor: Long? = null,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val cacheRevision by com.bansify.browser.browser.FaviconCache.revision.collectAsState()
    var cachedFavicon by remember(url, favicon, cacheRevision) {
        mutableStateOf(favicon ?: com.bansify.browser.browser.FaviconCache.get(url))
    }
    LaunchedEffect(url, favicon) {
        if (favicon != null) {
            com.bansify.browser.browser.FaviconCache.put(url, favicon)
            cachedFavicon = favicon
        } else {
            val existing = com.bansify.browser.browser.FaviconCache.get(url)
            if (existing != null) {
                cachedFavicon = existing
            } else if (url.isNotBlank() && !url.startsWith("bansify://") && !url.startsWith("about:")) {
                val fetched = com.bansify.browser.browser.FaviconCache.loadOrFetch(url)
                if (fetched != null) {
                    cachedFavicon = fetched
                }
            }
        }
    }

    val bitmap = remember(cachedFavicon) { cachedFavicon?.asImageBitmap() }
    val pastel = remember(url, title) {
        bansifyPastelPairForKey(url.ifBlank { title })
    }
    val containerColor = remember(bitmap, accentColor, pastel) {
        when {
            bitmap != null -> Color.White.copy(alpha = 0.92f)
            accentColor != null -> Color(accentColor).copy(alpha = 0.24f)
            else -> pastel.container
        }
    }
    val fgColor = remember(accentColor, pastel) {
        if (accentColor != null) Color(accentColor) else pastel.onContainer
    }
    val letter = remember(title, url) {
        UrlUtils.extractFirstLetter(title, url)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .size(size * 0.78f)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = letter,
                color = fgColor,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
