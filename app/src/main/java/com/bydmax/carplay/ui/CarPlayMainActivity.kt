package com.bydmax.carplay.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.HealthWarning
import com.bydmax.carplay.session.PairedDevice
import com.bydmax.carplay.session.PairedDeviceReader
import com.bydmax.carplay.session.SessionSnapshot
import com.bydmax.carplay.session.SessionState
import com.shilapi.xcertplay.media.CarPlayTouchMapper

private enum class AppScreen { ONBOARDING, HOME, SETTINGS, GUIDE }

/**
 * Fullscreen automotive launcher activity for CarPlay4BydMax.
 * Written from scratch in Kotlin + Jetpack Compose (GPL-3.0).
 *
 * - First open (`initialSetupCompleted == false`): opens the 3-step [CarPlayOnboardingScreen].
 * - Subsequent opens: opens [DisconnectedHomeScreen] (or fullscreen CarPlay video when connected).
 * - If `autoConnectOnOpen == true`:
 *   - when `askWhichDevice == true`: opens the paired-device picker on launch and connects immediately after pick;
 *   - otherwise: starts `sessionManager.connect()` immediately.
 */
class CarPlayMainActivity : ComponentActivity() {
    private lateinit var sessionManager: CarPlaySessionManager
    private var currentScreen by mutableStateOf(AppScreen.HOME)
    private var showCarPlayVideo by mutableStateOf(true)
    private var autoPromptDevicePicker by mutableStateOf(false)
    private var lastHandledHostUiRequest = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = CarPlaySessionManager.getInstance(this)
        lastHandledHostUiRequest = sessionManager.hostUiRequestCount.value
        val openSettings = intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true
        val initialSettings = sessionManager.settings.value
        currentScreen = when {
            !initialSettings.initialSetupCompleted -> AppScreen.ONBOARDING
            openSettings -> AppScreen.SETTINGS
            else -> AppScreen.HOME
        }
        applyFullscreen(initialSettings.hideSystemBars)

        if (initialSettings.autoConnectOnOpen &&
            initialSettings.initialSetupCompleted &&
            !openSettings &&
            sessionManager.session.value.state == SessionState.IDLE
        ) {
            if (initialSettings.askWhichDevice) {
                autoPromptDevicePicker = true
            } else {
                sessionManager.connect()
            }
        }

        setContent {
            val settings by sessionManager.settings.collectAsState()
            val session by sessionManager.session.collectAsState()
            val warnings by sessionManager.warnings.collectAsState()
            val hostUiRequestCount by sessionManager.hostUiRequestCount.collectAsState()

            LaunchedEffect(session.state) {
                if (session.state == SessionState.CONNECTED) {
                    showCarPlayVideo = true
                }
            }
            LaunchedEffect(hostUiRequestCount) {
                if (hostUiRequestCount > lastHandledHostUiRequest) {
                    lastHandledHostUiRequest = hostUiRequestCount
                    showCarPlayVideo = false
                    currentScreen = AppScreen.HOME
                }
            }

            CarPlayTheme(themeMode = settings.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CarPlayColors.Background,
                ) {
                    when (currentScreen) {
                        AppScreen.ONBOARDING -> CarPlayOnboardingScreen(
                            sessionManager = sessionManager,
                            onCompleted = { currentScreen = AppScreen.HOME },
                        )

                        AppScreen.SETTINGS -> CarPlaySettingsScreen(
                            sessionManager = sessionManager,
                            onSavedAndContinue = { currentScreen = AppScreen.HOME },
                            onBack = { currentScreen = AppScreen.HOME },
                        )

                        AppScreen.GUIDE -> CarPlayGuideScreen(
                            sessionManager = sessionManager,
                            onBack = { currentScreen = AppScreen.HOME },
                        )

                        AppScreen.HOME -> if (session.state == SessionState.CONNECTED && showCarPlayVideo) {
                            ConnectedCarPlayView(
                                sessionManager = sessionManager,
                                cornerRadiusDp = settings.blackCornersDp,
                            )
                        } else {
                            DisconnectedHomeScreen(
                                sessionManager = sessionManager,
                                session = session,
                                warnings = warnings,
                                selectedBtName = settings.targetBtName,
                                selectedBtMac = settings.targetBtMac,
                                askWhichDevice = settings.askWhichDevice,
                                autoPromptConnect = autoPromptDevicePicker,
                                onAutoPromptConsumed = { autoPromptDevicePicker = false },
                                transportLabel = settings.transportMode.label,
                                generationSummary = formatGenerationBadge(sessionManager.profile.generation.name),
                                onReturnToCarPlay = if (session.state == SessionState.CONNECTED) {
                                    { showCarPlayVideo = true }
                                } else {
                                    null
                                },
                                onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                                onOpenGuide = { currentScreen = AppScreen.GUIDE },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyFullscreen(sessionManager.settings.value.hideSystemBars)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
            currentScreen = AppScreen.SETTINGS
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullscreen(sessionManager.settings.value.hideSystemBars)
    }

    private fun applyFullscreen(hideBars: Boolean = true) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (!hideBars) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
        }
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "com.bydmax.carplay.extra.OPEN_SETTINGS"
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun ConnectedCarPlayView(
    sessionManager: CarPlaySessionManager,
    cornerRadiusDp: Int = 0,
) {
    val surfaceMod = if (cornerRadiusDp > 0) {
        Modifier.fillMaxSize().clip(RoundedCornerShape(cornerRadiusDp.dp))
    } else {
        Modifier.fillMaxSize()
    }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = surfaceMod,
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            sessionManager.attachMainSurface(holder.surface, width, height)
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            sessionManager.attachMainSurface(holder.surface, width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            sessionManager.attachMainSurface(null, 0, 0)
                        }
                    })
                    setOnTouchListener { view, event ->
                        sessionManager.sendTouch(CarPlayTouchMapper.contacts(event, view.width, view.height))
                        true
                    }
                }
            },
        )
    }
}

@Composable
private fun DisconnectedHomeScreen(
    sessionManager: CarPlaySessionManager,
    session: SessionSnapshot,
    warnings: List<HealthWarning>,
    selectedBtName: String,
    selectedBtMac: String,
    askWhichDevice: Boolean,
    autoPromptConnect: Boolean,
    onAutoPromptConsumed: () -> Unit,
    transportLabel: String,
    generationSummary: String,
    onReturnToCarPlay: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val context = LocalContext.current
    var pairedResult by remember { mutableStateOf(PairedDeviceReader.readBonded(context)) }
    var showDevicePicker by remember { mutableStateOf(false) }
    var connectAfterPick by remember { mutableStateOf(false) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        pairedResult = PairedDeviceReader.readBonded(context)
        if (!pairedResult.permissionMissing) showDevicePicker = true
    }

    val openPicker: (Boolean) -> Unit = { startConnect ->
        connectAfterPick = startConnect
        pairedResult = PairedDeviceReader.readBonded(context)
        if (pairedResult.permissionMissing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            showDevicePicker = true
        }
    }

    LaunchedEffect(autoPromptConnect) {
        pairedResult = PairedDeviceReader.readBonded(context)
        if (autoPromptConnect) {
            onAutoPromptConsumed()
            openPicker(true)
        }
    }

    val busy = session.state == SessionState.WAITING_AUTH ||
        session.state == SessionState.CONNECTING ||
        session.state == SessionState.RECONNECTING ||
        session.state == SessionState.CONNECTED

    val deviceDisplayName = selectedBtName.ifBlank { selectedBtMac }.ifBlank {
        pairedResult.devices.firstOrNull()?.displayLabel ?: "Nenhum dispositivo pareado"
    }

    DisconnectedHomeContent(
        session = session,
        warnings = warnings,
        deviceDisplayName = deviceDisplayName,
        transportLabel = transportLabel,
        generationSummary = generationSummary,
        onPickDevice = { openPicker(false) },
        onReturnToCarPlay = onReturnToCarPlay,
        onToggleConnection = {
            if (busy) {
                sessionManager.disconnect()
            } else {
                pairedResult = PairedDeviceReader.readBonded(context)
                if (askWhichDevice && pairedResult.devices.isNotEmpty()) {
                    openPicker(true)
                } else {
                    sessionManager.connect()
                }
            }
        },
        onOpenSettings = onOpenSettings,
        onOpenGuide = onOpenGuide,
        onOpenBydMaxSettings = { BydMaxNavigationHelper.openBydMaxCarPlaySettings(context) },
    )

    if (showDevicePicker) {
        PairedDeviceDialog(
            devices = pairedResult.devices,
            permissionMissing = pairedResult.permissionMissing,
            bluetoothUnavailable = pairedResult.bluetoothUnavailable,
            title = if (connectAfterPick) "Qual dispositivo conectar?" else "Selecionar dispositivo pareado",
            selectedMac = selectedBtMac,
            onSelect = { device ->
                sessionManager.selectPairedDevice(device)
                showDevicePicker = false
                if (connectAfterPick) {
                    connectAfterPick = false
                    sessionManager.connect()
                }
            },
            onOpenBluetoothPairing = {
                BydMaxNavigationHelper.openBluetoothPairingSettings(context)
            },
            onDismiss = {
                showDevicePicker = false
                connectAfterPick = false
            },
        )
    }
}

@Composable
internal fun DisconnectedHomeContent(
    session: SessionSnapshot,
    warnings: List<HealthWarning>,
    deviceDisplayName: String,
    transportLabel: String,
    generationSummary: String,
    onPickDevice: () -> Unit,
    onReturnToCarPlay: (() -> Unit)?,
    onToggleConnection: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenBydMaxSettings: () -> Unit = {},
) {
    val busy = session.state == SessionState.WAITING_AUTH ||
        session.state == SessionState.CONNECTING ||
        session.state == SessionState.RECONNECTING ||
        session.state == SessionState.CONNECTED
    val statusColor = when (session.state) {
        SessionState.CONNECTED -> CarPlayColors.Success
        SessionState.WAITING_AUTH,
        SessionState.CONNECTING,
        SessionState.RECONNECTING,
        -> CarPlayColors.Warning
        SessionState.ERROR,
        SessionState.IDLE,
        -> CarPlayColors.Danger
    }
    val statusText = when (session.state) {
        SessionState.IDLE -> "Desconectado"
        else -> session.statusDetail
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CarPlayColors.Background)
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Cabeçalho superior limpo
        CarPlayTopHeader(
            title = "CarPlay4BydMax",
            subtitle = "$generationSummary · $transportLabel",
            trailingBadge = {
                CarPlayStatusPill(text = statusText, accentColor = statusColor)
            },
        )

        // Bloco central equilibrado verticalmente na tela 12,8"
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                warnings.forEach { warning ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CarPlayColors.Warning.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, CarPlayColors.Warning),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = warning.code.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = CarPlayColors.Warning,
                            )
                            Text(
                                text = warning.message,
                                color = CarPlayColors.TextPrimary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                if (!session.errorMessage.isNullOrBlank()) {
                    Text(
                        text = session.errorMessage,
                        color = CarPlayColors.Danger,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                // Card do dispositivo pareado
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPickDevice),
                    colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                    border = BorderStroke(1.dp, CarPlayColors.Border),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dispositivo Bluetooth pareado",
                                color = CarPlayColors.TextSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = deviceDisplayName,
                                color = CarPlayColors.TextPrimary,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        CarPlayStatusPill(text = "Trocar", accentColor = CarPlayColors.Info)
                    }
                }

                // Ação principal (verde BYD Max >= 68 dp)
                if (onReturnToCarPlay != null) {
                    Button(
                        onClick = onReturnToCarPlay,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CarPlayColors.Primary,
                            contentColor = CarPlayColors.OnPrimary,
                        ),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Text(
                            text = "Voltar ao CarPlay",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Button(
                    onClick = onToggleConnection,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (busy) CarPlayColors.Danger else CarPlayColors.Primary,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(
                        text = if (busy) "Desconectar" else "Iniciar conexão",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                // Ações secundárias (>= 58 dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp),
                        border = BorderStroke(1.dp, CarPlayColors.Border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = CarPlayColors.Surface,
                            contentColor = CarPlayColors.TextPrimary,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Configuração", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onOpenGuide,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp),
                        border = BorderStroke(1.dp, CarPlayColors.Border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = CarPlayColors.Surface,
                            contentColor = CarPlayColors.TextPrimary,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Guia", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onOpenBydMaxSettings,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp),
                        border = BorderStroke(1.dp, CarPlayColors.Info.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = CarPlayColors.Info.copy(alpha = 0.12f),
                            contentColor = CarPlayColors.Info,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Ajustes no BYD Max", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PairedDeviceDialog(
    devices: List<PairedDevice>,
    permissionMissing: Boolean,
    bluetoothUnavailable: Boolean,
    title: String,
    selectedMac: String,
    onSelect: (PairedDevice) -> Unit,
    onOpenBluetoothPairing: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = CarPlayColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    permissionMissing -> Text("Permita acesso a dispositivos Bluetooth próximos para listar os iPhones pareados.")
                    bluetoothUnavailable -> Text("Bluetooth indisponível nesta central no momento.")
                    devices.isEmpty() -> Text("Nenhum dispositivo pareado encontrado. Pareie seu iPhone no Bluetooth do carro.")
                    else -> devices.forEach { device ->
                        val isSelected = device.mac == selectedMac
                        OutlinedButton(
                            onClick = { onSelect(device) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) CarPlayColors.Primary else CarPlayColors.Border,
                            ),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    device.displayLabel,
                                    color = CarPlayColors.TextPrimary,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    device.mac,
                                    color = CarPlayColors.TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenBluetoothPairing) {
                Text("Parear novo", color = CarPlayColors.Info, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = CarPlayColors.TextPrimary)
            }
        },
    )
}

internal fun formatGenerationBadge(generationName: String): String {
    val label = when (generationName) {
        "DILINK_3" -> "DiLink 3.0"
        "DILINK_4" -> "DiLink 4.0"
        "PLATFORM_21" -> "Platform 21"
        "DILINK_5" -> "DiLink 5.0/5.1"
        else -> "BYD Genérico"
    }
    return "$label · Android ${Build.VERSION.RELEASE}"
}

@Preview(
    name = "Home (12.8 Dark)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Preview(
    name = "Home (12.8 Light)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
    showBackground = true,
)
@Composable
private fun CarPlayHomeScreenPreview() {
    CarPlayTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = CarPlayColors.Background) {
            DisconnectedHomeContent(
                session = SessionSnapshot(
                    state = SessionState.IDLE,
                    statusDetail = "Desconectado",
                ),
                warnings = emptyList(),
                deviceDisplayName = "iPhone 15 Pro",
                transportLabel = "Hotspot do carro",
                generationSummary = "DiLink 3.0 · Android 10",
                onPickDevice = {},
                onReturnToCarPlay = null,
                onToggleConnection = {},
                onOpenSettings = {},
                onOpenGuide = {},
            )
        }
    }
}
