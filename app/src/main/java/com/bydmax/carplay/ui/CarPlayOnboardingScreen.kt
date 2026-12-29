package com.bydmax.carplay.ui

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmax.carplay.session.AppThemeMode
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.PairedDevice
import com.bydmax.carplay.session.PairedDeviceReader
import com.bydmax.carplay.session.TransportMode

private val OnboardingConnectionModes = listOf(
    TransportMode.CAR_HOTSPOT to "Recomendado · usa o ponto de acesso Wi-Fi da central",
    TransportMode.WIFI_DIRECT to "Sem fio direto entre a central e o iPhone",
    TransportMode.SAME_LAN to "Central e iPhone na mesma rede Wi-Fi",
    TransportMode.USB to "Conexão por cabo de dados na porta USB principal",
)

/**
 * Assistente de Configuração Inicial em 3 etapas (`UI_SPEC.md` BYD Max):
 * 1. Modo de conexão
 * 2. Escolher dispositivo pareado ou parear novo dispositivo
 * 3. Preferências (Aparência, Perguntar dispositivo, Iniciar automaticamente ao abrir) + atalho BYD Max
 */
@Composable
fun CarPlayOnboardingScreen(
    sessionManager: CarPlaySessionManager,
    onCompleted: () -> Unit,
) {
    val context = LocalContext.current
    val current by sessionManager.settings.collectAsState()

    var step by remember { mutableIntStateOf(0) } // 0, 1, 2
    var transportMode by remember {
        mutableStateOf(
            if (current.transportMode == TransportMode.AUTO) TransportMode.CAR_HOTSPOT else current.transportMode,
        )
    }
    var hotspotSsid by remember { mutableStateOf(current.hotspotSsid) }
    var hotspotPassphrase by remember { mutableStateOf(current.hotspotPassphrase) }
    var sameLanHost by remember { mutableStateOf(current.sameLanHost) }

    var pairedResult by remember { mutableStateOf(PairedDeviceReader.readBonded(context)) }
    var selectedMac by remember { mutableStateOf(current.targetBtMac) }
    var selectedName by remember { mutableStateOf(current.targetBtName) }

    var themeMode by remember { mutableStateOf(current.themeMode) }
    var askWhichDevice by remember { mutableStateOf(current.askWhichDevice) }
    var autoConnectOnOpen by remember { mutableStateOf(current.autoConnectOnOpen) }
    var bydMaxFeedback by remember { mutableStateOf<String?>(null) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        pairedResult = PairedDeviceReader.readBonded(context)
    }

    LaunchedEffect(step) {
        if (step == 1) {
            pairedResult = PairedDeviceReader.readBonded(context)
            if (selectedMac.isBlank() && pairedResult.devices.isNotEmpty()) {
                selectedMac = pairedResult.devices.first().mac
                selectedName = pairedResult.devices.first().displayLabel
            }
        }
    }

    CarPlayOnboardingContent(
        step = step,
        generationBadge = formatGenerationBadge(sessionManager.profile.generation.name),
        transportMode = transportMode,
        onTransportModeChange = { transportMode = it },
        hotspotSsid = hotspotSsid,
        onHotspotSsidChange = { hotspotSsid = it },
        hotspotPassphrase = hotspotPassphrase,
        onHotspotPassphraseChange = { hotspotPassphrase = it },
        sameLanHost = sameLanHost,
        onSameLanHostChange = { sameLanHost = it },
        pairedDevices = pairedResult.devices,
        btPermissionMissing = pairedResult.permissionMissing,
        selectedMac = selectedMac,
        onSelectDevice = { dev ->
            selectedMac = dev.mac
            selectedName = dev.displayLabel
        },
        onRequestBtPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            }
        },
        onOpenBluetoothPairing = {
            BydMaxNavigationHelper.openBluetoothPairingSettings(context)
        },
        onRefreshPaired = {
            pairedResult = PairedDeviceReader.readBonded(context)
        },
        themeMode = themeMode,
        onThemeModeChange = { mode ->
            themeMode = mode
            sessionManager.updateSettings(current.copy(themeMode = mode))
        },
        askWhichDevice = askWhichDevice,
        onAskWhichDeviceChange = { askWhichDevice = it },
        autoConnectOnOpen = autoConnectOnOpen,
        onAutoConnectOnOpenChange = { autoConnectOnOpen = it },
        bydMaxFeedback = bydMaxFeedback,
        onOpenBydMaxSettings = {
            val opened = BydMaxNavigationHelper.openBydMaxCarPlaySettings(context)
            bydMaxFeedback = if (opened) null else "BYD Max não encontrado nesta central."
        },
        onStepBack = { if (step > 0) step-- },
        onStepNext = {
            if (step < 2) {
                step++
            } else {
                val updated = current.copy(
                    transportMode = transportMode,
                    hotspotSsid = hotspotSsid.trim(),
                    hotspotPassphrase = hotspotPassphrase,
                    sameLanHost = sameLanHost.trim(),
                    targetBtMac = selectedMac,
                    targetBtName = selectedName,
                    themeMode = themeMode,
                    askWhichDevice = askWhichDevice,
                    autoConnectOnOpen = autoConnectOnOpen,
                )
                sessionManager.completeInitialSetup(updated)
                onCompleted()
            }
        },
    )
}

@Composable
internal fun CarPlayOnboardingContent(
    step: Int,
    generationBadge: String,
    transportMode: TransportMode,
    onTransportModeChange: (TransportMode) -> Unit,
    hotspotSsid: String,
    onHotspotSsidChange: (String) -> Unit,
    hotspotPassphrase: String,
    onHotspotPassphraseChange: (String) -> Unit,
    sameLanHost: String,
    onSameLanHostChange: (String) -> Unit,
    pairedDevices: List<PairedDevice>,
    btPermissionMissing: Boolean,
    selectedMac: String,
    onSelectDevice: (PairedDevice) -> Unit,
    onRequestBtPermission: () -> Unit,
    onOpenBluetoothPairing: () -> Unit,
    onRefreshPaired: () -> Unit,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    askWhichDevice: Boolean,
    onAskWhichDeviceChange: (Boolean) -> Unit,
    autoConnectOnOpen: Boolean,
    onAutoConnectOnOpenChange: (Boolean) -> Unit,
    bydMaxFeedback: String?,
    onOpenBydMaxSettings: () -> Unit,
    onStepBack: () -> Unit,
    onStepNext: () -> Unit,
) {
    val stepTitle = when (step) {
        0 -> "1. Modo de conexão"
        1 -> "2. Dispositivo iPhone"
        else -> "3. Preferências e finalizar"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CarPlayColors.Background)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Cabeçalho unificado + badge de etapa
        CarPlayTopHeader(
            title = "Configuração inicial",
            subtitle = "$stepTitle · $generationBadge",
            onBack = if (step > 0) onStepBack else null,
            backLabel = "Anterior",
            trailingBadge = {
                CarPlayStatusPill(
                    text = "Etapa ${step + 1} de 3",
                    accentColor = CarPlayColors.Primary,
                )
            },
        )

        // Barra segmentada de progresso (3 etapas)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (idx in 0..2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            if (idx <= step) CarPlayColors.Primary else CarPlayColors.SurfaceElevated,
                        ),
                )
            }
        }

        // Conteúdo da etapa atual
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (step) {
                0 -> {
                    // ETAPA 1: Modo de conexão em grade 2x2 limpa
                    OnboardingConnectionModes.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            pair.forEach { (mode, desc) ->
                                val selected = transportMode == mode
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 96.dp)
                                        .clickable { onTransportModeChange(mode) },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (selected) {
                                            CarPlayColors.Primary.copy(alpha = 0.14f)
                                        } else {
                                            CarPlayColors.Surface
                                        },
                                    ),
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) CarPlayColors.Primary else CarPlayColors.Border,
                                    ),
                                    shape = RoundedCornerShape(18.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = mode.label,
                                            color = if (selected) CarPlayColors.Primary else CarPlayColors.TextPrimary,
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                        Text(
                                            text = desc,
                                            color = CarPlayColors.TextSecondary,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (transportMode == TransportMode.CAR_HOTSPOT || transportMode == TransportMode.SAME_LAN) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                            border = BorderStroke(1.dp, CarPlayColors.Border),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                OutlinedTextField(
                                    value = hotspotSsid,
                                    onValueChange = onHotspotSsidChange,
                                    label = { Text("Nome do Wi-Fi / SSID") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                if (transportMode == TransportMode.CAR_HOTSPOT) {
                                    OutlinedTextField(
                                        value = hotspotPassphrase,
                                        onValueChange = onHotspotPassphraseChange,
                                        label = { Text("Senha do Hotspot") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = sameLanHost,
                                        onValueChange = onSameLanHostChange,
                                        label = { Text("IP ou Host na rede") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // ETAPA 2: Escolher dispositivo pareado OU Parear novo dispositivo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Coluna esquerda: Dispositivos já pareados
                        Card(
                            modifier = Modifier.weight(1.35f),
                            colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                            border = BorderStroke(1.dp, CarPlayColors.Border),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Dispositivos pareados",
                                        color = CarPlayColors.TextPrimary,
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    OutlinedButton(
                                        onClick = onRefreshPaired,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CarPlayColors.Border),
                                    ) {
                                        Text("Atualizar", color = CarPlayColors.TextPrimary)
                                    }
                                }

                                when {
                                    btPermissionMissing -> {
                                        Text(
                                            text = "Permita o acesso ao Bluetooth para listar os iPhones pareados na central.",
                                            color = CarPlayColors.TextSecondary,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                        Button(
                                            onClick = onRequestBtPermission,
                                            modifier = Modifier.height(56.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = CarPlayColors.Primary,
                                                contentColor = CarPlayColors.OnPrimary,
                                            ),
                                        ) {
                                            Text("Permitir Bluetooth")
                                        }
                                    }
                                    pairedDevices.isEmpty() -> {
                                        Text(
                                            text = "Nenhum aparelho pareado encontrado ainda. Use o botão ao lado para parear seu iPhone.",
                                            color = CarPlayColors.TextSecondary,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                    else -> {
                                        pairedDevices.forEach { device ->
                                            val isSelected = device.mac == selectedMac
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 64.dp)
                                                    .clickable { onSelectDevice(device) },
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (isSelected) {
                                                        CarPlayColors.Primary.copy(alpha = 0.16f)
                                                    } else {
                                                        CarPlayColors.SurfaceElevated
                                                    },
                                                ),
                                                border = BorderStroke(
                                                    width = if (isSelected) 2.dp else 1.dp,
                                                    color = if (isSelected) CarPlayColors.Primary else CarPlayColors.Border,
                                                ),
                                                shape = RoundedCornerShape(14.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = device.displayLabel,
                                                            color = CarPlayColors.TextPrimary,
                                                            style = MaterialTheme.typography.titleMedium,
                                                        )
                                                        Text(
                                                            text = device.mac,
                                                            color = CarPlayColors.TextSecondary,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                        )
                                                    }
                                                    if (isSelected) {
                                                        CarPlayStatusPill(
                                                            text = "Selecionado",
                                                            accentColor = CarPlayColors.Primary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Coluna direita: Parear um novo dispositivo
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                            border = BorderStroke(1.dp, CarPlayColors.Border),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = "Novo iPhone?",
                                    color = CarPlayColors.TextPrimary,
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = "Abra as configurações de Bluetooth da central BYD para parear um novo iPhone. Depois volte e toque em Atualizar.",
                                    color = CarPlayColors.TextSecondary,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Button(
                                    onClick = onOpenBluetoothPairing,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(58.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CarPlayColors.Info,
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Text(
                                        text = "Parear novo dispositivo",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    // ETAPA 3: Aparência, Perguntar dispositivo, Auto-iniciar ao abrir + Atalho BYD Max
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Coluna esquerda: Preferências
                        Card(
                            modifier = Modifier.weight(1.25f),
                            colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                            border = BorderStroke(1.dp, CarPlayColors.Border),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text(
                                    text = "Aparência",
                                    color = CarPlayColors.TextPrimary,
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                CarPlaySegmentedRow(
                                    options = AppThemeMode.entries.map { it to it.label },
                                    selected = themeMode,
                                    onSelect = onThemeModeChange,
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(CarPlayColors.Border),
                                )

                                OnboardingToggleRow(
                                    title = "Perguntar qual dispositivo conectar",
                                    subtitle = "Mostra a lista de iPhones pareados antes de iniciar.",
                                    checked = askWhichDevice,
                                    onCheckedChange = onAskWhichDeviceChange,
                                )

                                OnboardingToggleRow(
                                    title = "Iniciar automaticamente ao abrir o app",
                                    subtitle = if (askWhichDevice) {
                                        "Ao abrir, pergunta qual iPhone usar e já inicia a conexão."
                                    } else {
                                        "Conecta automaticamente ao iPhone selecionado ao abrir."
                                    },
                                    checked = autoConnectOnOpen,
                                    onCheckedChange = onAutoConnectOnOpenChange,
                                )
                            }
                        }

                        // Coluna direita: Atalho para todas as configurações no BYD Max
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                            border = BorderStroke(1.dp, CarPlayColors.Info.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = "Todas as configurações no BYD Max",
                                    color = CarPlayColors.TextPrimary,
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = "Ajustes de tamanho de ícones (mm), resolução, FPS, tema do mapa, áudio, volante e integração com o painel ficam centralizados no BYD Max.",
                                    color = CarPlayColors.TextSecondary,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                OutlinedButton(
                                    onClick = onOpenBydMaxSettings,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(58.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, CarPlayColors.Info),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = CarPlayColors.Info.copy(alpha = 0.12f),
                                        contentColor = CarPlayColors.Info,
                                    ),
                                ) {
                                    Text(
                                        text = "Ver todas as configurações no BYD Max",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                if (!bydMaxFeedback.isNullOrBlank()) {
                                    Text(
                                        text = bydMaxFeedback,
                                        color = CarPlayColors.Warning,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Rodapé fixo da etapa (botão primário >= 60 dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = onStepBack,
                    modifier = Modifier
                        .weight(0.55f)
                        .height(60.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CarPlayColors.Border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CarPlayColors.Surface,
                        contentColor = CarPlayColors.TextPrimary,
                    ),
                ) {
                    Text("Voltar", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = onStepNext,
                modifier = Modifier
                    .weight(1f)
                    .height(60.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CarPlayColors.Primary,
                    contentColor = CarPlayColors.OnPrimary,
                ),
            ) {
                Text(
                    text = if (step < 2) "Continuar" else "Concluir configuração",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun <T> CarPlaySegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CarPlayColors.SurfaceElevated)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) CarPlayColors.Primary else Color.Transparent)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (active) CarPlayColors.OnPrimary else CarPlayColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun OnboardingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = CarPlayColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = subtitle,
                color = CarPlayColors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CarPlayColors.Primary,
                uncheckedThumbColor = CarPlayColors.TextSecondary,
                uncheckedTrackColor = CarPlayColors.SurfaceElevated,
                uncheckedBorderColor = CarPlayColors.Border,
            ),
        )
    }
}

@Preview(
    name = "Inicial · Etapa 1 Conexão (12.8 Dark)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun CarPlayOnboardingStep1Preview() {
    CarPlayTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = CarPlayColors.Background) {
            CarPlayOnboardingContent(
                step = 0,
                generationBadge = "DiLink 3.0 · Android 10",
                transportMode = TransportMode.CAR_HOTSPOT,
                onTransportModeChange = {},
                hotspotSsid = "BYD-SongPro",
                onHotspotSsidChange = {},
                hotspotPassphrase = "********",
                onHotspotPassphraseChange = {},
                sameLanHost = "",
                onSameLanHostChange = {},
                pairedDevices = emptyList(),
                btPermissionMissing = false,
                selectedMac = "",
                onSelectDevice = {},
                onRequestBtPermission = {},
                onOpenBluetoothPairing = {},
                onRefreshPaired = {},
                themeMode = AppThemeMode.AUTO,
                onThemeModeChange = {},
                askWhichDevice = false,
                onAskWhichDeviceChange = {},
                autoConnectOnOpen = true,
                onAutoConnectOnOpenChange = {},
                bydMaxFeedback = null,
                onOpenBydMaxSettings = {},
                onStepBack = {},
                onStepNext = {},
            )
        }
    }
}

@Preview(
    name = "Inicial · Etapa 2 Dispositivo (12.8 Dark)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun CarPlayOnboardingStep2Preview() {
    CarPlayTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = CarPlayColors.Background) {
            CarPlayOnboardingContent(
                step = 1,
                generationBadge = "DiLink 3.0 · Android 10",
                transportMode = TransportMode.CAR_HOTSPOT,
                onTransportModeChange = {},
                hotspotSsid = "BYD-SongPro",
                onHotspotSsidChange = {},
                hotspotPassphrase = "********",
                onHotspotPassphraseChange = {},
                sameLanHost = "",
                onSameLanHostChange = {},
                pairedDevices = listOf(
                    PairedDevice("iPhone 15 Pro", "AA:BB:CC:11:22:33"),
                    PairedDevice("iPhone de Maria", "DD:EE:FF:44:55:66"),
                ),
                btPermissionMissing = false,
                selectedMac = "AA:BB:CC:11:22:33",
                onSelectDevice = {},
                onRequestBtPermission = {},
                onOpenBluetoothPairing = {},
                onRefreshPaired = {},
                themeMode = AppThemeMode.AUTO,
                onThemeModeChange = {},
                askWhichDevice = true,
                onAskWhichDeviceChange = {},
                autoConnectOnOpen = true,
                onAutoConnectOnOpenChange = {},
                bydMaxFeedback = null,
                onOpenBydMaxSettings = {},
                onStepBack = {},
                onStepNext = {},
            )
        }
    }
}

@Preview(
    name = "Inicial · Etapa 3 Preferências (12.8 Dark)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun CarPlayOnboardingStep3Preview() {
    CarPlayTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = CarPlayColors.Background) {
            CarPlayOnboardingContent(
                step = 2,
                generationBadge = "DiLink 3.0 · Android 10",
                transportMode = TransportMode.CAR_HOTSPOT,
                onTransportModeChange = {},
                hotspotSsid = "BYD-SongPro",
                onHotspotSsidChange = {},
                hotspotPassphrase = "********",
                onHotspotPassphraseChange = {},
                sameLanHost = "",
                onSameLanHostChange = {},
                pairedDevices = emptyList(),
                btPermissionMissing = false,
                selectedMac = "",
                onSelectDevice = {},
                onRequestBtPermission = {},
                onOpenBluetoothPairing = {},
                onRefreshPaired = {},
                themeMode = AppThemeMode.AUTO,
                onThemeModeChange = {},
                askWhichDevice = true,
                onAskWhichDeviceChange = {},
                autoConnectOnOpen = true,
                onAutoConnectOnOpenChange = {},
                bydMaxFeedback = null,
                onOpenBydMaxSettings = {},
                onStepBack = {},
                onStepNext = {},
            )
        }
    }
}
