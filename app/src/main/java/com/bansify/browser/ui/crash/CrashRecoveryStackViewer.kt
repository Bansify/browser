package com.bansify.browser.ui.crash

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.BansifyCrashGuardian

@Composable
internal fun CrashRecoveryStackViewer(
    report: BansifyCrashGuardian.CrashReportEntry,
    showOnlyAppFrames: Boolean,
    onToggleAppFrames: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF14121C),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF2B2738), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = null,
                        tint = Color(0xFF8CD3FF),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "STACK TRACE (${report.appVersion})",
                        color = Color(0xFFD6CEE2),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (showOnlyAppFrames) Color(0xFF26465B) else Color(0xFF232030),
                    modifier = Modifier.clickable(onClick = onToggleAppFrames)
                ) {
                    Text(
                        text = if (showOnlyAppFrames) "App Frames Only" else "All Frames",
                        color = if (showOnlyAppFrames) Color(0xFF8CD3FF) else Color(0xFFB7B0C2),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val stackLines = remember(report.stackTrace, showOnlyAppFrames) {
                val lines = report.stackTrace.lines()
                if (!showOnlyAppFrames) {
                    lines
                } else {
                    lines.filterIndexed { idx, line ->
                        idx == 0 ||
                            line.contains("com.bansify.browser") ||
                            line.trimStart().startsWith("Caused by:")
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                stackLines.forEach { line ->
                    val isBansifyFrame = line.contains("com.bansify.browser")
                    val isCausedBy = line.trimStart().startsWith("Caused by:")
                    Text(
                        text = line,
                        color = when {
                            isCausedBy -> Color(0xFFFFB4AB)
                            isBansifyFrame -> Color(0xFF8CD3FF)
                            else -> Color(0xFF9E97AA)
                        },
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isBansifyFrame || isCausedBy) FontWeight.Bold else FontWeight.Normal,
                        modifier = if (isBansifyFrame) {
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF1A2938))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        } else {
                            Modifier.padding(horizontal = 2.dp)
                        }
                    )
                }
            }
        }
    }
}
