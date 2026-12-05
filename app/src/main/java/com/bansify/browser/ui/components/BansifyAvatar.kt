package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * Account avatar: the real picture when the account has one, the coloured initial otherwise.
 *
 * The initial is drawn underneath, so there is never an empty frame while the image decodes —
 * Coil answers from memory or disk almost instantly, and only the first load ever shows the
 * letter. The URL carries the account's `updated_at` so a changed picture is a new cache key
 * instead of a stale image that never refreshes.
 */
@Composable
fun BansifyAvatar(
    avatarUrl: String,
    avatarUpdatedAt: String,
    initial: String,
    background: Color,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold
        )
        if (avatarUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(versionedUrl(avatarUrl, avatarUpdatedAt))
                    .crossfade(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }
    }
}

/** Same picture, same URL; changed picture, different URL, so the cache cannot go stale. */
private fun versionedUrl(url: String, version: String): String {
    if (version.isBlank()) return url
    val separator = if (url.contains('?')) '&' else '?'
    return "$url${separator}v=$version"
}
