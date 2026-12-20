package com.bansify.browser.ui.screens.support

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.ReportNotificationHelper
import com.bansify.browser.data.CommunityReportApi
import com.bansify.browser.data.RemoteReportDetail
import com.bansify.browser.data.RemoteReportNotification
import com.bansify.browser.data.ReportTrackingStore
import com.bansify.browser.data.TrackedReportEntry
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.screens.ExpressiveSettingsSectionTitle
import kotlinx.coroutines.launch

@Composable
fun MyReportsScreen(
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tracked by remember { mutableStateOf(ReportTrackingStore.loadTrackedReports(context)) }
    var notifications by remember { mutableStateOf<List<RemoteReportNotification>>(emptyList()) }
    var unreadCount by remember { mutableStateOf(0) }
    var loadingNotifs by remember { mutableStateOf(false) }

    var selectedReportId by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<RemoteReportDetail?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf<String?>(null) }
    var replyText by remember { mutableStateOf("") }
    var sendingReply by remember { mutableStateOf(false) }

    fun refreshUpdates() {
        scope.launch {
            loadingNotifs = true
            tracked = ReportTrackingStore.loadTrackedReports(context)
            val tokens = ReportTrackingStore.getFollowTokens(context)
            CommunityReportApi.fetchNotifications(followTokens = tokens)
                .onSuccess { payload ->
                    notifications = payload.items
                    unreadCount = payload.unreadCount
                    ReportTrackingStore.recordPollTimestamp(context)
                    ReportNotificationHelper.notifyNewUpdates(context, payload.items)
                }
            loadingNotifs = false
        }
    }

    fun openReport(reportId: String) {
        selectedReportId = reportId
        detail = null
        detailError = null
        replyText = ""
        detailLoading = true
        scope.launch {
            val token = ReportTrackingStore.getFollowTokenFor(context, reportId)
            CommunityReportApi.fetchReportDetail(reportId, followToken = token)
                .onSuccess { detail = it }
                .onFailure { detailError = it.message ?: "Unable to load report." }
            detailLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshUpdates()
    }

    Surface(
        color = expressiveCanvasColor(),
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "my_reports_header") {
                ExpressivePastelHeroHeader(
                    title = "My reports & updates",
                    subtitle = "Follow status updates, Fixed in version notes, and Bansify Team replies.",
                    icon = Icons.Outlined.Notifications,
                    pastel = BansifyPastelPalette.Blue,
                    onBack = onBack,
                    inScrollableList = true
                )
            }

            item(key = "my_reports_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (unreadCount > 0) "$unreadCount unread update(s)" else "All caught up",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (unreadCount > 0) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        val tokens = ReportTrackingStore.getFollowTokens(context)
                                        if (CommunityReportApi.markAllNotificationsRead(tokens)) {
                                            notifications = notifications.map { it.copy(isRead = true) }
                                            unreadCount = 0
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("my_reports_mark_read")
                            ) {
                                Text("Mark read")
                            }
                        }
                        IconButton(
                            onClick = { refreshUpdates() },
                            modifier = Modifier.testTag("my_reports_refresh")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh updates")
                        }
                    }
                }
            }

            if (loadingNotifs && notifications.isEmpty()) {
                item(key = "notifs_loading") {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Checking for updates…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (notifications.isNotEmpty()) {
                item(key = "updates_title") {
                    ExpressiveSettingsSectionTitle("Recent updates")
                }
                itemsIndexed(notifications.take(15), key = { _, n -> n.id }) { idx, notif ->
                    ExpressiveGroupedCard(
                        index = idx,
                        totalCount = notifications.take(15).size,
                        pastel = if (notif.isRead) BansifyPastelPalette.Blue else BansifyPastelPalette.Mint
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openReport(notif.reportId) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("my_report_notif_${notif.id}")
                        ) {
                            Text(
                                text = notif.title,
                                fontWeight = if (notif.isRead) FontWeight.Medium else FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = notif.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item(key = "tracked_title") {
                Spacer(Modifier.height(6.dp))
                ExpressiveSettingsSectionTitle("Submitted from this device (${tracked.size})")
            }

            if (tracked.isEmpty()) {
                item(key = "tracked_empty") {
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "No tracked reports yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Reports you submit from Bug Report or Send Feedback are tracked anonymously here so you can read replies and see when fixes ship.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(tracked, key = { _, e -> e.id }) { idx, entry: TrackedReportEntry ->
                    ExpressiveGroupedCard(index = idx, totalCount = tracked.size) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openReport(entry.id) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("tracked_report_${entry.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title.ifBlank { entry.id },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.id,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (selectedReportId != null) {
        AlertDialog(
            onDismissRequest = { selectedReportId = null },
            title = {
                Text(
                    text = detail?.title ?: "Report thread",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        detailLoading -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        detailError != null -> Text(detailError!!, color = MaterialTheme.colorScheme.error)
                        detail != null -> {
                            val d = detail!!
                            val badgeText = buildString {
                                append("Status: ${d.status.replace('_', ' ').replaceFirstChar { it.uppercase() }}")
                                if (d.fixedInVersion.isNotBlank()) append(" • Fixed in v${d.fixedInVersion}")
                            }
                            Text(badgeText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (d.resolutionNote.isNotBlank()) {
                                Text(d.resolutionNote, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(4.dp))
                            if (d.comments.isEmpty()) {
                                Text("No replies yet.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                d.comments.takeLast(8).forEach { c ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (c.authorRole == "admin") {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = c.authorLabel,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = c.body,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                            if (d.canReply) {
                                OutlinedTextField(
                                    value = replyText,
                                    onValueChange = { replyText = it.take(1500) },
                                    label = { Text("Reply as Reporter") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("my_reports_reply_input")
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val activeDetail = detail
                if (activeDetail != null && activeDetail.canReply) {
                    Button(
                        enabled = !sendingReply && replyText.trim().length >= 2,
                        onClick = {
                            val id = selectedReportId ?: return@Button
                            sendingReply = true
                            scope.launch {
                                val token = ReportTrackingStore.getFollowTokenFor(context, id)
                                CommunityReportApi.postReporterReply(id, replyText, followToken = token)
                                    .onSuccess { comment ->
                                        detail = activeDetail.copy(comments = activeDetail.comments + comment)
                                        replyText = ""
                                        onShowSnackbar("Reply posted.")
                                    }
                                    .onFailure { err ->
                                        onShowSnackbar(err.message ?: "Could not post reply.")
                                    }
                                sendingReply = false
                            }
                        },
                        modifier = Modifier.testTag("my_reports_reply_send")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (sendingReply) "Sending…" else "Send")
                    }
                } else {
                    TextButton(onClick = { selectedReportId = null }) { Text("Close") }
                }
            },
            dismissButton = {
                if (detail?.canReply == true) {
                    TextButton(onClick = { selectedReportId = null }) { Text("Close") }
                }
            }
        )
    }
}
