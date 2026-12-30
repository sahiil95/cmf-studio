package com.sahiil95.cmfstudio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmfwatch.companion.domain.models.DashboardSummary
import com.cmfwatch.companion.domain.models.isConnecting
import com.cmfwatch.companion.domain.models.isReady
import tools.fmc.companion.AppModel
import tools.fmc.companion.Phase

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioHubSheet(
    mode: ConnectionMode,
    summary: DashboardSummary,
    savedMac: String?,
    fmcModel: AppModel,
    transferBusy: Boolean,
    onSelectMode: (ConnectionMode) -> Unit,
    onSyncWatch: () -> Unit,
    onFindWatch: () -> Unit,
    onScanQr: () -> Unit,
    onCheckFmc: () -> Unit,
    onOpenFmcApps: () -> Unit,
    onOpenFmcWatch: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioColors.Surface,
        contentColor = StudioColors.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(StudioColors.Orange)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "CMF STUDIO HUB",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = StudioColors.TextPrimary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    fontSize = 12.sp,
                    color = StudioColors.TextMuted,
                )
            }

            Text(
                "One app for Nothing X–style watch control and FMC tools (watch faces, custom apps, App Loader & RPC services).",
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = StudioColors.TextMuted,
            )

            // Connection Mode selector
            SectionHeader("CONNECTION MODE")
            ConnectionMode.entries.forEach { option ->
                val selected = option == mode
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) StudioColors.OrangeSoft else StudioColors.Card,
                    border = BorderStroke(
                        1.dp,
                        if (selected) StudioColors.Orange else StudioColors.Border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMode(option) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) StudioColors.Orange else StudioColors.TextMuted,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                option.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StudioColors.TextPrimary,
                            )
                            Text(
                                option.subtitle,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = StudioColors.TextMuted,
                            )
                        }
                    }
                }
            }

            // Live engine status
            SectionHeader("LIVE ENGINES")
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioColors.Card,
                border = BorderStroke(1.dp, StudioColors.Border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val watchReady = summary.connectionState.isReady()
                    val watchStatusText = when {
                        mode == ConnectionMode.SIDE_BY_SIDE -> "Paused (Nothing X active)"
                        watchReady -> "${summary.deviceName ?: "CMF Watch"} · ${summary.deviceBatteryLevel?.let { "$it%" } ?: "Battery —"}"
                        summary.connectionState.isConnecting() -> "Connecting…"
                        summary.isPairedWithWatch -> "Paired (${StudioConnectionHub.maskMacSuffix(savedMac) ?: "Saved"}) · Offline"
                        else -> "Not paired yet"
                    }
                    EngineRow(
                        icon = Icons.Outlined.Watch,
                        title = "Direct Watch BLE",
                        detail = watchStatusText,
                        dotColor = when {
                            mode == ConnectionMode.SIDE_BY_SIDE -> StudioColors.Amber
                            watchReady -> StudioColors.Green
                            summary.isPairedWithWatch -> StudioColors.Amber
                            else -> StudioColors.TextMuted
                        },
                    )
                    HorizontalDivider(color = StudioColors.Border)
                    val fmcDetail = when (val p = fmcModel.phase) {
                        is Phase.Idle -> "Ready · Tap Check in FMC Watch"
                        is Phase.Checked -> p.state?.let { "Stub v${it.stub.version} · ${it.apps.size}/${it.slots} apps" } ?: "Watch reachable (no loader)"
                        is Phase.Failed -> p.message
                        else -> "Checking K-channel…"
                    }
                    val fmcDot = when (fmcModel.phase) {
                        is Phase.Checked -> StudioColors.Green
                        is Phase.Failed -> StudioColors.Amber
                        else -> StudioColors.TextMuted
                    }
                    EngineRow(
                        icon = Icons.Outlined.Apps,
                        title = "FMC K-Channel & RPC",
                        detail = if (transferBusy) "Paused during watchface upload" else fmcDetail,
                        dotColor = if (transferBusy) StudioColors.Amber else fmcDot,
                    )
                }
            }

            // Quick Actions
            SectionHeader("QUICK ACTIONS")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (mode == ConnectionMode.DIRECT) {
                    Button(
                        onClick = { onSyncWatch(); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Orange),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Sync, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sync", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { onFindWatch(); onDismiss() },
                        border = BorderStroke(1.dp, StudioColors.Border),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Search, null, Modifier.size(16.dp), tint = StudioColors.TextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text("Find", fontSize = 13.sp, color = StudioColors.TextPrimary)
                    }
                    OutlinedButton(
                        onClick = { onScanQr(); onDismiss() },
                        border = BorderStroke(1.dp, StudioColors.Border),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, null, Modifier.size(16.dp), tint = StudioColors.TextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text("QR", fontSize = 13.sp, color = StudioColors.TextPrimary)
                    }
                } else {
                    Button(
                        onClick = { onCheckFmc(); onOpenFmcWatch(); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Orange),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check Watch", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { onOpenFmcApps(); onDismiss() },
                        border = BorderStroke(1.dp, StudioColors.Border),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Apps, null, Modifier.size(16.dp), tint = StudioColors.TextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text("FMC Apps", fontSize = 13.sp, color = StudioColors.TextPrimary)
                    }
                }
            }

            // Honest Watch 3 Pro notes
            SectionHeader("CMF WATCH 3 PRO NOTES")
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioColors.Card,
                border = BorderStroke(1.dp, StudioColors.Border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(16.dp), tint = StudioColors.Orange)
                        Spacer(Modifier.width(6.dp))
                        Text("Hardware & Protocol Reality Check", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    NoteBullet("Health sync, steps, HR, sleep, SpO₂, stress, alarms, weather, notifications, music & watch faces use the Direct BLE engine (shared Pro 2 / 3 Pro protocol).")
                    NoteBullet("Custom FMC watch apps & RPC services require compatible patched firmware + App Loader. Stock firmware supports watch faces only.")
                    NoteBullet("During watch-face or firmware uploads, close Nothing X first and wait — CMF Studio automatically pauses K-channel calls during uploads.")
                    NoteBullet("Nothing cloud AI/ChatGPT, news briefings & official OTA firmware updates stay exclusive to Nothing X.")
                }
            }

            // Attribution
            Text(
                "Built on MIT open-source modules: fmctools/companion (FMC Watch Faces, Apps & RPC) and ArunaK-netizen/cmf_watch_client (Direct BLE, Health & Settings). See NOTICE.md.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = StudioColors.TextMuted,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        color = StudioColors.TextMuted,
    )
}

@Composable
private fun EngineRow(icon: ImageVector, title: String, detail: String, dotColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, null, tint = StudioColors.TextPrimary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = StudioColors.TextPrimary)
            Text(detail, fontSize = 12.sp, color = StudioColors.TextMuted)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
    }
}

@Composable
private fun NoteBullet(text: String) {
    Text("• $text", fontSize = 12.sp, lineHeight = 17.sp, color = StudioColors.TextMuted)
}
