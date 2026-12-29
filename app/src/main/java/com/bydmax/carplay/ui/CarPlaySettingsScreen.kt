package com.bydmax.carplay.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.bydmax.carplay.mfi.MfiBackend
import com.bydmax.carplay.mfi.MfiConfig
import com.bydmax.carplay.mfi.MfiUriStore
import com.bydmax.carplay.mfi.MfiValidationResult
import com.bydmax.carplay.session.AppThemeMode
import com.bydmax.carplay.session.CarHotspotAutoEnabler
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.TransportMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SetupConnectionModes = listOf(
    TransportMode.CAR_HOTSPOT,
    TransportMode.WIFI_DIRECT,
    TransportMode.SAME_LAN,
    TransportMode.USB,
)

private val SetupMfiBackends = listOf(
    MfiBackend.LOCAL_DOCUMENT_FILES,
    MfiBackend.USB_CH341,
    MfiBackend.REMOTE_HTTP,
)

/**
 * Tela de Configurações (pós-setup) em 2 colunas alinhada ao `UI_SPEC.md` do BYD Max:
 * - Esquerda: Modo de conexão + Preferências (Aparência, Perguntar dispositivo, Iniciar ao abrir).
 * - Direita: Autenticação MFi + Atalho direto para todas as demais configurações no BYD Max.
 */
@Composable
fun CarPlaySettingsScreen(
    sessionManager: CarPlaySessionManager,
    onSavedAndContinue: () -> Unit = {},
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val current by sessionManager.settings.collectAsState()

    var transportMode by remember {
        mutableStateOf(
            if (current.transportMode in SetupConnectionModes) current.transportMode else TransportMode.CAR_HOTSPOT,
        )
    }
    var hotspotSsid by remember { mutableStateOf(current.hotspotSsid) }
    var hotspotPassphrase by remember { mutableStateOf(current.hotspotPassphrase) }
    var autoEnableHotspot by remember { mutableStateOf(current.autoEnableHotspot) }
    var adbStatusLabel by remember { mutableStateOf("Verificando…") }
    var hotspotActionFeedback by remember { mutableStateOf<String?>(null) }
    var hotspotActionBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var sameLanHost by remember { mutableStateOf(current.sameLanHost) }

    LaunchedEffect(transportMode) {
        if (transportMode == TransportMode.CAR_HOTSPOT) {
            val access = withContext(Dispatchers.IO) {
                CarHotspotAutoEnabler.checkAdbAccess(context, mayAsk = false)
            }
            adbStatusLabel = CarHotspotAutoEnabler.formatAdbAccessLabel(access)
        }
    }
    var askWhichDevice by remember { mutableStateOf(current.askWhichDevice) }
    var autoConnectOnOpen by remember { mutableStateOf(current.autoConnectOnOpen) }
    var themeMode by remember { mutableStateOf(current.themeMode) }

    val initialMfi = remember { MfiUriStore.loadConfig(context) }
    var mfiBackend by remember {
        mutableStateOf(
            if (initialMfi.backend in SetupMfiBackends) initialMfi.backend else MfiBackend.LOCAL_DOCUMENT_FILES,
        )
    }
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
    var remoteUrl by remember { mutableStateOf((initialMfi as? MfiConfig.RemoteHttp)?.serverUrl.orEmpty()) }
    var remoteToken by remember { mutableStateOf(current.remoteMfiToken) }
    var mfiFeedback by remember { mutableStateOf<String?>(null) }
    var mfiOk by remember { mutableStateOf<Boolean?>(null) }
    var bydMaxFeedback by remember { mutableStateOf<String?>(null) }
    var builtInPickerTarget by remember { mutableStateOf<String?>(null) }
    var storagePermGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val hasSystemFilePicker = remember(context) { FilePickerHelper.hasRealDocumentPicker(context) }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        storagePermGranted = granted
    }

    val certPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            certUri = uri.toString()
            mfiFeedback = null
        }
    }
    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            keyUri = uri.toString()
            mfiFeedback = null
        }
    }

    val openCertPicker = {
        if (hasSystemFilePicker) certPicker.launch(arrayOf("*/*"))
        else builtInPickerTarget = "p7b"
    }
    val openKeyPicker = {
        if (hasSystemFilePicker) keyPicker.launch(arrayOf("*/*"))
        else builtInPickerTarget = "pk8"
    }

    CarPlaySettingsContent(
        generationBadge = formatGenerationBadge(sessionManager.profile.generation.name),
        transportMode = transportMode,
        onTransportModeChange = { transportMode = it },
        hotspotSsid = hotspotSsid,
        onHotspotSsidChange = { hotspotSsid = it },
        hotspotPassphrase = hotspotPassphrase,
        onHotspotPassphraseChange = { hotspotPassphrase = it },
        autoEnableHotspot = autoEnableHotspot,
        onAutoEnableHotspotChange = { enabled ->
            autoEnableHotspot = enabled
            sessionManager.updateSettings(current.copy(autoEnableHotspot = enabled))
        },
        adbStatusLabel = adbStatusLabel,
        hotspotActionFeedback = hotspotActionFeedback,
        hotspotActionBusy = hotspotActionBusy,
        onAuthorizeAdb = {
            if (!hotspotActionBusy) {
                hotspotActionBusy = true
                hotspotActionFeedback = "Aguardando aprovação na tela da central..."
                scope.launch {
                    val access = withContext(Dispatchers.IO) {
                        CarHotspotAutoEnabler.checkAdbAccess(context, mayAsk = true)
                    }
                    adbStatusLabel = CarHotspotAutoEnabler.formatAdbAccessLabel(access)
                    hotspotActionFeedback = if (access == com.shilapi.xcertplay.adb.LocalAdb.Access.READY) {
                        "Acesso local autorizado."
                    } else {
                        adbStatusLabel
                    }
                    hotspotActionBusy = false
                }
            }
        },
        onEnableHotspotNow = {
            if (!hotspotActionBusy) {
                hotspotActionBusy = true
                hotspotActionFeedback = "Ativando Ponto de Acesso..."
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        CarHotspotAutoEnabler.ensureEnabledIfNeeded(context)
                    }
                    hotspotActionFeedback = result.userMessage
                    val access = withContext(Dispatchers.IO) {
                        CarHotspotAutoEnabler.checkAdbAccess(context, mayAsk = false)
                    }
                    adbStatusLabel = CarHotspotAutoEnabler.formatAdbAccessLabel(access)
                    hotspotActionBusy = false
                }
            }
        },
        sameLanHost = sameLanHost,
        onSameLanHostChange = { sameLanHost = it },
        askWhichDevice = askWhichDevice,
        onAskWhichDeviceChange = { askWhichDevice = it },
        autoConnectOnOpen = autoConnectOnOpen,
        onAutoConnectOnOpenChange = { autoConnectOnOpen = it },
        themeMode = themeMode,
        onThemeModeChange = { mode ->
            themeMode = mode
            sessionManager.updateSettings(current.copy(themeMode = mode))
        },
        mfiBackend = mfiBackend,
        onMfiBackendChange = { backend ->
            mfiBackend = backend
            mfiFeedback = null
            mfiOk = null
        },
        certUri = certUri,
        keyUri = keyUri,
        onOpenCertPicker = openCertPicker,
        onOpenKeyPicker = openKeyPicker,
        ch341Vid = ch341Vid,
        onCh341VidChange = { ch341Vid = it },
        ch341Pid = ch341Pid,
        onCh341PidChange = { ch341Pid = it },
        remoteUrl = remoteUrl,
        onRemoteUrlChange = { remoteUrl = it },
        remoteToken = remoteToken,
        onRemoteTokenChange = { remoteToken = it },
        mfiFeedback = mfiFeedback,
        mfiOk = mfiOk,
        bydMaxFeedback = bydMaxFeedback,
        onOpenBydMaxSettings = {
            val opened = BydMaxNavigationHelper.openBydMaxCarPlaySettings(context)
            bydMaxFeedback = if (opened) null else "BYD Max não encontrado nesta central."
        },
        onBack = onBack,
        onSave = {
            val candidate = when (mfiBackend) {
                MfiBackend.LOCAL_DOCUMENT_FILES -> MfiConfig.LocalDocumentFiles(certUri, keyUri)
                MfiBackend.USB_CH341 -> MfiConfig.UsbCh341(
                    vendorId = ch341Vid.trim().toIntOrNull(16) ?: 0,
                    productId = ch341Pid.trim().toIntOrNull(16) ?: 0,
                )
                MfiBackend.REMOTE_HTTP -> MfiConfig.RemoteHttp(remoteUrl.trim(), remoteToken.ifEmpty { null })
                MfiBackend.LINUX_I2C -> MfiConfig.LinuxI2c()
            }
            when (val result = candidate.validate()) {
                is MfiValidationResult.Valid -> {
                    when (candidate) {
                        is MfiConfig.LocalDocumentFiles ->
                            MfiUriStore.saveLocalDocuments(context, Uri.parse(certUri), Uri.parse(keyUri))
                        is MfiConfig.UsbCh341 ->
                            MfiUriStore.saveUsbCh341(context, candidate.vendorId, candidate.productId)
                        is MfiConfig.RemoteHttp ->
                            MfiUriStore.saveRemoteServerUrl(context, candidate.serverUrl)
                        is MfiConfig.LinuxI2c -> Unit
                    }
                    mfiOk = true
                    mfiFeedback = null
                }
                is MfiValidationResult.Invalid -> {
                    mfiOk = false
                    mfiFeedback = result.reason
                }
            }
            val updated = current.copy(
                transportMode = transportMode,
                autoEnableHotspot = autoEnableHotspot,
                hotspotSsid = hotspotSsid.trim(),
                hotspotPassphrase = hotspotPassphrase,
                sameLanHost = sameLanHost.trim(),
                askWhichDevice = askWhichDevice,
                autoConnectOnOpen = autoConnectOnOpen,
                themeMode = themeMode,
                remoteMfiToken = remoteToken,
            )
            sessionManager.completeInitialSetup(updated)
            onSavedAndContinue()
        },
    )

    val target = builtInPickerTarget
    if (target != null) {
        LocalFilePickerDialog(
            title = if (target == "p7b") "Selecionar certificado (.p7b)" else "Selecionar chave (.pk8)",
            requiredExtension = target,
            permissionMissing = !storagePermGranted,
            onRequestPermission = {
                storagePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            },
            onFileSelected = { uri ->
                if (target == "p7b") certUri = uri.toString() else keyUri = uri.toString()
                mfiFeedback = null
                builtInPickerTarget = null
            },
            onDismiss = { builtInPickerTarget = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CarPlaySettingsContent(
    generationBadge: String,
    transportMode: TransportMode,
    onTransportModeChange: (TransportMode) -> Unit,
    hotspotSsid: String,
    onHotspotSsidChange: (String) -> Unit,
    hotspotPassphrase: String,
    onHotspotPassphraseChange: (String) -> Unit,
    autoEnableHotspot: Boolean = true,
    onAutoEnableHotspotChange: (Boolean) -> Unit = {},
    adbStatusLabel: String = "Acesso local pronto",
    hotspotActionFeedback: String? = null,
    hotspotActionBusy: Boolean = false,
    onAuthorizeAdb: () -> Unit = {},
    onEnableHotspotNow: () -> Unit = {},
    sameLanHost: String,
    onSameLanHostChange: (String) -> Unit,
    askWhichDevice: Boolean,
    onAskWhichDeviceChange: (Boolean) -> Unit,
    autoConnectOnOpen: Boolean,
    onAutoConnectOnOpenChange: (Boolean) -> Unit,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    mfiBackend: MfiBackend,
    onMfiBackendChange: (MfiBackend) -> Unit,
    certUri: String,
    keyUri: String,
    onOpenCertPicker: () -> Unit,
    onOpenKeyPicker: () -> Unit,
    ch341Vid: String,
    onCh341VidChange: (String) -> Unit,
    ch341Pid: String,
    onCh341PidChange: (String) -> Unit,
    remoteUrl: String,
    onRemoteUrlChange: (String) -> Unit,
    remoteToken: String,
    onRemoteTokenChange: (String) -> Unit,
    mfiFeedback: String?,
    mfiOk: Boolean?,
    bydMaxFeedback: String?,
    onOpenBydMaxSettings: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CarPlayColors.Background)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CarPlayTopHeader(
            title = "Configuração",
            onBack = onBack,
            trailingBadge = {
                CarPlayStatusPill(
                    text = generationBadge,
                    accentColor = CarPlayColors.TextSecondary,
                )
            },
        )

        // Layout em 2 colunas aproveitando a tela 12,8" (1280×720 dp) sem scroll excessivo
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // COLUNA ESQUERDA: Conexão + Preferências
            Column(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SetupSectionCard("Modo de conexão") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SetupConnectionModes.forEach { mode ->
                            FilterChip(
                                selected = transportMode == mode,
                                onClick = { onTransportModeChange(mode) },
                                label = { Text(mode.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                                colors = carPlayFilterChipColors(),
                                modifier = Modifier.heightIn(min = 50.dp),
                            )
                        }
                    }
                    if (transportMode == TransportMode.CAR_HOTSPOT) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = hotspotSsid,
                                onValueChange = onHotspotSsidChange,
                                label = { Text("Nome do Wi-Fi / SSID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = hotspotPassphrase,
                                onValueChange = onHotspotPassphraseChange,
                                label = { Text("Senha") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(CarPlayColors.Border),
                        )
                        OnboardingToggleRow(
                            title = "Ligar Ponto de Acesso automaticamente",
                            subtitle = "Ativa o Wi-Fi do carro via acesso local antes de conectar",
                            checked = autoEnableHotspot,
                            onCheckedChange = onAutoEnableHotspotChange,
                        )
                        Text(
                            text = "Status: $adbStatusLabel",
                            color = CarPlayColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onAuthorizeAdb,
                                enabled = !hotspotActionBusy,
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CarPlayColors.Border),
                            ) {
                                Text(
                                    text = "Autorizar acesso",
                                    color = CarPlayColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            OutlinedButton(
                                onClick = onEnableHotspotNow,
                                enabled = !hotspotActionBusy,
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CarPlayColors.Primary.copy(alpha = 0.6f)),
                            ) {
                                Text(
                                    text = "Ativar agora",
                                    color = CarPlayColors.Primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (!hotspotActionFeedback.isNullOrBlank()) {
                            Text(
                                text = hotspotActionFeedback,
                                color = CarPlayColors.TextSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else if (transportMode == TransportMode.SAME_LAN) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = hotspotSsid,
                                onValueChange = onHotspotSsidChange,
                                label = { Text("Nome do Wi-Fi / SSID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = sameLanHost,
                                onValueChange = onSameLanHostChange,
                                label = { Text("IP / Host") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                SetupSectionCard("Preferências") {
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
                        subtitle = "Exibe a lista de iPhones antes de conectar",
                        checked = askWhichDevice,
                        onCheckedChange = onAskWhichDeviceChange,
                    )
                    OnboardingToggleRow(
                        title = "Iniciar automaticamente ao abrir o app",
                        subtitle = if (askWhichDevice) {
                            "Pergunta qual iPhone usar e já inicia a conexão"
                        } else {
                            "Conecta automaticamente ao abrir o aplicativo"
                        },
                        checked = autoConnectOnOpen,
                        onCheckedChange = onAutoConnectOnOpenChange,
                    )
                }
            }

            // COLUNA DIREITA: Autenticação MFi + Atalho para outras configurações no BYD Max
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SetupSectionCard("Autenticação MFi") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SetupMfiBackends.forEach { backend ->
                            FilterChip(
                                selected = mfiBackend == backend,
                                onClick = { onMfiBackendChange(backend) },
                                label = {
                                    Text(
                                        when (backend) {
                                            MfiBackend.LOCAL_DOCUMENT_FILES -> "Local (.p7b/.pk8)"
                                            MfiBackend.USB_CH341 -> "USB CH341"
                                            else -> "Remoto"
                                        },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                                colors = carPlayFilterChipColors(),
                                modifier = Modifier.heightIn(min = 50.dp),
                            )
                        }
                    }
                    when (mfiBackend) {
                        MfiBackend.LOCAL_DOCUMENT_FILES -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = onOpenCertPicker,
                                    modifier = Modifier.weight(1f).height(56.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CarPlayColors.Border),
                                ) {
                                    Text(
                                        if (certUri.isBlank()) "Selecionar .p7b" else "Trocar .p7b",
                                        color = CarPlayColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenKeyPicker,
                                    modifier = Modifier.weight(1f).height(56.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CarPlayColors.Border),
                                ) {
                                    Text(
                                        if (keyUri.isBlank()) "Selecionar .pk8" else "Trocar .pk8",
                                        color = CarPlayColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            if (certUri.isNotBlank() || keyUri.isNotBlank()) {
                                Text(
                                    text = "Certificado: ${if (certUri.isBlank()) "—" else FilePickerHelper.displayNameFromUri(certUri)}  ·  " +
                                        "Chave: ${if (keyUri.isBlank()) "—" else FilePickerHelper.displayNameFromUri(keyUri)}",
                                    color = CarPlayColors.TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }

                        MfiBackend.USB_CH341 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = ch341Vid,
                                    onValueChange = onCh341VidChange,
                                    label = { Text("VID (hex)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = ch341Pid,
                                    onValueChange = onCh341PidChange,
                                    label = { Text("PID (hex)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        MfiBackend.REMOTE_HTTP -> {
                            OutlinedTextField(
                                value = remoteUrl,
                                onValueChange = onRemoteUrlChange,
                                label = { Text("Endereço do servidor MFi") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = remoteToken,
                                onValueChange = onRemoteTokenChange,
                                label = { Text("Token de acesso (opcional)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        MfiBackend.LINUX_I2C -> Unit
                    }
                    if (mfiFeedback != null) {
                        Text(
                            text = mfiFeedback,
                            color = if (mfiOk == true) CarPlayColors.Success else CarPlayColors.Danger,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                // Card de atalho para todas as outras configurações no BYD Max
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                    border = BorderStroke(1.dp, CarPlayColors.Info.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Outras configurações no BYD Max",
                            color = CarPlayColors.TextPrimary,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Tamanho de ícones (mm), resolução, FPS, tema dia/noite, áudio, volante e integração com o painel.",
                            color = CarPlayColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        OutlinedButton(
                            onClick = onOpenBydMaxSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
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

        // Botão primário verde com alto contraste garantido
        Button(
            onClick = onSave,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CarPlayColors.Primary,
                contentColor = CarPlayColors.OnPrimary,
            ),
        ) {
            Text(
                text = "Salvar alterações",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun SetupSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
        border = BorderStroke(1.dp, CarPlayColors.Border),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                color = CarPlayColors.TextPrimary,
                style = MaterialTheme.typography.titleLarge,
            )
            content()
        }
    }
}

@Preview(
    name = "Configuração (12.8 Dark)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Preview(
    name = "Configuração (12.8 Light)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
    showBackground = true,
)
@Composable
private fun CarPlaySettingsScreenPreview() {
    CarPlayTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = CarPlayColors.Background) {
            CarPlaySettingsContent(
                generationBadge = "DiLink 3.0 · Android 10",
                transportMode = TransportMode.CAR_HOTSPOT,
                onTransportModeChange = {},
                hotspotSsid = "BYD-SongPro",
                onHotspotSsidChange = {},
                hotspotPassphrase = "********",
                onHotspotPassphraseChange = {},
                sameLanHost = "",
                onSameLanHostChange = {},
                askWhichDevice = true,
                onAskWhichDeviceChange = {},
                autoConnectOnOpen = true,
                onAutoConnectOnOpenChange = {},
                themeMode = AppThemeMode.AUTO,
                onThemeModeChange = {},
                mfiBackend = MfiBackend.LOCAL_DOCUMENT_FILES,
                onMfiBackendChange = {},
                certUri = "content://com.bydmax.carplay/cert.p7b",
                keyUri = "content://com.bydmax.carplay/key.pk8",
                onOpenCertPicker = {},
                onOpenKeyPicker = {},
                ch341Vid = "1a86",
                onCh341VidChange = {},
                ch341Pid = "5512",
                onCh341PidChange = {},
                remoteUrl = "",
                onRemoteUrlChange = {},
                remoteToken = "",
                onRemoteTokenChange = {},
                mfiFeedback = null,
                mfiOk = null,
                bydMaxFeedback = null,
                onOpenBydMaxSettings = {},
                onBack = {},
                onSave = {},
            )
        }
    }
}
