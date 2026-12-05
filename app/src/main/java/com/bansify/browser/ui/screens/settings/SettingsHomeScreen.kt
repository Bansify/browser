package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

private data class SettingsRow(
    val title: String,
    val subtitle: String,
    val target: SettingsSubScreen,
    val icon: ImageVector,
    val badge: Color,
    val onBadge: Color,
    val testTag: String = ""
)

private data class SettingsSection(
    val label: String,
    val rows: List<SettingsRow>
)

/**
 * Settings home, rebuilt to the Bansify design system: tonal charcoal canvas, indigo-violet
 * accents, pastel Bento badges and pill-shaped grouped rows.
 */
@Composable
fun BansifySettingsHome(
    settings: BrowserSettings,
    appVersion: String,
    preferenceCount: Int,
    onBack: () -> Unit,
    onNavigate: (SettingsSubScreen) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val canvas = if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary

    var query by remember { mutableStateOf("") }

    val addressBarSub = if (settings.addressBarPosition == com.bansify.browser.data.AddressBarPosition.BOTTOM) "Bottom" else "Top"

    val sections = remember(settings, addressBarSub, appVersion) {
        listOf(
            SettingsSection(
                "Account",
                listOf(
                    SettingsRow("You and Bansify", "Sync bookmarks, tabs and passwords", SettingsSubScreen.BANSIFY_ACCOUNT, Icons.Outlined.Person, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_bansify_account"),
                    SettingsRow("Bansify services", "Mail, Drive, Store and more", SettingsSubScreen.BANSIFY_SERVICES, Icons.Outlined.Cloud, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_bansify_services")
                )
            ),
            SettingsSection(
                "Basics",
                listOf(
                    SettingsRow("Search engine", settings.searchEngine.displayName, SettingsSubScreen.SEARCH_ENGINE, Icons.Outlined.Search, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_search_engine"),
                    SettingsRow("Address bar", addressBarSub, SettingsSubScreen.ADDRESS_BAR, Icons.Outlined.Link, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_address_bar"),
                    SettingsRow("Homepage", if (settings.homepageEnabled) "On" else "Off", SettingsSubScreen.HOMEPAGE, Icons.Outlined.Home, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_homepage"),
                    SettingsRow("Tabs and groups", "Inactive tabs and external links", SettingsSubScreen.TABS, Icons.Outlined.Tune, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_tabs"),
                    SettingsRow("Autofill and passwords", "Saved passwords, forms & addresses", SettingsSubScreen.AUTOFILL, Icons.Outlined.Shield, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_autofill"),
                    SettingsRow("Default browser", "Set Bansify as your default", SettingsSubScreen.DEFAULT_BROWSER, Icons.Outlined.CheckCircle, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_default_browser")
                )
            ),
            SettingsSection(
                "Privacy & security",
                listOf(
                    SettingsRow("Privacy and security", "Cookies, data and safe browsing", SettingsSubScreen.PRIVACY_SECURITY, Icons.Outlined.Shield, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_privacy"),
                    SettingsRow("Safety check", "Review what needs attention", SettingsSubScreen.SAFETY_CHECK, Icons.Outlined.CheckCircle, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_safety_check"),
                    SettingsRow("Blocking & permissions", "Ads, trackers and site access", SettingsSubScreen.BLOCKING_PERMISSIONS, Icons.Outlined.Block, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_blocking_permissions"),
                    SettingsRow("Site settings", "Content and per-site rules", SettingsSubScreen.SITE_SETTINGS, Icons.Outlined.Tune, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_site_settings")
                )
            ),
            SettingsSection(
                "Appearance & content",
                listOf(
                    SettingsRow("Appearance", "Theme, accent and layout", SettingsSubScreen.APPEARANCE, Icons.Outlined.Palette, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_appearance"),
                    SettingsRow("Notifications", "Downloads and site alerts", SettingsSubScreen.NOTIFICATIONS, Icons.Outlined.Notifications, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_notifications"),
                    SettingsRow("Accessibility", "Text size and zoom", SettingsSubScreen.ACCESSIBILITY, Icons.Outlined.Accessibility, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_accessibility"),
                    SettingsRow("Languages", settings.preferredLanguage, SettingsSubScreen.LANGUAGES, Icons.Outlined.Language, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_languages"),
                    SettingsRow("Downloads", "Where files are saved", SettingsSubScreen.DOWNLOADS_SETTINGS, Icons.Outlined.Download, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_downloads")
                )
            ),
            SettingsSection(
                "Advanced",
                buildList {
                    if (settings.developerModeUnlocked && settings.developerOptionsEnabled) {
                        add(
                            SettingsRow("Developer options", "Console, remote debugging, tools", SettingsSubScreen.DEVELOPER_OPTIONS, Icons.Outlined.Code, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_developer_options")
                        )
                    }
                    add(
                        SettingsRow("About Bansify", "Bansify Browser $appVersion", SettingsSubScreen.ABOUT, Icons.Outlined.Info, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_about")
                    )
                }
            )
        )
    }

    val visibleSections = remember(query, sections) {
        if (query.isBlank()) {
            sections
        } else {
            sections.mapNotNull { section ->
                val hits = section.rows.filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.subtitle.contains(query, ignoreCase = true)
                }
                if (hits.isEmpty()) null else section.copy(rows = hits)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = BansifyTokens.PageMargin,
            end = BansifyTokens.PageMargin,
            top = 8.dp,
            bottom = 32.dp
        )
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(container, androidx.compose.foundation.shape.CircleShape)
                        .clickable(onClick = onBack)
                        .testTag("settings_back"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .background(container, BansifyTokens.FullShape)
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row {
                        Text(
                            text = "Settings",
                            color = onSurface,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-0.3).sp,
                            modifier = Modifier.alignByBaseline()
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "v$appVersion",
                            color = onVariant,
                            fontSize = 12.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(container, androidx.compose.foundation.shape.CircleShape)
                        .clickable { onNavigate(SettingsSubScreen.ABOUT) }
                        .testTag("settings_help_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Outlined.HelpOutline,
                        contentDescription = "Help and feedback",
                        tint = onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        item(key = "search") {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Search settings", color = onVariant, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = onVariant) },
                shape = BansifyTokens.FullShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = container,
                    unfocusedContainerColor = container,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = onSurface,
                    unfocusedTextColor = onSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_input")
            )
        }

        if (visibleSections.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "No matching settings",
                    color = onVariant,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }

        visibleSections.forEach { section ->
            item(key = "label-${section.label}") {
                Spacer(modifier = Modifier.height(BansifyTokens.SectionGap))
                Text(
                    text = section.label.uppercase(),
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            items(section.rows, key = { it.title }) { row ->
                SettingsRowCard(
                    row = row,
                    container = container,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    onClick = { onNavigate(row.target) }
                )
                Spacer(modifier = Modifier.height(BansifyTokens.RowGap))
            }
        }

        item(key = "footer") {
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Made in India \u2764\uFE0F Made for India",
                color = onVariant,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun SettingsRowCard(
    row: SettingsRow,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, BansifyTokens.CardShape)
            .clickable(onClick = onClick)
            .then(
                if (row.testTag.isNotEmpty()) {
                    Modifier.testTag(row.testTag)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(row.badge, BansifyTokens.BadgeShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(row.icon, contentDescription = null, tint = row.onBadge, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                color = onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            if (row.subtitle.isNotBlank()) {
                Text(text = row.subtitle, color = onVariant, fontSize = 13.sp)
            }
        }
        Icon(
            Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = onVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
