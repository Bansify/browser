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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.outlined.Devices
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
import androidx.compose.material.icons.outlined.VolumeUp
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.buildOrganicFluidBlobPath
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.resolveDeviceFormFactor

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
    val pastel: BansifyPastelPair,
    val artSeed: Int,
    val rows: List<SettingsRow>
)

/**
 * Settings home, built to the Bansify design system: tonal charcoal/lavender canvas,
 * indigo-violet accents, pastel Bento badges, flower-shaped back/help buttons, enhanced
 * search bar, and unified multi-card spanning fluid & floral artwork across each section
 * in both light and dark themes.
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

    val context = LocalContext.current
    val config = LocalConfiguration.current
    val resolvedDevice = resolveDeviceFormFactor(settings.deviceFormFactor, context, config)
    val deviceSummary = buildString {
        if (settings.deviceFormFactor == DeviceFormFactor.AUTO) {
            append("Auto (${resolvedDevice.displayName})")
        } else {
            append(settings.deviceFormFactor.displayName)
        }
        append(" • ")
        if (settings.followDeviceDpi) {
            append("Device DPI (${config.densityDpi})")
        } else {
            val activeDpi = if (settings.customDpi in 160..640) settings.customDpi else config.densityDpi
            append("Custom $activeDpi DPI")
        }
    }

    val addressBarSub = if (settings.addressBarPosition == com.bansify.browser.data.AddressBarPosition.BOTTOM) "Bottom" else "Top"
    val soundVibrationSub = buildString {
        if (settings.soundEnabled) {
            append("Sounds ${(settings.soundVolume * 100).toInt()}%")
        } else {
            append("Sounds Off")
        }
        append(" • ")
        if (settings.hapticEnabled) {
            append("Vibration ${(settings.hapticIntensity * 100).toInt()}%")
        } else {
            append("Vibration Off")
        }
    }

    val sections = remember(settings, addressBarSub, appVersion, deviceSummary, soundVibrationSub) {
        listOf(
            SettingsSection(
                label = "Account",
                pastel = BansifyPastelPalette.Blue,
                artSeed = 0,
                rows = listOf(
                    SettingsRow("You and Bansify", "Sync bookmarks, tabs and passwords", SettingsSubScreen.BANSIFY_ACCOUNT, Icons.Outlined.Person, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_bansify_account"),
                    SettingsRow("Bansify services", "Mail, Drive, Store and more", SettingsSubScreen.BANSIFY_SERVICES, Icons.Outlined.Cloud, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_bansify_services")
                )
            ),
            SettingsSection(
                label = "Basics",
                pastel = BansifyPastelPalette.Purple,
                artSeed = 1,
                rows = listOf(
                    SettingsRow("Device & display", deviceSummary, SettingsSubScreen.DEVICE_DISPLAY, Icons.Outlined.Devices, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_device_display"),
                    SettingsRow("Search engine", settings.searchEngine.displayName, SettingsSubScreen.SEARCH_ENGINE, Icons.Outlined.Search, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_search_engine"),
                    SettingsRow("Address bar", addressBarSub, SettingsSubScreen.ADDRESS_BAR, Icons.Outlined.Link, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_address_bar"),
                    SettingsRow("Homepage", if (settings.homepageEnabled) "On" else "Off", SettingsSubScreen.HOMEPAGE, Icons.Outlined.Home, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_homepage"),
                    SettingsRow("Tabs and groups", "Inactive tabs and external links", SettingsSubScreen.TABS, Icons.Outlined.Tune, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_tabs"),
                    SettingsRow("Autofill and passwords", "Saved passwords, forms & addresses", SettingsSubScreen.AUTOFILL, Icons.Outlined.Shield, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_autofill"),
                    SettingsRow("Default browser", "Set Bansify as your default", SettingsSubScreen.DEFAULT_BROWSER, Icons.Outlined.CheckCircle, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_default_browser")
                )
            ),
            SettingsSection(
                label = "Privacy & security",
                pastel = BansifyPastelPalette.Mint,
                artSeed = 2,
                rows = listOf(
                    SettingsRow("Privacy and security", "Cookies, data and safe browsing", SettingsSubScreen.PRIVACY_SECURITY, Icons.Outlined.Shield, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_privacy"),
                    SettingsRow("Safety check", "Review what needs attention", SettingsSubScreen.SAFETY_CHECK, Icons.Outlined.CheckCircle, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_safety_check"),
                    SettingsRow("Blocking & permissions", "Ads, trackers and site access", SettingsSubScreen.BLOCKING_PERMISSIONS, Icons.Outlined.Block, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_blocking_permissions"),
                    SettingsRow("Site settings", "Content and per-site rules", SettingsSubScreen.SITE_SETTINGS, Icons.Outlined.Tune, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_site_settings")
                )
            ),
            SettingsSection(
                label = "Appearance & content",
                pastel = BansifyPastelPalette.Rose,
                artSeed = 3,
                rows = listOf(
                    SettingsRow("Appearance", "Theme, accent and layout", SettingsSubScreen.APPEARANCE, Icons.Outlined.Palette, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_appearance"),
                    SettingsRow("Sound & vibration", soundVibrationSub, SettingsSubScreen.SOUND_VIBRATION, Icons.Outlined.VolumeUp, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_sound_vibration"),
                    SettingsRow("Notifications", "Downloads and site alerts", SettingsSubScreen.NOTIFICATIONS, Icons.Outlined.Notifications, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_notifications"),
                    SettingsRow("Accessibility", "Text size and zoom", SettingsSubScreen.ACCESSIBILITY, Icons.Outlined.Accessibility, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_accessibility"),
                    SettingsRow("Languages", settings.preferredLanguage, SettingsSubScreen.LANGUAGES, Icons.Outlined.Language, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_languages"),
                    SettingsRow("Downloads", "Where files are saved", SettingsSubScreen.DOWNLOADS_SETTINGS, Icons.Outlined.Download, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_downloads")
                )
            ),
            SettingsSection(
                label = "Advanced",
                pastel = BansifyPastelPalette.Peach,
                artSeed = 4,
                rows = buildList {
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
            .drawBehind {
                drawAmbientSettingsCanvas(
                    isDark = isDark,
                    primaryPastel = BansifyPastelPalette.Purple,
                    includeTopGradientWash = true
                )
            }
            .stepScrollSound()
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
                        .clickable {
                            BansifyFeedback.click()
                            onBack()
                        }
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
                                BansifyTokens.CardPurple.copy(alpha = 0.14f)
                            } else {
                                BansifyTokens.CardPurple.copy(alpha = 0.72f)
                            }
                            val pillWaveColor = if (isDark) {
                                BansifyTokens.CardBlue.copy(alpha = 0.10f)
                            } else {
                                BansifyTokens.CardBlue.copy(alpha = 0.55f)
                            }
                            val pillOutlineColor = if (isDark) {
                                BansifyTokens.CardPurple.copy(alpha = 0.22f)
                            } else {
                                BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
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
                                cx = size.width - 23.dp.toPx(),
                                cy = size.height * 0.5f,
                                baseRadius = 14.5.dp.toPx(),
                                amplitude = 2.6.dp.toPx(),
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
                        .clickable {
                            BansifyFeedback.click()
                            onNavigate(SettingsSubScreen.ABOUT)
                        }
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
            itemsIndexed(section.rows, key = { _, item -> item.title }) { rowIndex, row ->
                SettingsRowCard(
                    row = row,
                    rowIndex = rowIndex,
                    totalRows = section.rows.size,
                    sectionPastel = section.pastel,
                    artSeed = section.artSeed,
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
    rowIndex: Int,
    totalRows: Int,
    sectionPastel: BansifyPastelPair,
    artSeed: Int,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(
        index = rowIndex,
        totalCount = totalRows,
        containerColor = container,
        pastel = sectionPastel,
        artSeed = artSeed,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.click()
                    onClick()
                }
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
}

/**
 * Draws fluid wave ribbons and a subtle floral bud inside the Search bar pill
 * for both Light and Dark themes.
 */
private fun DrawScope.drawSearchBarFluidArt(isDark: Boolean) {
    val w = size.width
    val h = size.height

    val waveTint = if (isDark) {
        BansifyTokens.CardCyan.copy(alpha = 0.08f)
    } else {
        BansifyTokens.CardCyan.copy(alpha = 0.56f)
    }
    val blossomTint = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.11f)
    } else {
        BansifyTokens.CardPurple.copy(alpha = 0.64f)
    }
    val blossomOutline = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.19f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }

    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                BansifyTokens.CardPurple.copy(alpha = if (isDark) 0.035f else 0.18f),
                BansifyTokens.CardCyan.copy(alpha = if (isDark) 0.07f else 0.36f)
            ),
            startX = w * 0.38f,
            endX = w
        )
    )

    drawPath(
        path = buildWaveRibbonPath(
            width = w,
            height = h,
            startXRatio = 0.48f,
            crestRatio = 0.34f
        ),
        color = waveTint
    )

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
