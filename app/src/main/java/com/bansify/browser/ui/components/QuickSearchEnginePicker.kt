package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

fun searchEnginePastel(engine: SearchEngine): BansifyPastelPair = when (engine) {
    SearchEngine.GOOGLE -> BansifyPastelPalette.Blue
    SearchEngine.DUCKDUCKGO -> BansifyPastelPalette.Peach
    SearchEngine.BING -> BansifyPastelPalette.Cyan
    SearchEngine.YAHOO -> BansifyPastelPalette.Purple
    SearchEngine.BRAVE -> BansifyPastelPalette.Rose
    SearchEngine.ECOSIA -> BansifyPastelPalette.Mint
    SearchEngine.CUSTOM -> BansifyPastelPalette.Purple
}

fun searchEngineShortBadge(engine: SearchEngine): String = when (engine) {
    SearchEngine.GOOGLE -> "G"
    SearchEngine.DUCKDUCKGO -> "D"
    SearchEngine.BING -> "b"
    SearchEngine.YAHOO -> "Y!"
    SearchEngine.BRAVE -> "B"
    SearchEngine.ECOSIA -> "E"
    SearchEngine.CUSTOM -> "★"
}

/**
 * Firefox-style side search engine selector badge for both the Home Screen SearchPill
 * and the Omnibox input bar. Tapping opens an instant popup menu to switch engines.
 */
@Composable
fun QuickSearchEngineBadgePicker(
    currentEngine: SearchEngine,
    onSelectEngine: (SearchEngine) -> Unit,
    modifier: Modifier = Modifier,
    isIncognito: Boolean = false,
    testTag: String = "quick_search_engine_picker"
) {
    var expanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkBrowserTheme.current
    val pastel = searchEnginePastel(currentEngine)

    val badgeBg = when {
        isIncognito -> Color(0xFF3A3846)
        isDark -> pastel.container.copy(alpha = 0.24f)
        else -> pastel.container
    }
    val badgeFg = when {
        isIncognito -> Color(0xFFE6E3EE)
        isDark -> pastel.container
        else -> pastel.onContainer
    }
    val borderColor = when {
        isIncognito -> Color.White.copy(alpha = 0.16f)
        isDark -> pastel.container.copy(alpha = 0.35f)
        else -> pastel.onContainer.copy(alpha = 0.18f)
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(badgeBg)
                .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                .clickable {
                    BansifyFeedback.click()
                    expanded = true
                }
                .padding(start = 10.dp, end = 4.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = searchEngineShortBadge(currentEngine),
                color = badgeFg,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select search engine (${currentEngine.displayName})",
                tint = badgeFg.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer
        ) {
            Text(
                text = "Search engine",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            SearchEngine.entries.forEach { engine ->
                val itemPastel = searchEnginePastel(engine)
                val isSelected = engine == currentEngine
                val itemBg = if (isDark) itemPastel.container.copy(alpha = 0.22f) else itemPastel.container
                val itemFg = if (isDark) itemPastel.container else itemPastel.onContainer

                DropdownMenuItem(
                    modifier = Modifier.testTag("quick_engine_option_${engine.name.lowercase()}"),
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(itemBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = searchEngineShortBadge(engine),
                                color = itemFg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    },
                    text = {
                        Column {
                            Text(
                                text = engine.displayName,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                            if (engine.domain.isNotBlank()) {
                                Text(
                                    text = engine.domain,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    trailingIcon = {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    onClick = {
                        BansifyFeedback.selection()
                        expanded = false
                        onSelectEngine(engine)
                    }
                )
            }
        }
    }
}
