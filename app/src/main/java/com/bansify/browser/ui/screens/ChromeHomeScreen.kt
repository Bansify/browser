package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

/**
 * Bansify Home / New Tab Page — Viewport-Balanced One-Handed Architecture:
 * - Top: Clean `topHeaderBar` (account, profile, tabs, menu)
 * - Upper Canvas: Editorial `"Bansify."` Hero + Live Shield & Private capsules over a subtle
 *   theme-reactive ambient aura (pure crisp monochrome canvas in Bansify Simple).
 * - Lower Thumb Zone: Frameless 4-column Squircle Shortcuts Grid + Horizontal Bansify Apps Strip
 *   positioned naturally above the bottom search bar so everything is effortless to reach.
 * - Bottom Dock: Unified 56.dp Floating Search Dock with embedded engine picker, QR scanner & Voice.
 */
@Composable
fun ChromeHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    adBlockedCount: Long = 0L,
    adBlockedBytesSaved: Long = 0L,
    topHeaderBar: (@Composable () -> Unit)? = null,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScannerClick: () -> Unit = {},
    onOpenUrl: (String) -> Unit,
    onAddShortcut: (title: String, url: String) -> Unit,
    onUpdateShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onToggleIncognitoBlockThirdParty: (Boolean) -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenService: (ServiceId) -> Unit = {},
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onCustomizeHomeClick: () -> Unit = {},
    onShieldClick: () -> Unit = {},
    onNewIncognitoTabClick: () -> Unit = {}
) {
    val dark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val primaryGlow = MaterialTheme.colorScheme.primary
    val tertiaryGlow = MaterialTheme.colorScheme.tertiary
    val background = if (isIncognito) {
        IncognitoBackground
    } else {
        com.bansify.browser.ui.components.expressiveCanvasColor()
    }

    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    val scrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .drawBehind {
                if (!isIncognito && !isSimple) {
                    // Whisper-soft theme-adaptive atmospheric aura centered behind the Brand Hero
                    val primaryRadius = size.width * 0.72f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = if (dark) 0.16f else 0.12f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.50f, size.height * 0.24f),
                            radius = primaryRadius
                        ),
                        radius = primaryRadius,
                        center = Offset(size.width * 0.50f, size.height * 0.24f)
                    )
                    val secondaryRadius = size.width * 0.56f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tertiaryGlow.copy(alpha = if (dark) 0.10f else 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.82f, size.height * 0.16f),
                            radius = secondaryRadius
                        ),
                        radius = secondaryRadius,
                        center = Offset(size.width * 0.82f, size.height * 0.16f)
                    )
                }
            }
    ) {
        val viewportHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .testTag("ntp_feed_lazy_column")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = viewportHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Top Header Bar (stays flush at top)
                if (topHeaderBar != null) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        topHeaderBar()
                    }
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // 2. Editorial Brand Hero + Live Shield / Private Status Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Wordmark(
                        isIncognito = isIncognito,
                        currentSearchEngine = settings.searchEngine,
                        onSelectSearchEngine = onSelectSearchEngine,
                        onVoiceSearchClick = onVoiceSearchClick
                    )

                    if (!isIncognito) {
                        Spacer(modifier = Modifier.height(16.dp))
                        HomeStatusPillsRow(
                            adBlockEnabled = settings.adBlockEnabled,
                            adBlockedCount = adBlockedCount,
                            adBlockedBytesSaved = adBlockedBytesSaved,
                            onShieldClick = onShieldClick,
                            onNewIncognitoTabClick = onNewIncognitoTabClick
                        )
                    }
                }

                // 3. Lower Thumb-Zone Content (Shortcuts + Bansify Apps or Incognito Card)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isIncognito) {
                        IncognitoCard(
                            blockThirdParty = settings.thirdPartyCookiePolicy != ThirdPartyCookiePolicy.ALLOW,
                            onToggle = onToggleIncognitoBlockThirdParty
                        )
                    } else {
                        val hasShortcuts = settings.showNtpShortcuts
                        val hasServices = settings.showNtpBansifyServices

                        if (hasShortcuts) {
                            MostVisitedSingleRow(
                                shortcuts = shortcuts,
                                onOpenUrl = onOpenUrl,
                                onOpenService = onOpenService,
                                onAddClick = { showAddShortcutDialog = true },
                                onEditShortcut = { editingShortcut = it },
                                showCustomizeAction = true,
                                onCustomizeHomeClick = onCustomizeHomeClick
                            )
                        }

                        if (hasShortcuts && hasServices) {
                            Spacer(modifier = Modifier.height(22.dp))
                        }

                        if (hasServices) {
                            BansifyWorkspaceSuiteSection(
                                onOpenService = onOpenService,
                                onOpenFiles = onOpenDownloads,
                                showCustomizeAction = !hasShortcuts,
                                onCustomizeHomeClick = onCustomizeHomeClick
                            )
                        }

                        if (!hasShortcuts && !hasServices) {
                            // Minimal Customize button when user chose an ultra-clean empty home
                            val pillBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(0.8.dp, pillBorder, CircleShape)
                                    .clickable {
                                        BansifyFeedback.click()
                                        onCustomizeHomeClick()
                                    }
                                    .testTag("ntp_customize_home_button")
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Customize home page",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Bottom-Docked Floating Search Command Bar with soft dissolve scrim
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            background.copy(alpha = 0.88f),
                            background
                        )
                    )
                )
                .padding(top = 18.dp, bottom = 14.dp)
                .testTag("ntp_bottom_search_bar_container")
        ) {
            SearchPill(
                isIncognito = isIncognito,
                currentSearchEngine = settings.searchEngine,
                onSelectSearchEngine = onSelectSearchEngine,
                onSearchClick = onSearchClick,
                onVoiceSearchClick = onVoiceSearchClick,
                onQrScannerClick = onQrScannerClick
            )
        }
    }

    if (showAddShortcutDialog) {
        AddOrEditShortcutDialog(
            initialTitle = "",
            initialUrl = "",
            isEditing = false,
            onDismiss = { showAddShortcutDialog = false },
            onSave = { title, url ->
                onAddShortcut(title, url)
                showAddShortcutDialog = false
            },
            onDelete = null
        )
    }

    editingShortcut?.let { target ->
        AddOrEditShortcutDialog(
            initialTitle = target.title,
            initialUrl = target.url,
            isEditing = true,
            onDismiss = { editingShortcut = null },
            onSave = { title, url ->
                onUpdateShortcut(target.copy(title = title, url = url))
                editingShortcut = null
            },
            onDelete = {
                onDeleteShortcut(target.id)
                editingShortcut = null
            }
        )
    }
}

@Composable
internal fun IncognitoCard(
    blockThirdParty: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 20.dp)
            .clip(cardShape)
            .background(Color(0xFF23222C))
            .border(0.8.dp, Color(0xFFC2C0FF).copy(alpha = 0.16f), cardShape)
            .padding(18.dp),
    ) {
        Text(
            text = stringResource(R.string.home_incognito_card_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.home_incognito_card_body),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.68f),
        )
        Spacer(Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFC2C0FF).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cookie,
                    contentDescription = null,
                    tint = Color(0xFFD6D4FF),
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.incognito_block_third_party_cookies_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.home_incognito_block_cookies_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f),
                )
            }
            Switch(checked = blockThirdParty, onCheckedChange = onToggle)
        }
    }
}

@Composable
internal fun AddOrEditShortcutDialog(
    initialTitle: String,
    initialUrl: String,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) stringResource(R.string.edit) else "Add shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.homepage_url_label)) },
                    placeholder = { Text(stringResource(R.string.placeholder_example_https_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isEditing && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(text = stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUrl = url.trim().let {
                        if (it.isNotEmpty() && !it.startsWith("http://") && !it.startsWith("https://")) "https://$it" else it
                    }
                    val cleanTitle = title.trim().ifBlank { cleanUrl.hostLabel() }
                    if (cleanUrl.isNotBlank()) onSave(cleanTitle, cleanUrl)
                },
                enabled = url.isNotBlank()
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
