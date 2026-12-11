package com.bansify.browser.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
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
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

/**
 * Chrome Android Tab Switcher Grid Card layout (`[Favicon] [Single-line Title] [×]` header
 * + tall portrait inner live webpage screenshot) with:
 * - Single tap to switch tab
 * - Close (`×`) button and horizontal swipe-to-close gesture
 * - Long-press drag-and-drop to group with another tab, add to an existing group, or remove from a group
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
    isBeingDragged: Boolean = false,
    isDropTargetHighlighted: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onDragStart: (Offset) -> Unit = {},
    onDragBy: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onMoveOrGroupClick: () -> Unit,
    onUngroupClick: (() -> Unit)?,
    cardIndex: Int = 0
) {
    val isDark = LocalIsDarkBrowserTheme.current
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
        isDropTargetHighlighted -> lerp(cardBgColor, activeBorderColor, 0.25f)
        isSimpleTheme -> if (tab.isIncognito) cardBgColor else MaterialTheme.colorScheme.surfaceContainer
        tab.isIncognito -> if (isActive) lerp(cardBgColor, cardPastel.container, 0.16f) else cardBgColor
        isDark -> lerp(BansifyTokens.DarkContainerHigh, cardPastel.container, if (isActive) 0.24f else 0.15f)
        else -> lerp(BansifyTokens.LightContainer, cardPastel.container, if (isActive) 0.72f else 0.52f)
    }

    val headerTextColor = when {
        tab.isIncognito -> textColor
        isSimpleTheme -> MaterialTheme.colorScheme.onSurface
        isDark -> BansifyTokens.DarkOnSurface
        else -> cardPastel.onContainer
    }
    val headerIconTint = when {
        tab.isIncognito -> mutedColor
        isSimpleTheme -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> cardPastel.container
        else -> cardPastel.onContainer.copy(alpha = 0.82f)
    }

    val borderStroke = when {
        isDropTargetHighlighted -> BorderStroke(3.dp, activeBorderColor)
        isSimpleTheme && isActive -> BorderStroke(2.dp, activeBorderColor)
        isSimpleTheme && groupAccent != null -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.75f))
        isSimpleTheme -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        isActive -> BorderStroke(
            width = 2.5.dp,
            color = if (tab.isIncognito) activeBorderColor else if (isDark) cardPastel.container else cardPastel.onContainer
        )
        groupAccent != null -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.75f))
        isDark -> BorderStroke(1.dp, cardPastel.container.copy(alpha = 0.24f))
        else -> BorderStroke(1.dp, cardPastel.onContainer.copy(alpha = 0.14f))
    }

    val scope = rememberCoroutineScope()
    val offsetX = remember(tab.id) { Animatable(0f) }
    var cardWidthPx by remember { mutableFloatStateOf(500f) }
    var cardTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = expressiveCardBg),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(
            defaultElevation = when {
                isDropTargetHighlighted -> 8.dp
                isActive -> 6.dp
                else -> 1.5.dp
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(238.dp)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val rect = coords.boundsInRoot()
                    cardTopLeftInRoot = rect.topLeft
                    onBoundsChanged(rect)
                }
            }
            .onSizeChanged { size ->
                if (size.width > 0) {
                    cardWidthPx = size.width.toFloat()
                }
            }
            .graphicsLayer {
                translationX = offsetX.value
                val progress = (offsetX.value / cardWidthPx.coerceAtLeast(1f)).coerceIn(-1.2f, 1.2f)
                rotationZ = progress * 7f
                val baseAlpha = (1f - abs(progress) * 0.82f).coerceIn(0.12f, 1f)
                alpha = if (isBeingDragged) 0.38f else baseAlpha
                val s = if (isDropTargetHighlighted) 1.03f else 1f
                scaleX = s
                scaleY = s
            }
            .pointerInput(tab.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        onDragStart(cardTopLeftInRoot + localOffset)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragBy(dragAmount)
                    },
                    onDragEnd = {
                        onDragEnd()
                    },
                    onDragCancel = {
                        onDragCancel()
                    }
                )
            }
            .pointerInput("swipe_${tab.id}") {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dismissThreshold = cardWidthPx * 0.38f
                        if (abs(offsetX.value) >= dismissThreshold) {
                            val target = sign(offsetX.value) * cardWidthPx * 1.2f
                            scope.launch {
                                BansifyFeedback.click()
                                offsetX.animateTo(target, animationSpec = tween(durationMillis = 150))
                                onClose()
                            }
                        } else {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            offsetX.animateTo(0f, animationSpec = spring())
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            offsetX.snapTo(offsetX.value + dragAmount)
                        }
                    }
                )
            }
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
                Box(
                    modifier = Modifier
                        .clickable { onMoveOrGroupClick() }
                        .testTag("tab_card_group_btn_${tab.id}"),
                    contentAlignment = Alignment.Center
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
                                title = tab.title,
                                url = tab.url,
                                favicon = tab.favicon,
                                size = 24.dp
                            )
                        }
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

                if (tab.engineOverride == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFF8A65).copy(alpha = 0.22f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                            .testTag("tab_card_gecko_badge_${tab.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "GECKO",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFF7043)
                        )
                    }
                }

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
                            contentDescription = tab.title.ifBlank { defaultTabTitle },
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
