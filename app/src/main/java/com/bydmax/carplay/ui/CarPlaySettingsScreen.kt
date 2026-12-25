package com.bydmax.carplay.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bydmax.carplay.byd.BydCapability
import com.bydmax.carplay.byd.BydClusterRoute
import com.bydmax.carplay.byd.BydGeneration
import com.bydmax.carplay.mfi.MfiBackend
import com.bydmax.carplay.mfi.MfiConfig
import com.bydmax.carplay.mfi.MfiUriStore
import com.bydmax.carplay.mfi.MfiValidationResult
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.ClusterProjectionShape
import com.bydmax.carplay.session.TransportMode

/**
 * Lean 4-section automotive settings screen written from scratch in Jetpack Compose (GPL-3.0):
 * 1. Autenticação MFi
 * 2. Conexão
 * 3. Tela e Áudio
 * 4. Cluster e Volante BYD (gated strictly by `BydGenerationProfile`)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CarPlaySettingsScreen(
    sessionManager: CarPlaySessionManager,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings by sessionManager.settings.collectAsState()
    val profile = sessionManager.profile
    val allowedRoutes = remember(profile) { sessionManager.routeManager.availableRoutes() }

    val initialMfi = remember { MfiUriStore.loadConfig(context) }
    var mfiBackend by remember { mutableStateOf(initialMfi.backend) }
    var certUri by remember { mutableStateOf((initialMfi as? MfiConfig.LocalDocumentFiles)?.certificateUri.orEmpty()) }
    var keyUri by remember { mutableStateOf((initialMfi as? MfiConfig.LocalDocumentFiles)?.privateKeyUri.orEmpty()) }
    var ch341Vid by remember {
        mutableStateOf(
            ((initialMfi as? MfiConfig.UsbCh341)?.vendorId ?: MfiConfig.UsbCh341.DEFAULT_VENDOR_ID)
                .toString(16),
        )
    }
    var ch341Pid by remember {
        mutableStateOf(
            ((initialMfi as? MfiConfig.UsbCh341)?.productId ?: MfiConfig.UsbCh341.DEFAULT_PRODUCT_ID)
                .toString(16),
        )
    }
    var i2cPath by remember {
        mutableStateOf((initialMfi as? MfiConfig.LinuxI2c)?.devicePath ?: MfiConfig.LinuxI2c.DEFAULT_DEVICE_PATH)
    }
    var remoteUrl by remember { mutableStateOf((initialMfi as? MfiConfig.RemoteHttp)?.serverUrl.orEmpty()) }
    var remoteToken by remember { mutableStateOf(settings.remoteMfiToken) }
    var mfiStatus by remember { mutableStateOf<String?>(null) }
    var mfiValid by remember { mutableStateOf<Boolean?>(null) }

    val certPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            certUri = uri.toString()
            if (keyUri.isNotBlank()) {
                runCatching { MfiUriStore.saveLocalDocuments(context, uri, Uri.parse(keyUri)) }
                    .onSuccess {
                        mfiValid = true
                        mfiStatus = "URIs .p7b/.pk8 salvas (somente referência persistente)."
                    }
                    .onFailure {
                        mfiValid = false
                        mfiStatus = it.message
                    }
            }
        }
    }

    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            keyUri = uri.toString()
            if (certUri.isNotBlank()) {
                runCatching { MfiUriStore.saveLocalDocuments(context, Uri.parse(certUri), uri) }
                    .onSuccess {
                        mfiValid = true
                        mfiStatus = "URIs .p7b/.pk8 salvas (somente referência persistente)."
                    }
                    .onFailure {
                        mfiValid = false
                        mfiStatus = it.message
                    }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Configurações", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Voltar")
            }
        }

        // 1. Autenticação MFi
        SettingsSectionCard("1. Autenticação MFi") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MfiBackend.entries.forEach { backend ->
                    FilterChip(
                        selected = mfiBackend == backend,
                        onClick = {
                            mfiBackend = backend
                            MfiUriStore.saveBackend(context, backend)
                            mfiStatus = null
                            mfiValid = null
                        },
                        label = { Text(mfiLabel(backend)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when (mfiBackend) {
                MfiBackend.LOCAL_DOCUMENT_FILES -> {
                    Text(
                        "Selecione os arquivos DER .p7b e .pk8. Apenas a URI persistente é salva (nenhuma chave em SharedPreferences).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = { certPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        ) {
                            Text(if (certUri.isBlank()) "Selecionar .p7b" else "Trocar .p7b")
                        }
                        OutlinedButton(
                            onClick = { keyPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        ) {
                            Text(if (keyUri.isBlank()) "Selecionar .pk8" else "Trocar .pk8")
                        }
                    }
                    if (certUri.isNotBlank() || keyUri.isNotBlank()) {
                        Text(
                            text = "Cert: ${certUri.ifBlank { "—" }}\nChave: ${keyUri.ifBlank { "—" }}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                MfiBackend.USB_CH341 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = ch341Vid,
                            onValueChange = { ch341Vid = it },
                            label = { Text("VID (hex)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = ch341Pid,
                            onValueChange = { ch341Pid = it },
                            label = { Text("PID (hex)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                MfiBackend.LINUX_I2C -> {
                    OutlinedTextField(
                        value = i2cPath,
                        onValueChange = { i2cPath = it },
                        label = { Text("Dispositivo /dev/i2c-N") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                MfiBackend.REMOTE_HTTP -> {
                    OutlinedTextField(
                        value = remoteUrl,
                        onValueChange = { remoteUrl = it },
                        label = { Text("URL do servidor Remote MFi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = remoteToken,
                        onValueChange = { remoteToken = it },
                        label = { Text("Bearer token (opcional, apenas em memória)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Button(
                onClick = {
                    val candidate = when (mfiBackend) {
                        MfiBackend.LOCAL_DOCUMENT_FILES -> MfiConfig.LocalDocumentFiles(certUri, keyUri)
                        MfiBackend.USB_CH341 -> MfiConfig.UsbCh341(
                            vendorId = ch341Vid.trim().toIntOrNull(16) ?: 0,
                            productId = ch341Pid.trim().toIntOrNull(16) ?: 0,
                        )
                        MfiBackend.LINUX_I2C -> MfiConfig.LinuxI2c(i2cPath.trim())
                        MfiBackend.REMOTE_HTTP -> MfiConfig.RemoteHttp(remoteUrl.trim(), remoteToken.ifEmpty { null })
                    }
                    when (val result = candidate.validate()) {
                        is MfiValidationResult.Valid -> {
                            when (candidate) {
                                is MfiConfig.LocalDocumentFiles ->
                                    MfiUriStore.saveLocalDocuments(context, Uri.parse(certUri), Uri.parse(keyUri))
                                is MfiConfig.UsbCh341 ->
                                    MfiUriStore.saveUsbCh341(context, candidate.vendorId, candidate.productId)
                                is MfiConfig.LinuxI2c ->
                                    MfiUriStore.saveLinuxI2c(context, candidate.devicePath)
                                is MfiConfig.RemoteHttp -> {
                                    MfiUriStore.saveRemoteServerUrl(context, candidate.serverUrl)
                                    sessionManager.updateSettings(settings.copy(remoteMfiToken = remoteToken))
                                }
                            }
                            mfiValid = true
                            mfiStatus = "Configuração MFi válida e salva."
                        }
                        is MfiValidationResult.Invalid -> {
                            mfiValid = false
                            mfiStatus = result.reason
                        }
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Validar e salvar MFi")
            }
            if (mfiStatus != null) {
                Text(
                    text = mfiStatus!!,
                    color = if (mfiValid == true) CarPlayColors.Success else CarPlayColors.Danger,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // 2. Conexão
        SettingsSectionCard("2. Conexão") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransportMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.transportMode == mode,
                        onClick = { sessionManager.updateSettings(settings.copy(transportMode = mode)) },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            SwitchRow(
                title = "Iniciar automaticamente ao abrir",
                checked = settings.autoStart,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(autoStart = it)) },
            )
            if (settings.transportMode == TransportMode.CAR_HOTSPOT || settings.transportMode == TransportMode.SAME_LAN) {
                OutlinedTextField(
                    value = settings.hotspotSsid,
                    onValueChange = { sessionManager.updateSettings(settings.copy(hotspotSsid = it)) },
                    label = { Text("SSID da rede Wi-Fi / Hotspot") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = settings.hotspotPassphrase,
                    onValueChange = { sessionManager.updateSettings(settings.copy(hotspotPassphrase = it)) },
                    label = { Text("Senha Wi-Fi") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = settings.hotspotInterface,
                    onValueChange = { sessionManager.updateSettings(settings.copy(hotspotInterface = it)) },
                    label = { Text("Interface (opcional, ex.: wlan0 / ap0)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 3. Tela e Áudio
        SettingsSectionCard("3. Tela e Áudio") {
            Text("Taxa de quadros (FPS)", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60).forEach { fps ->
                    FilterChip(
                        selected = settings.displayFps == fps,
                        onClick = { sessionManager.updateSettings(settings.copy(displayFps = fps)) },
                        label = { Text("$fps FPS") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Escala / Densidade", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(75, 85, 100, 115, 125).forEach { scale ->
                    FilterChip(
                        selected = settings.displayScalePercent == scale,
                        onClick = { sessionManager.updateSettings(settings.copy(displayScalePercent = scale)) },
                        label = { Text("$scale%") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            SwitchRow(
                title = "Modo central fraca (teto 75%, buffer estável)",
                checked = settings.weakDeviceMode,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(weakDeviceMode = it)) },
            )
            SwitchRow(
                title = "Foco de áudio Android",
                checked = settings.audioFocusEnabled,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(audioFocusEnabled = it)) },
            )
            SwitchRow(
                title = "Buffer de música sem fio",
                checked = settings.mainBufferedAudioEnabled,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(mainBufferedAudioEnabled = it)) },
            )
            SwitchRow(
                title = "Microfone (Siri / chamadas)",
                checked = settings.microphoneEnabled,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(microphoneEnabled = it)) },
            )
            SwitchRow(
                title = "Opus no microfone",
                checked = settings.microphoneOpusEnabled,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(microphoneOpusEnabled = it)) },
            )
            SwitchRow(
                title = "Suspender áudio Bluetooth do carro durante sessão",
                checked = settings.suspendCarBluetooth,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(suspendCarBluetooth = it)) },
            )
        }

        // 4. Cluster e Volante BYD (gated strictly by BydGenerationProfile)
        SettingsSectionCard("4. Cluster e Volante BYD") {
            Text(
                text = "Perfil ativo: ${profile.generation.name} (${profile.source.name})",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Rota de cluster (somente rotas compatíveis)", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                allowedRoutes.forEach { route ->
                    FilterChip(
                        selected = settings.selectedClusterRoute == route,
                        onClick = { sessionManager.updateSettings(settings.copy(selectedClusterRoute = route)) },
                        label = { Text(routeLabel(route)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (profile.supports(BydCapability.PROJECTION_SHAPE_SWITCH)) {
                Text("Formato da projeção (DiLink 3.0)", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClusterProjectionShape.entries.forEach { shape ->
                        FilterChip(
                            selected = settings.clusterProjectionShape == shape,
                            onClick = {
                                sessionManager.updateSettings(settings.copy(clusterProjectionShape = shape))
                            },
                            label = { Text(shape.label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Text(
                    text = "Sequência AutoContainer segura com intervalo mínimo >= ${profile.autoContainerMinStepDelayMs} ms.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (profile.generation == BydGeneration.DILINK_3) {
                Text(
                    text = "Rotas DiLink 4 / Platform 21 / DiLink 5 ficam ocultas automaticamente para proteger o cluster.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CarPlayColors.Success,
                )
            }

            SwitchRow(
                title = "Controles de chamada no volante",
                checked = settings.steeringWheelCallsEnabled,
                onCheckedChange = { sessionManager.updateSettings(settings.copy(steeringWheelCallsEnabled = it)) },
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
        border = BorderStroke(1.dp, CarPlayColors.Border),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun mfiLabel(backend: MfiBackend): String = when (backend) {
    MfiBackend.LOCAL_DOCUMENT_FILES -> "Local (.p7b/.pk8)"
    MfiBackend.USB_CH341 -> "USB/CH341"
    MfiBackend.LINUX_I2C -> "/dev/i2c-N"
    MfiBackend.REMOTE_HTTP -> "Remote MFi"
}

private fun routeLabel(route: BydClusterRoute): String = when (route) {
    BydClusterRoute.NONE -> "Desativado"
    BydClusterRoute.DILINK3_AUTOCONTAINER -> "DiLink 3 AutoContainer"
    BydClusterRoute.DILINK3_AMAP_SIMPLE_NAVI -> "DiLink 3 AMap Simples"
    BydClusterRoute.DILINK4_XDJA_ADB -> "DiLink 4 XDJA ADB"
    BydClusterRoute.PLATFORM21_ADB -> "Platform 21 ADB"
    BydClusterRoute.DILINK5_FISSION -> "DiLink 5 Fission"
    BydClusterRoute.DILINK5_STANDALONE_HUD -> "DiLink 5.1 HUD Direto"
}
