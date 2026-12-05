package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Home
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class SettingsRow(
    val title: String,
    val subtitle: String,
    val target: SettingsSubScreen,
    val icon: ImageVector,
    val badge: Color,
    val onBadge: Color,
    val testTag: String = "",
    val designStyle: Int = 0
)

private data class SettingsSection(
    val label: String,
    val rows: List<SettingsRow>
)

/**
 * Settings home, built to the Bansify design system: tonal charcoal/lavender canvas,
 * indigo-violet accents, pastel Bento badges, pill-shaped grouped rows, flower-shaped
 * back/help buttons, enhanced fluid-art search bar, and distinct fluid & flower
 * background motifs across every list item in both light and dark themes.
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

    val flowerBackFill = if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.CardPurple.copy(alpha = 0.72f)
    val flowerBackStroke = if (isDark) BansifyTokens.CardPurple.copy(alpha = 0.28f) else BansifyTokens.OnCardPurple.copy(alpha = 0.14f)
    val flowerBackIconTint = if (isDark) BansifyTokens.CardPurple else BansifyTokens.OnCardPurple

    val flowerHelpFill = if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.CardBlue.copy(alpha = 0.78f)
    val flowerHelpStroke = if (isDark) BansifyTokens.CardBlue.copy(alpha = 0.28f) else BansifyTokens.OnCardBlue.copy(alpha = 0.14f)
    val flowerHelpIconTint = if (isDark) BansifyTokens.CardBlue else BansifyTokens.OnCardBlue

    val searchBorderColor = if (isDark) BansifyTokens.CardPurple.copy(alpha = 0.22f) else BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    val headerPillBorder = if (isDark) BansifyTokens.CardPurple.copy(alpha = 0.18f) else BansifyTokens.OnCardPurple.copy(alpha = 0.10f)

    var query by remember { mutableStateOf("") }

    val addressBarSub = if (settings.addressBarPosition == com.bansify.browser.data.AddressBarPosition.BOTTOM) "Bottom" else "Top"

    val sections = remember(settings, addressBarSub, appVersion) {
        listOf(
            SettingsSection(
                "Account",
                listOf(
                    SettingsRow("You and Bansify", "Sync bookmarks, tabs and passwords", SettingsSubScreen.BANSIFY_ACCOUNT, Icons.Outlined.Person, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_bansify_account", designStyle = 0),
                    SettingsRow("Bansify services", "Mail, Drive, Store and more", SettingsSubScreen.BANSIFY_SERVICES, Icons.Outlined.Cloud, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_bansify_services", designStyle = 1)
                )
            ),
            SettingsSection(
                "Basics",
                listOf(
                    SettingsRow("Search engine", settings.searchEngine.displayName, SettingsSubScreen.SEARCH_ENGINE, Icons.Outlined.Search, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_search_engine", designStyle = 2),
                    SettingsRow("Address bar", addressBarSub, SettingsSubScreen.ADDRESS_BAR, Icons.Outlined.Link, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_address_bar", designStyle = 3),
                    SettingsRow("Homepage", if (settings.homepageEnabled) "On" else "Off", SettingsSubScreen.HOMEPAGE, Icons.Outlined.Home, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_homepage", designStyle = 4),
                    SettingsRow("Tabs and groups", "Inactive tabs and external links", SettingsSubScreen.TABS, Icons.Outlined.Tune, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_tabs", designStyle = 5),
                    SettingsRow("Autofill and passwords", "Saved passwords, forms & addresses", SettingsSubScreen.AUTOFILL, Icons.Outlined.Shield, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_autofill", designStyle = 0),
                    SettingsRow("Default browser", "Set Bansify as your default", SettingsSubScreen.DEFAULT_BROWSER, Icons.Outlined.CheckCircle, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_default_browser", designStyle = 1)
                )
            ),
            SettingsSection(
                "Privacy & security",
                listOf(
                    SettingsRow("Privacy and security", "Cookies, data and safe browsing", SettingsSubScreen.PRIVACY_SECURITY, Icons.Outlined.Shield, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_privacy", designStyle = 2),
                    SettingsRow("Safety check", "Review what needs attention", SettingsSubScreen.SAFETY_CHECK, Icons.Outlined.CheckCircle, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_safety_check", designStyle = 3),
                    SettingsRow("Blocking & permissions", "Ads, trackers and site access", SettingsSubScreen.BLOCKING_PERMISSIONS, Icons.Outlined.Block, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_blocking_permissions", designStyle = 4),
                    SettingsRow("Site settings", "Content and per-site rules", SettingsSubScreen.SITE_SETTINGS, Icons.Outlined.Tune, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_site_settings", designStyle = 5)
                )
            ),
            SettingsSection(
                "Appearance & content",
                listOf(
                    SettingsRow("Appearance", "Theme, accent and layout", SettingsSubScreen.APPEARANCE, Icons.Outlined.Palette, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_appearance", designStyle = 0),
                    SettingsRow("Notifications", "Downloads and site alerts", SettingsSubScreen.NOTIFICATIONS, Icons.Outlined.Notifications, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_notifications", designStyle = 1),
                    SettingsRow("Accessibility", "Text size and zoom", SettingsSubScreen.ACCESSIBILITY, Icons.Outlined.Accessibility, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_accessibility", designStyle = 2),
                    SettingsRow("Languages", settings.preferredLanguage, SettingsSubScreen.LANGUAGES, Icons.Outlined.Language, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_languages", designStyle = 3),
                    SettingsRow("Downloads", "Where files are saved", SettingsSubScreen.DOWNLOADS_SETTINGS, Icons.Outlined.Download, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_downloads", designStyle = 4)
                )
            ),
            SettingsSection(
                "Advanced",
                buildList {
                    if (settings.developerModeUnlocked && settings.developerOptionsEnabled) {
                        add(
                            SettingsRow("Developer options", "Console, remote debugging, tools", SettingsSubScreen.DEVELOPER_OPTIONS, Icons.Outlined.Code, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_developer_options", designStyle = 5)
                        )
                    }
                    add(
                        SettingsRow("About Bansify", "Bansify Browser $appVersion", SettingsSubScreen.ABOUT, Icons.Outlined.Info, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_about", designStyle = 0)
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
            .drawBehind {
                drawAmbientCanvasBlossoms(isDark = isDark)
            }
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
                // Back button in the same 12-lobe scallop flower shape & style as sub-screens
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clickable(onClick = onBack)
                        .testTag("settings_back"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val flowerPath = buildScallop12Path(size)
                        drawPath(path = flowerPath, color = flowerBackFill)
                        drawPath(
                            path = flowerPath,
                            color = flowerBackStroke,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = flowerBackIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(BansifyTokens.FullShape)
                        .background(container, BansifyTokens.FullShape)
                        .border(1.dp, headerPillBorder, BansifyTokens.FullShape)
                        .drawBehind {
                            val pillFlowerColor = if (isDark) {
                                BansifyTokens.CardPurple.copy(alpha = 0.16f)
                            } else {
                                BansifyTokens.CardPurple.copy(alpha = 0.78f)
                            }
                            val pillWaveColor = if (isDark) {
                                BansifyTokens.CardBlue.copy(alpha = 0.12f)
                            } else {
                                BansifyTokens.CardBlue.copy(alpha = 0.60f)
                            }
                            val pillOutlineColor = if (isDark) {
                                BansifyTokens.CardPurple.copy(alpha = 0.25f)
                            } else {
                                BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
                            }
                            drawPath(
                                path = buildWaveRibbonPath(
                                    width = size.width,
                                    height = size.height,
                                    startXRatio = 0.42f,
                                    crestRatio = 0.30f
                                ),
                                color = pillWaveColor
                            )
                            val headerFlower = buildPolarFlowerPath(
                                cx = size.width - 28.dp.toPx(),
                                cy = size.height * 0.5f,
                                baseRadius = 22.dp.toPx(),
                                amplitude = 4.dp.toPx(),
                                petals = 12,
                                phaseRad = 0.2f
                            )
                            drawPath(path = headerFlower, color = pillFlowerColor)
                            drawPath(
                                path = headerFlower,
                                color = pillOutlineColor,
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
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

                // Right-side Help button in the same 12-lobe scallop flower shape & style as sub-screens
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clickable { onNavigate(SettingsSubScreen.ABOUT) }
                        .testTag("settings_help_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val flowerPath = buildScallop12Path(size)
                        drawPath(path = flowerPath, color = flowerHelpFill)
                        drawPath(
                            path = flowerPath,
                            color = flowerHelpStroke,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.HelpOutline,
                        contentDescription = "Help and feedback",
                        tint = flowerHelpIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        item(key = "search") {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BansifyTokens.FullShape)
                    .background(container, BansifyTokens.FullShape)
                    .border(1.dp, searchBorderColor, BansifyTokens.FullShape)
                    .drawBehind {
                        drawSearchBarFluidArt(isDark = isDark)
                    }
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search settings", color = onVariant, fontSize = 14.sp) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .size(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawPath(
                                    path = buildScallop12Path(size),
                                    color = if (isDark) {
                                        BansifyTokens.CardPurple.copy(alpha = 0.18f)
                                    } else {
                                        BansifyTokens.CardPurple.copy(alpha = 0.85f)
                                    }
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = if (isDark) BansifyTokens.CardPurple else BansifyTokens.OnCardPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = onVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    shape = BansifyTokens.FullShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = accent.copy(alpha = 0.45f),
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = onSurface,
                        unfocusedTextColor = onSurface,
                        cursorColor = accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )
            }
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
                    isDark = isDark,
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
    isDark: Boolean,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BansifyTokens.CardShape)
            .background(container, BansifyTokens.CardShape)
            .drawBehind {
                drawRowFluidAndFlowerBackdrop(
                    designStyle = row.designStyle,
                    badgeColor = row.badge,
                    onBadgeColor = row.onBadge,
                    isDark = isDark
                )
            }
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

/**
 * Draws fluid wave ribbons and a subtle floral bud inside the Search bar pill
 * for both Light and Dark themes.
 */
private fun DrawScope.drawSearchBarFluidArt(isDark: Boolean) {
    val w = size.width
    val h = size.height

    val waveTint = if (isDark) {
        BansifyTokens.CardCyan.copy(alpha = 0.09f)
    } else {
        BansifyTokens.CardCyan.copy(alpha = 0.62f)
    }
    val blossomTint = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.13f)
    } else {
        BansifyTokens.CardPurple.copy(alpha = 0.72f)
    }
    val blossomOutline = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.22f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }

    // Soft pastel glow fading into the right side of the search pill
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                BansifyTokens.CardPurple.copy(alpha = if (isDark) 0.04f else 0.22f),
                BansifyTokens.CardCyan.copy(alpha = if (isDark) 0.08f else 0.42f)
            ),
            startX = w * 0.35f,
            endX = w
        )
    )

    // Sweeping organic fluid wave ribbon along the bottom-right
    drawPath(
        path = buildWaveRibbonPath(
            width = w,
            height = h,
            startXRatio = 0.46f,
            crestRatio = 0.36f
        ),
        color = waveTint
    )

    // Soft 8-petal flower bloom tucked near the trailing edge
    val flowerCx = w - 26.dp.toPx()
    val flowerCy = h * 0.50f
    val flowerPath = buildPolarFlowerPath(
        cx = flowerCx,
        cy = flowerCy,
        baseRadius = 18.dp.toPx(),
        amplitude = 4.2.dp.toPx(),
        petals = 8,
        phaseRad = 0.25f
    )
    drawPath(path = flowerPath, color = blossomTint)
    drawPath(path = flowerPath, color = blossomOutline, style = Stroke(width = 1.dp.toPx()))

    // Small companion fluid droplet
    val droplet = buildOrganicFluidBlobPath(
        cx = w - 70.dp.toPx(),
        cy = h * 0.30f,
        baseRadius = 8.dp.toPx(),
        wobble1 = 2.dp.toPx(),
        wobble2 = 1.2.dp.toPx(),
        phaseRad = 0.7f
    )
    drawPath(path = droplet, color = waveTint)
}

/**
 * Draws an expressive pastel top-wash gradient and ambient floral + fluid watermarks
 * across the main Settings screen canvas in both Light and Dark themes so the background
 * matches the cohesive expressive style of the sub-screens and list cards.
 */
private fun DrawScope.drawAmbientCanvasBlossoms(isDark: Boolean) {
    // Top expressive header-to-canvas gradient wash (mirrors sub-screen hero headers)
    drawRect(
        brush = Brush.verticalGradient(
            colors = if (isDark) {
                listOf(
                    BansifyTokens.DarkContainerHigh.copy(alpha = 0.92f),
                    BansifyTokens.DarkSurfaceContainerLow.copy(alpha = 0.55f),
                    Color.Transparent
                )
            } else {
                listOf(
                    BansifyTokens.CardPurple.copy(alpha = 0.52f),
                    BansifyTokens.CardBlue.copy(alpha = 0.18f),
                    Color.Transparent
                )
            },
            startY = 0f,
            endY = 230.dp.toPx()
        )
    )

    val topBlossomColor = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.085f)
    } else {
        BansifyTokens.CardPurple.copy(alpha = 0.58f)
    }
    val topBlossomStroke = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.14f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.08f)
    }
    val midFluidColor = if (isDark) {
        BansifyTokens.CardBlue.copy(alpha = 0.065f)
    } else {
        BansifyTokens.CardBlue.copy(alpha = 0.48f)
    }
    val midRightPetalColor = if (isDark) {
        BansifyTokens.CardMint.copy(alpha = 0.055f)
    } else {
        BansifyTokens.CardMint.copy(alpha = 0.44f)
    }
    val bottomBlossomColor = if (isDark) {
        BansifyTokens.CardRose.copy(alpha = 0.065f)
    } else {
        BansifyTokens.CardRose.copy(alpha = 0.46f)
    }

    // Top-right 12-petal bloom echoing the sub-screen hero watermark
    val topFlower = buildPolarFlowerPath(
        cx = size.width * 0.92f,
        cy = 72.dp.toPx(),
        baseRadius = 92.dp.toPx(),
        amplitude = 14.dp.toPx(),
        petals = 12,
        phaseRad = 0.15f
    )
    drawPath(path = topFlower, color = topBlossomColor)
    drawPath(path = topFlower, color = topBlossomStroke, style = Stroke(width = 1.2.dp.toPx()))

    // Top-left gentle fluid curve accent
    drawPath(
        path = buildOrganicFluidBlobPath(
            cx = size.width * 0.04f,
            cy = 155.dp.toPx(),
            baseRadius = 64.dp.toPx(),
            wobble1 = 12.dp.toPx(),
            wobble2 = 7.dp.toPx(),
            phaseRad = 0.35f
        ),
        color = midFluidColor
    )

    // Mid-left organic fluid blob
    drawPath(
        path = buildOrganicFluidBlobPath(
            cx = size.width * 0.06f,
            cy = size.height * 0.48f,
            baseRadius = 112.dp.toPx(),
            wobble1 = 18.dp.toPx(),
            wobble2 = 11.dp.toPx(),
            phaseRad = 0.6f
        ),
        color = midFluidColor
    )

    // Mid-right quatrefoil clover bloom
    drawPath(
        path = buildPolarFlowerPath(
            cx = size.width * 0.95f,
            cy = size.height * 0.56f,
            baseRadius = 74.dp.toPx(),
            amplitude = 20.dp.toPx(),
            petals = 4,
            phaseRad = (PI / 4.0).toFloat()
        ),
        color = midRightPetalColor
    )

    // Lower-right 8-petal lotus bloom
    drawPath(
        path = buildPolarFlowerPath(
            cx = size.width * 0.88f,
            cy = size.height * 0.84f,
            baseRadius = 90.dp.toPx(),
            amplitude = 18.dp.toPx(),
            petals = 8,
            phaseRad = 0.4f
        ),
        color = bottomBlossomColor
    )
}

/**
 * Draws one of 6 distinct fluid + flower decorative vector compositions inside each
 * [SettingsRowCard]. Tuned specifically for both dark (`#201E28`) and light (`#ECEAF3`)
 * card containers so every list item has rich, varied pastel floral & fluid art.
 */
private fun DrawScope.drawRowFluidAndFlowerBackdrop(
    designStyle: Int,
    badgeColor: Color,
    onBadgeColor: Color,
    isDark: Boolean
) {
    val w = size.width
    val h = size.height

    val softGlowAlpha = if (isDark) 0.10f else 0.58f
    val primaryFillColor = if (isDark) badgeColor.copy(alpha = 0.15f) else badgeColor.copy(alpha = 0.88f)
    val secondaryFluidColor = if (isDark) badgeColor.copy(alpha = 0.09f) else onBadgeColor.copy(alpha = 0.075f)
    val accentOutlineColor = if (isDark) badgeColor.copy(alpha = 0.24f) else onBadgeColor.copy(alpha = 0.14f)
    val pistilColor = if (isDark) badgeColor.copy(alpha = 0.20f) else onBadgeColor.copy(alpha = 0.11f)

    // Soft tonal gradient wash on the right side of the row card
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                badgeColor.copy(alpha = softGlowAlpha * 0.35f),
                badgeColor.copy(alpha = softGlowAlpha)
            ),
            startX = w * 0.35f,
            endX = w
        )
    )

    when (designStyle % 6) {
        0 -> {
            // Design 0: 12-Lobe Scallop Flower on top-right + sweeping fluid bottom wave + mini blossom bud
            val wavePath = buildWaveRibbonPath(
                width = w,
                height = h,
                startXRatio = 0.42f,
                crestRatio = 0.38f
            )
            drawPath(path = wavePath, color = secondaryFluidColor)

            val flowerCx = w - 34.dp.toPx()
            val flowerCy = h * 0.48f
            val mainFlower = buildPolarFlowerPath(
                cx = flowerCx,
                cy = flowerCy,
                baseRadius = 30.dp.toPx(),
                amplitude = 4.8.dp.toPx(),
                petals = 12,
                phaseRad = 0f
            )
            drawPath(path = mainFlower, color = primaryFillColor)
            drawPath(path = mainFlower, color = accentOutlineColor, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilColor, radius = 7.dp.toPx(), center = Offset(flowerCx, flowerCy))

            val miniBud = buildPolarFlowerPath(
                cx = w - 86.dp.toPx(),
                cy = h * 0.24f,
                baseRadius = 11.dp.toPx(),
                amplitude = 2.2.dp.toPx(),
                petals = 8,
                phaseRad = 0.3f
            )
            drawPath(path = miniBud, color = secondaryFluidColor)
        }

        1 -> {
            // Design 1: 8-Petal Lotus Bloom + dual organic fluid S-curve waves
            val fluidCurve = buildDualFluidCurvePath(width = w, height = h)
            drawPath(path = fluidCurve, color = secondaryFluidColor)

            val lotusCx = w - 42.dp.toPx()
            val lotusCy = h * 0.54f
            val lotusPath = buildPolarFlowerPath(
                cx = lotusCx,
                cy = lotusCy,
                baseRadius = 28.dp.toPx(),
                amplitude = 7.5.dp.toPx(),
                petals = 8,
                phaseRad = (PI / 8.0).toFloat()
            )
            drawPath(path = lotusPath, color = primaryFillColor)
            drawPath(path = lotusPath, color = accentOutlineColor, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(
                color = pistilColor,
                radius = 9.dp.toPx(),
                center = Offset(lotusCx, lotusCy),
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(color = pistilColor, radius = 3.5.dp.toPx(), center = Offset(lotusCx, lotusCy))
        }

        2 -> {
            // Design 2: Organic Fluid Amoeba Wave Blob + 6-Petal Hibiscus Blossom
            val blobPath = buildOrganicFluidBlobPath(
                cx = w - 30.dp.toPx(),
                cy = h * 0.55f,
                baseRadius = 36.dp.toPx(),
                wobble1 = 8.dp.toPx(),
                wobble2 = 5.dp.toPx(),
                phaseRad = 0.5f
            )
            drawPath(path = blobPath, color = primaryFillColor)
            drawPath(path = blobPath, color = accentOutlineColor, style = Stroke(width = 1.dp.toPx()))

            val blossomCx = w - 76.dp.toPx()
            val blossomCy = h * 0.42f
            val blossomPath = buildPolarFlowerPath(
                cx = blossomCx,
                cy = blossomCy,
                baseRadius = 17.dp.toPx(),
                amplitude = 4.5.dp.toPx(),
                petals = 6,
                phaseRad = 0.2f
            )
            drawPath(path = blossomPath, color = secondaryFluidColor)
            drawPath(path = blossomPath, color = accentOutlineColor, style = Stroke(width = 1.dp.toPx()))
            drawCircle(color = pistilColor, radius = 4.dp.toPx(), center = Offset(blossomCx, blossomCy))
        }

        3 -> {
            // Design 3: 4-Leaf Quatrefoil Clover Bloom + concentric fluid ripple arcs
            val cloverCx = w - 38.dp.toPx()
            val cloverCy = h * 0.50f
            val cloverPath = buildPolarFlowerPath(
                cx = cloverCx,
                cy = cloverCy,
                baseRadius = 27.dp.toPx(),
                amplitude = 8.5.dp.toPx(),
                petals = 4,
                phaseRad = (PI / 4.0).toFloat()
            )
            drawPath(path = cloverPath, color = primaryFillColor)
            drawPath(path = cloverPath, color = accentOutlineColor, style = Stroke(width = 1.1.dp.toPx()))

            val innerClover = buildPolarFlowerPath(
                cx = cloverCx,
                cy = cloverCy,
                baseRadius = 12.dp.toPx(),
                amplitude = 3.5.dp.toPx(),
                petals = 4,
                phaseRad = 0f
            )
            drawPath(path = innerClover, color = pistilColor)

            // Fluid ripple wave at bottom-right
            val ripplePath = buildWaveRibbonPath(
                width = w,
                height = h,
                startXRatio = 0.36f,
                crestRatio = 0.52f
            )
            drawPath(path = ripplePath, color = secondaryFluidColor)
        }

        4 -> {
            // Design 4: 16-Point Sunburst Daisy Flower + flowing top-to-bottom fluid stream
            val streamPath = buildTopFluidStreamPath(width = w, height = h)
            drawPath(path = streamPath, color = secondaryFluidColor)

            val daisyCx = w - 32.dp.toPx()
            val daisyCy = h * 0.52f
            val daisyPath = buildPolarFlowerPath(
                cx = daisyCx,
                cy = daisyCy,
                baseRadius = 31.dp.toPx(),
                amplitude = 3.8.dp.toPx(),
                petals = 16,
                phaseRad = 0.1f
            )
            drawPath(path = daisyPath, color = primaryFillColor)
            drawPath(path = daisyPath, color = accentOutlineColor, style = Stroke(width = 1.dp.toPx()))
            drawCircle(color = pistilColor, radius = 8.5.dp.toPx(), center = Offset(daisyCx, daisyCy))

            // Companion fluid droplet
            val dropletPath = buildOrganicFluidBlobPath(
                cx = w - 84.dp.toPx(),
                cy = h * 0.68f,
                baseRadius = 11.dp.toPx(),
                wobble1 = 3.dp.toPx(),
                wobble2 = 2.dp.toPx(),
                phaseRad = 1.1f
            )
            drawPath(path = dropletPath, color = primaryFillColor)
        }

        else -> {
            // Design 5: Twin Overlapping Fluid Waves + 10-Petal Rosette Bloom
            val wave1 = buildWaveRibbonPath(
                width = w,
                height = h,
                startXRatio = 0.34f,
                crestRatio = 0.30f
            )
            val wave2 = buildWaveRibbonPath(
                width = w,
                height = h,
                startXRatio = 0.50f,
                crestRatio = 0.60f
            )
            drawPath(path = wave1, color = secondaryFluidColor)
            drawPath(path = wave2, color = primaryFillColor)

            val rosetteCx = w - 46.dp.toPx()
            val rosetteCy = h * 0.38f
            val rosettePath = buildPolarFlowerPath(
                cx = rosetteCx,
                cy = rosetteCy,
                baseRadius = 24.dp.toPx(),
                amplitude = 5.2.dp.toPx(),
                petals = 10,
                phaseRad = 0.25f
            )
            drawPath(path = rosettePath, color = primaryFillColor)
            drawPath(path = rosettePath, color = accentOutlineColor, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilColor, radius = 6.dp.toPx(), center = Offset(rosetteCx, rosetteCy))
        }
    }
}

private fun buildPolarFlowerPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    amplitude: Float,
    petals: Int,
    phaseRad: Float
): Path {
    val path = Path()
    val steps = 144
    for (i in 0 until steps) {
        val theta = (i.toDouble() / steps) * 2.0 * PI
        val r = baseRadius + amplitude * cos(petals * theta + phaseRad).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    return path
}

private fun buildOrganicFluidBlobPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    wobble1: Float,
    wobble2: Float,
    phaseRad: Float
): Path {
    val path = Path()
    val steps = 120
    for (i in 0 until steps) {
        val theta = (i.toDouble() / steps) * 2.0 * PI
        val r = baseRadius +
            wobble1 * sin(3.0 * theta + phaseRad).toFloat() +
            wobble2 * cos(5.0 * theta - phaseRad).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    return path
}

private fun buildWaveRibbonPath(
    width: Float,
    height: Float,
    startXRatio: Float,
    crestRatio: Float
): Path {
    val startX = width * startXRatio
    return Path().apply {
        moveTo(startX, height)
        cubicTo(
            startX + (width - startX) * 0.28f,
            height * (1f - crestRatio),
            startX + (width - startX) * 0.65f,
            height * (1f - crestRatio * 0.25f),
            width,
            height * (0.18f)
        )
        lineTo(width, height)
        close()
    }
}

private fun buildDualFluidCurvePath(
    width: Float,
    height: Float
): Path {
    val startX = width * 0.44f
    return Path().apply {
        moveTo(startX, 0f)
        cubicTo(
            width * 0.60f,
            height * 0.72f,
            width * 0.78f,
            height * 0.08f,
            width,
            height * 0.62f
        )
        lineTo(width, 0f)
        close()
    }
}

private fun buildTopFluidStreamPath(
    width: Float,
    height: Float
): Path {
    val startX = width * 0.48f
    return Path().apply {
        moveTo(startX, 0f)
        cubicTo(
            width * 0.64f,
            height * 0.15f,
            width * 0.68f,
            height * 0.88f,
            width * 0.86f,
            height
        )
        lineTo(width, height)
        lineTo(width, 0f)
        close()
    }
}
