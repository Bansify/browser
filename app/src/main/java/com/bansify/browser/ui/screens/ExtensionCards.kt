package com.bansify.browser.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.components.bansifyPastelPair
import org.mozilla.geckoview.WebExtension

@Composable
internal fun DefaultExtensionPendingCard(
    spec: ExtensionManager.DefaultExtensionSpec,
    status: ExtensionManager.DefaultExtensionStatus?,
    index: Int,
    totalCount: Int,
    onInstall: () -> Unit,
    onOpenAmoPage: () -> Unit
) {
    val phase = status?.phase ?: ExtensionManager.DefaultExtensionPhase.PENDING
    val isInstalling = phase == ExtensionManager.DefaultExtensionPhase.INSTALLING

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("default_extension_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.Shield,
                    pastel = bansifyPastelPair(index)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = spec.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Default",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when (phase) {
                            ExtensionManager.DefaultExtensionPhase.INSTALLING ->
                                "Downloading & installing automatically from Mozilla Add-ons…"
                            ExtensionManager.DefaultExtensionPhase.WAITING_FOR_NETWORK ->
                                "Waiting for internet connection to install & activate automatically"
                            ExtensionManager.DefaultExtensionPhase.FAILED ->
                                status?.errorMessage ?: "Automatic download failed — tap Retry Install"
                            ExtensionManager.DefaultExtensionPhase.REMOVED_BY_USER ->
                                "Removed by you • Tap Install to restore default protection"
                            ExtensionManager.DefaultExtensionPhase.PENDING ->
                                spec.summary
                            ExtensionManager.DefaultExtensionPhase.INSTALLED ->
                                spec.summary
                        },
                        fontSize = 13.sp,
                        color = if (phase == ExtensionManager.DefaultExtensionPhase.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            if (isInstalling) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Activating automatically once download completes…",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onInstall,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("default_ext_install_btn_${spec.id}"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (phase == ExtensionManager.DefaultExtensionPhase.FAILED) {
                                "Retry Install"
                            } else {
                                "Install & Enable"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onOpenAmoPage,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("default_ext_amo_btn_${spec.id}")
                    ) {
                        Text("Mozilla Add-ons")
                    }
                }
            }
        }
    }
}

@Composable
internal fun InstalledExtensionCard(
    extension: WebExtension,
    isDefaultExtension: Boolean,
    iconBitmap: Bitmap?,
    hasInteractiveAction: Boolean,
    index: Int,
    totalCount: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenDashboard: (url: String, title: String) -> Unit,
    onOpenPanel: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePrivateBrowsing: (Boolean) -> Unit,
    onRequestRemove: () -> Unit
) {
    val meta = extension.metaData
    val name = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
    val version = meta?.version.orEmpty()
    val description = meta?.description?.takeIf { it.isNotBlank() } ?: "Firefox WebExtension (${extension.id})"
    val isEnabled = meta?.enabled ?: true
    val isAllowedInPrivate = meta?.allowedInPrivateBrowsing ?: false
    val optionsUrl = meta?.optionsPageUrl?.takeIf { it.isNotBlank() }
    val imageBitmap = remember(iconBitmap) { iconBitmap?.asImageBitmap() }
    val rawPermissions = remember(extension.id, meta) {
        val perms = meta?.requiredPermissions?.toList().orEmpty()
        val origins = meta?.requiredOrigins?.toList().orEmpty()
        val dataPerms = meta?.requiredDataCollectionPermissions?.toList().orEmpty()
        (perms + origins + dataPerms).map { ExtensionManager.formatPermissionLabel(it) }.distinct()
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extension_item_${extension.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (imageBitmap != null) {
                    val pastel = bansifyPastelPair(index)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(pastel.container),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = name,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                } else {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.Extension,
                        pastel = bansifyPastelPair(index)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isDefaultExtension) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Default",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (version.isNotBlank()) {
                            Text(
                                text = "v$version",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = description,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) 4 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                BansifyPillSwitch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse details" else "Expand details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isEnabled && (optionsUrl != null || hasInteractiveAction)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (optionsUrl != null) {
                                FilledTonalButton(
                                    onClick = { onOpenDashboard(optionsUrl, name) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("extension_open_dashboard_btn_${extension.id}"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Dashboard / Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (hasInteractiveAction) {
                                FilledTonalButton(
                                    onClick = onOpenPanel,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("extension_open_panel_btn_${extension.id}"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Extension,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Panel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    Text(
                        text = "ID: ${extension.id}",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Allow in Private Browsing (Incognito) toggle — secure default OFF
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .clickable { onTogglePrivateBrowsing(!isAllowedInPrivate) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Run in Incognito (Private tabs)",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Allow this extension to access pages in private GeckoView tabs",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BansifyPillSwitch(
                            checked = isAllowedInPrivate,
                            onCheckedChange = onTogglePrivateBrowsing
                        )
                    }

                    if (rawPermissions.isNotEmpty()) {
                        Text(
                            text = "Permissions (${rawPermissions.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            rawPermissions.forEach { perm ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = perm,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onRequestRemove,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("extension_remove_btn_${extension.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove Extension")
                        }
                    }
                }
            }
        }
    }
}
