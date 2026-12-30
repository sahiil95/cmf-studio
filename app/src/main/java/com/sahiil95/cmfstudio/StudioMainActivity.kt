package com.sahiil95.cmfstudio

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.cmfwatch.companion.ble.CmfBleManager
import com.cmfwatch.companion.ble.CmfBleService
import com.cmfwatch.companion.domain.models.CmfSport
import com.cmfwatch.companion.domain.models.isReady
import com.cmfwatch.companion.storage.AppLocaleManager
import com.cmfwatch.companion.storage.AppThemeManager
import com.cmfwatch.companion.ui.home.HomeViewModel
import com.cmfwatch.companion.ui.navigation.AppActions
import com.cmfwatch.companion.ui.navigation.AppNavigationShell
import com.cmfwatch.companion.ui.theme.CmfBackground
import com.cmfwatch.companion.ui.theme.CmfWatchTheme
import com.cmfwatch.companion.ui.theme.isCmfDarkTheme
import com.cmfwatch.companion.widgets.EXTRA_WIDGET_TARGET
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import tools.fmc.companion.App
import tools.fmc.companion.AppModel
import tools.fmc.companion.FaceLink
import tools.fmc.companion.FmcTheme
import tools.fmc.companion.Logins
import tools.fmc.companion.Nav
import tools.fmc.companion.RpcService

class StudioMainActivity : ComponentActivity() {

    private val watchViewModel: HomeViewModel by viewModels()
    private val fmcNav = Nav()
    private var fmcModelInstance: AppModel? = null

    /** Lazy init avoids Keystore load & FMC network checks until the user opens FMC or Studio Hub. */
    private fun ensureFmcModel(): AppModel =
        fmcModelInstance ?: ViewModelProvider(this)[AppModel::class.java].also { fmcModelInstance = it }

    private val hasPermissions = mutableStateOf(false)
    private val widgetLaunchTarget = mutableStateOf<String?>(null)
    private val activeRealm = mutableStateOf(StudioRealm.WATCH)
    private val fmcVisited = mutableStateOf(false)
    private var pendingWorkoutStart: Pair<CmfSport, (Boolean) -> Unit>? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissionState()
        if (hasPermissions.value && StudioConnectionHub.mode.value == ConnectionMode.DIRECT) {
            watchViewModel.refreshBluetoothState()
            watchViewModel.onBluetoothReady()
        } else if (requiredPermissions().any { !shouldShowRequestPermissionRationale(it) && !isGranted(it) }) {
            Toast.makeText(this, "Allow Nearby devices in Settings › Apps.", Toast.LENGTH_LONG).show()
            openAppSettings()
        }
        pendingWorkoutStart?.let { (sport, callback) ->
            pendingWorkoutStart = null
            if (hasPermissions.value) {
                watchViewModel.startWatchWorkout(sport, callback)
            } else {
                callback(false)
            }
        }
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (StudioConnectionHub.mode.value == ConnectionMode.DIRECT) {
            watchViewModel.refreshBluetoothState()
            watchViewModel.onBluetoothReady()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        refreshPermissionState()
        if (savedInstanceState == null) handleIncomingIntent(intent)
        // Check SharedPreferences directly instead of eagerly spinning up AppModel / AndroidKeyStore.
        if (getSharedPreferences("app", MODE_PRIVATE).getBoolean("services", false)) {
            RpcService.start(this)
        }

        val actions = AppActions(
            onGrantPermissions = ::requestPermissions,
            onEnableBluetooth = ::requestEnableBluetooth,
            onScanQr = ::scanPairingQr,
            onStartScan = {
                if (hasPermissions.value) watchViewModel.startScan() else requestPermissions()
            },
            onStopScan = watchViewModel::stopScan,
            onConnectDevice = watchViewModel::connectToWatch,
            onCancelConnection = watchViewModel::disconnect,
            onReconnect = {
                if (StudioConnectionHub.mode.value == ConnectionMode.DIRECT) {
                    watchViewModel.retryConnection()
                }
            },
            onDisconnect = watchViewModel::disconnect,
            onUnpair = watchViewModel::unpairWatch,
            onSyncNow = watchViewModel::triggerSync,
            onFindWatch = watchViewModel::findMyWatch,
            onSetStandHours = watchViewModel::setStandHours,
            onFlashWatchface = watchViewModel::flashWatchface,
            onStartWorkout = { sport, cb ->
                if (sport.isGpsEnabled && !hasLocationPermission()) {
                    pendingWorkoutStart = sport to cb
                    requestPermissions()
                } else {
                    watchViewModel.startWatchWorkout(sport, cb)
                }
            },
            onPauseWorkout = { watchViewModel.pauseWatchWorkout() },
            onResumeWorkout = { watchViewModel.resumeWatchWorkout() },
            onStopWorkout = { watchViewModel.stopWatchWorkout() },
            onRefreshAfterRestore = watchViewModel::refreshAfterRestore,
        )

        AppThemeManager.currentMode(this)
        setContent {
            val bleManager = remember(this) { CmfBleManager.getInstance(this) }
            val mode by StudioConnectionHub.mode.collectAsState()
            val transferBusy by bleManager.faceTransferBusy.collectAsState()
            val summary by watchViewModel.uiState.collectAsState()
            val permissionsGranted by hasPermissions
            val widgetTarget by widgetLaunchTarget
            val realm by activeRealm
            val isFmcMounted by fmcVisited
            var showHubSheet by rememberSaveable { mutableStateOf(false) }

            val savedMac = remember(showHubSheet, summary.isPairedWithWatch) {
                runCatching { bleManager.getSavedDeviceMac() }.getOrNull()
            }

            val themeMode by AppThemeManager.mode.collectAsState()
            val darkTheme = isCmfDarkTheme(themeMode)
            DisposableEffect(darkTheme, realm) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (darkTheme || realm == StudioRealm.FMC) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioColors.Background)
            ) {
                StudioTopBar(
                    realm = realm,
                    mode = mode,
                    isWatchReady = summary.connectionState.isReady(),
                    batteryPercent = summary.deviceBatteryLevel,
                    onSelectRealm = { next ->
                        if (next == StudioRealm.FMC) fmcVisited.value = true
                        activeRealm.value = next
                    },
                    onOpenHub = {
                        fmcVisited.value = true
                        showHubSheet = true
                    },
                )

                if (mode == ConnectionMode.SIDE_BY_SIDE && realm == StudioRealm.WATCH) {
                    Surface(
                        color = StudioColors.Card,
                        border = BorderStroke(1.dp, StudioColors.Border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    fmcVisited.value = true
                                    showHubSheet = true
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(StudioColors.Amber)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Side-by-Side mode: Nothing X holds the watch link. Tap to switch to Direct mode or open FMC.",
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = StudioColors.TextMuted,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Keep both realms mounted once visited so Watch <-> FMC switching is instant with zero reload.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .consumeWindowInsets(WindowInsets.statusBars)
                ) {
                    val watchActive = realm == StudioRealm.WATCH
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (watchActive) 1f else 0f)
                            .graphicsLayer { alpha = if (watchActive) 1f else 0f }
                    ) {
                        CmfWatchTheme(themeMode = themeMode) {
                            Surface(modifier = Modifier.fillMaxSize(), color = CmfBackground) {
                                AppNavigationShell(
                                    summary = summary,
                                    hasPermissions = permissionsGranted,
                                    actions = actions,
                                    widgetLaunchTarget = widgetTarget,
                                    onConsumeWidgetLaunchTarget = { widgetLaunchTarget.value = null },
                                    suppressPairingOverlay = mode == ConnectionMode.SIDE_BY_SIDE,
                                )
                            }
                        }
                    }

                    if (isFmcMounted) {
                        val fmcActive = realm == StudioRealm.FMC
                        val model = remember { ensureFmcModel() }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (fmcActive) 1f else 0f)
                                .graphicsLayer { alpha = if (fmcActive) 1f else 0f }
                        ) {
                            FmcTheme {
                                App(model, fmcNav)
                            }
                        }
                    }
                }
            }

            if (showHubSheet) {
                val model = remember { ensureFmcModel() }
                StudioHubSheet(
                    mode = mode,
                    summary = summary,
                    savedMac = savedMac,
                    fmcModel = model,
                    transferBusy = transferBusy,
                    onSelectMode = { applyConnectionMode(it) },
                    onSyncWatch = { watchViewModel.triggerSync() },
                    onFindWatch = {
                        watchViewModel.findMyWatch { ok ->
                            Toast.makeText(
                                this,
                                if (ok) "Ringing your watch…" else "Watch not connected.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onScanQr = ::scanPairingQr,
                    onCheckFmc = { model.check() },
                    onOpenFmcApps = {
                        fmcVisited.value = true
                        activeRealm.value = StudioRealm.FMC
                        fmcNav.root()
                        fmcNav.tab = 2
                    },
                    onOpenFmcWatch = {
                        fmcVisited.value = true
                        activeRealm.value = StudioRealm.FMC
                        fmcNav.root()
                        fmcNav.tab = 1
                    },
                    onDismiss = { showHubSheet = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        if (StudioConnectionHub.mode.value == ConnectionMode.DIRECT) {
            watchViewModel.setAppInForeground(true)
        }
    }

    override fun onResume() {
        super.onResume()
        Logins.back(null)
        refreshPermissionState()
        if (StudioConnectionHub.mode.value == ConnectionMode.DIRECT) {
            watchViewModel.refreshBluetoothState()
            if (hasPermissions.value) watchViewModel.onBluetoothReady()
        }
    }

    override fun onStop() {
        watchViewModel.setAppInForeground(false)
        super.onStop()
    }

    private fun applyConnectionMode(newMode: ConnectionMode) {
        if (newMode == StudioConnectionHub.mode.value) return
        StudioConnectionHub.setMode(this, newMode)
        if (newMode == ConnectionMode.SIDE_BY_SIDE) {
            watchViewModel.setAppInForeground(false)
            watchViewModel.disconnect()
            runCatching { CmfBleService.stop(this) }
            fmcVisited.value = true
            activeRealm.value = StudioRealm.FMC
            Toast.makeText(this, "Side-by-Side active — Direct BLE paused for Nothing X.", Toast.LENGTH_SHORT).show()
        } else {
            watchViewModel.setAppInForeground(true)
            watchViewModel.refreshBluetoothState()
            if (hasPermissions.value) watchViewModel.onBluetoothReady()
            activeRealm.value = StudioRealm.WATCH
            Toast.makeText(this, "Direct Mode active — close Nothing X for best link stability.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleIncomingIntent(intent: Intent) {
        intent.getStringExtra(EXTRA_WIDGET_TARGET)?.let {
            widgetLaunchTarget.value = it
            activeRealm.value = StudioRealm.WATCH
        }
        intent.dataString?.let(FaceLink::watchface)?.let { faceId ->
            fmcVisited.value = true
            activeRealm.value = StudioRealm.FMC
            fmcNav.tab = 0
            fmcNav.signingIn = false
            fmcNav.face = faceId
        }
        if (intent.getBooleanExtra("apps", false)) {
            fmcVisited.value = true
            activeRealm.value = StudioRealm.FMC
            fmcNav.root()
            fmcNav.tab = 2
            fmcNav.app = intent.getStringExtra("app")
        }
    }

    private fun requiredPermissions(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission() =
        isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun refreshPermissionState() {
        hasPermissions.value = requiredPermissions().all(::isGranted)
    }

    private fun requestPermissions() {
        val toRequest = requiredPermissions().toMutableList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isGranted(Manifest.permission.POST_NOTIFICATIONS)) {
            toRequest += Manifest.permission.POST_NOTIFICATIONS
        }
        if (!isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            toRequest += Manifest.permission.ACCESS_FINE_LOCATION
            toRequest += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        permissionLauncher.launch(toRequest.toTypedArray())
    }

    private fun requestEnableBluetooth() {
        if (!hasPermissions.value) {
            requestPermissions()
            return
        }
        try {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } catch (_: SecurityException) {
            requestPermissions()
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(android.net.Uri.fromParts("package", packageName, null))
        )
    }

    private fun scanPairingQr() {
        if (!hasPermissions.value) {
            requestPermissions()
            return
        }
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(this, options)
            .startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue.orEmpty()
                if (!watchViewModel.onPairingQrScanned(raw)) {
                    Toast.makeText(
                        this,
                        "That QR code doesn't contain a watch address. Use \"Find nearby watches\".",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "QR scanner unavailable: ${e.message}")
                Toast.makeText(
                    this,
                    "QR scanner unavailable on this phone. Use \"Find nearby watches\".",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private companion object {
        const val TAG = "StudioMainActivity"
    }
}

@Composable
private fun StudioTopBar(
    realm: StudioRealm,
    mode: ConnectionMode,
    isWatchReady: Boolean,
    batteryPercent: Int?,
    onSelectRealm: (StudioRealm) -> Unit,
    onOpenHub: () -> Unit,
) {
    Surface(
        color = StudioColors.Surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenHub)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                mode == ConnectionMode.SIDE_BY_SIDE -> StudioColors.Amber
                                isWatchReady -> StudioColors.Green
                                else -> StudioColors.Orange
                            }
                        )
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isWatchReady && batteryPercent != null) "CMF · $batteryPercent%" else "CMF",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = StudioColors.TextPrimary,
                )
            }

            Spacer(Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = StudioColors.Card,
                border = BorderStroke(1.dp, StudioColors.Border),
            ) {
                Row(modifier = Modifier.padding(2.dp)) {
                    StudioRealm.entries.forEach { option ->
                        val selected = realm == option
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) StudioColors.Orange else Color.Transparent)
                                .clickable { onSelectRealm(option) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else StudioColors.TextMuted,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = StudioColors.Card,
                border = BorderStroke(1.dp, StudioColors.Border),
                modifier = Modifier.clickable(onClick = onOpenHub),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = mode.shortLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = StudioColors.TextPrimary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Open Studio Hub",
                        tint = StudioColors.TextMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}
