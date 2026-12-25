package com.bydmax.carplay.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.HealthWarning
import com.bydmax.carplay.session.PairedDevice
import com.bydmax.carplay.session.PairedDeviceReader
import com.bydmax.carplay.session.SessionSnapshot
import com.bydmax.carplay.session.SessionState
import com.shilapi.xcertplay.airplay.AirPlayContact

private enum class AppScreen { HOME, SETTINGS, GUIDE }

/**
 * Fullscreen automotive launcher activity for CarPlay4BydMax.
 * Written from scratch in Kotlin + Jetpack Compose (GPL-3.0).
 *
 * First open (`initialSetupCompleted == false`) opens directly on [CarPlaySettingsScreen];
 * subsequent opens go straight to the Main Screen (or fullscreen CarPlay video when connected).
 */
class CarPlayMainActivity : ComponentActivity() {
    private lateinit var sessionManager: CarPlaySessionManager
    private var currentScreen by mutableStateOf(AppScreen.HOME)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = CarPlaySessionManager.getInstance(this)
        val openSettings = intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true
        currentScreen = if (openSettings || !sessionManager.settings.value.initialSetupCompleted) {
            AppScreen.SETTINGS
        } else {
            AppScreen.HOME
        }
        applyFullscreen()

        setContent {
            val settings by sessionManager.settings.collectAsState()
            val session by sessionManager.session.collectAsState()
            val warnings by sessionManager.warnings.collectAsState()

            CarPlayTheme(themeMode = settings.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CarPlayColors.Background,
                ) {
                    when (currentScreen) {
                        AppScreen.SETTINGS -> CarPlaySettingsScreen(
                            sessionManager = sessionManager,
                            isInitialSetup = !settings.initialSetupCompleted,
                            onSavedAndContinue = { currentScreen = AppScreen.HOME },
                            onBack = {
                                if (settings.initialSetupCompleted) currentScreen = AppScreen.HOME
                            },
                        )

                        AppScreen.GUIDE -> CarPlayGuideScreen(
                            sessionManager = sessionManager,
                            onBack = { currentScreen = AppScreen.HOME },
                        )

                        AppScreen.HOME -> if (session.state == SessionState.CONNECTED) {
                            ConnectedCarPlayView(
                                session = session,
                                sessionManager = sessionManager,
                                onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                                onDisconnect = { sessionManager.disconnect() },
                            )
                        } else {
                            DisconnectedHomeScreen(
                                sessionManager = sessionManager,
                                session = session,
                                warnings = warnings,
                                selectedBtName = settings.targetBtName,
                                selectedBtMac = settings.targetBtMac,
                                askWhichDevice = settings.askWhichDevice,
                                transportLabel = settings.transportMode.label,
                                generationSummary = formatGenerationBadge(sessionManager.profile.generation.name),
                                onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                                onOpenGuide = { currentScreen = AppScreen.GUIDE },
                            )
                        }
                    }
                }
            }
        }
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
        if (hasFocus) applyFullscreen()
    }

    private fun applyFullscreen() {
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
    session: SessionSnapshot,
    sessionManager: CarPlaySessionManager,
    onOpenSettings: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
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
                        val w = view.width.coerceAtLeast(1)
                        val h = view.height.coerceAtLeast(1)
                        val pressed = event.actionMasked != MotionEvent.ACTION_UP &&
                            event.actionMasked != MotionEvent.ACTION_CANCEL
                        val contacts = (0 until event.pointerCount).map { idx ->
                            AirPlayContact(
                                id = event.getPointerId(idx),
                                x = (event.getX(idx) / w).coerceIn(0f, 1f).toDouble(),
                                y = (event.getY(idx) / h).coerceIn(0f, 1f).toDouble(),
                                down = pressed,
                            )
                        }
                        sessionManager.sendTouch(contacts)
                        true
                    }
                }
            },
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .background(CarPlayColors.Surface.copy(alpha = 0.88f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (session.phoneName.isNotBlank()) {
                Text(
                    text = session.phoneName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CarPlayColors.TextPrimary,
                )
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Configuração")
            }
            Button(
                onClick = onDisconnect,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CarPlayColors.Danger),
            ) {
                Text("Desconectar", color = Color.White)
            }
        }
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
    transportLabel: String,
    generationSummary: String,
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

    LaunchedEffect(Unit) {
        pairedResult = PairedDeviceReader.readBonded(context)
    }

    val busy = session.state == SessionState.WAITING_AUTH ||
        session.state == SessionState.CONNECTING ||
        session.state == SessionState.RECONNECTING
    val statusColor = when (session.state) {
        SessionState.CONNECTED -> CarPlayColors.Success
        SessionState.WAITING_AUTH,
        SessionState.CONNECTING,
        SessionState.RECONNECTING,
        -> CarPlayColors.Warning
        SessionState.ERROR -> CarPlayColors.Danger
        SessionState.IDLE -> CarPlayColors.TextSecondary
    }

    val deviceDisplayName = selectedBtName.ifBlank { selectedBtMac }.ifBlank {
        pairedResult.devices.firstOrNull()?.displayLabel ?: "Nenhum dispositivo pareado"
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header + discreet status / generation badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("CarPlay4BydMax", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "$generationSummary · $transportLabel",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = CarPlayColors.SurfaceElevated),
                border = BorderStroke(1.dp, statusColor),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = session.statusDetail,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = statusColor,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        // HealthWarning banners
        warnings.forEach { warning ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CarPlayColors.Warning.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, CarPlayColors.Warning),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = warning.code.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = CarPlayColors.Warning,
                    )
                    Text(text = warning.message, style = MaterialTheme.typography.bodyMedium)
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

        Spacer(Modifier.height(4.dp))

        // Large prominent paired-device selector card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { openPicker(false) },
            colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
            border = BorderStroke(1.5.dp, CarPlayColors.Border),
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dispositivo Bluetooth pareado",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = deviceDisplayName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "Trocar",
                    color = CarPlayColors.Primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        // Big primary button (>= 64dp)
        Button(
            onClick = {
                if (busy) {
                    sessionManager.disconnect()
                } else {
                    pairedResult = PairedDeviceReader.readBonded(context)
                    if (askWhichDevice && pairedResult.devices.size >= 2) {
                        openPicker(true)
                    } else {
                        sessionManager.connect()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (busy) CarPlayColors.Danger else CarPlayColors.Primary,
            ),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(
                text = if (busy) "Desconectar" else "Iniciar conexão",
                color = if (busy) Color.White else CarPlayColors.OnPrimary,
                style = MaterialTheme.typography.titleLarge,
            )
        }

        // Two smaller side-by-side buttons below: Configuração and Guia
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                border = BorderStroke(1.2.dp, CarPlayColors.Border),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Configuração", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(
                onClick = onOpenGuide,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                border = BorderStroke(1.2.dp, CarPlayColors.Border),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Guia", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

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
            onDismiss = {
                showDevicePicker = false
                connectAfterPick = false
            },
        )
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
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    permissionMissing -> Text("Permita acesso a dispositivos Bluetooth próximos para listar os iPhones pareados.")
                    bluetoothUnavailable -> Text("Bluetooth indisponível nesta central no momento.")
                    devices.isEmpty() -> Text("Nenhum dispositivo pareado encontrado. Pareie seu iPhone no Bluetooth do carro.")
                    else -> devices.forEach { device ->
                        val isSelected = device.mac == selectedMac
                        OutlinedButton(
                            onClick = { onSelect(device) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) CarPlayColors.Primary else CarPlayColors.Border,
                            ),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(device.displayLabel, style = MaterialTheme.typography.titleMedium)
                                Text(device.mac, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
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
