package com.bydmax.carplay.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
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
import com.bydmax.carplay.mfi.MfiBackend
import com.bydmax.carplay.mfi.MfiConfig
import com.bydmax.carplay.mfi.MfiUriStore
import com.bydmax.carplay.mfi.MfiValidationResult
import com.bydmax.carplay.session.AppThemeMode
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.TransportMode

private val SetupConnectionModes = listOf(
    TransportMode.USB,
    TransportMode.WIFI_DIRECT,
    TransportMode.CAR_HOTSPOT,
    TransportMode.SAME_LAN,
)

private val SetupMfiBackends = listOf(
    MfiBackend.LOCAL_DOCUMENT_FILES,
    MfiBackend.USB_CH341,
    MfiBackend.REMOTE_HTTP,
)

/**
 * Lean initial setup / essential settings screen written from scratch in Jetpack Compose (GPL-3.0).
 * Advanced display, audio, cluster, and steering-wheel controls live in BYD Max (`com.bydmax.app`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CarPlaySettingsScreen(
    sessionManager: CarPlaySessionManager,
    isInitialSetup: Boolean = false,
    onSavedAndContinue: () -> Unit = {},
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val current by sessionManager.settings.collectAsState()

    var transportMode by remember {
        mutableStateOf(
            if (current.transportMode in SetupConnectionModes) current.transportMode else TransportMode.USB,
        )
    }
    var hotspotSsid by remember { mutableStateOf(current.hotspotSsid) }
    var hotspotPassphrase by remember { mutableStateOf(current.hotspotPassphrase) }
    var sameLanHost by remember { mutableStateOf(current.sameLanHost) }
    var askWhichDevice by remember { mutableStateOf(current.askWhichDevice) }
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
    var builtInPickerTarget by remember { mutableStateOf<String?>(null) } // "p7b" or "pk8"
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isInitialSetup) "Configuração inicial" else "Configuração",
                style = MaterialTheme.typography.headlineMedium,
            )
            if (!isInitialSetup) {
                OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Voltar")
                }
            }
        }

        // Read-only detected BYD generation badge
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CarPlayColors.SurfaceElevated),
            border = BorderStroke(1.dp, CarPlayColors.Border),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Sistema detectado (automático)", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = formatGenerationBadge(sessionManager.profile.generation.name),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        // Modo de conexão (4 opções claras)
        SetupSectionCard("Modo de conexão") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SetupConnectionModes.forEach { mode ->
                    FilterChip(
                        selected = transportMode == mode,
                        onClick = { transportMode = mode },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            if (transportMode == TransportMode.CAR_HOTSPOT) {
                OutlinedTextField(
                    value = hotspotSsid,
                    onValueChange = { hotspotSsid = it },
                    label = { Text("Nome do Wi-Fi / SSID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = hotspotPassphrase,
                    onValueChange = { hotspotPassphrase = it },
                    label = { Text("Senha") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (transportMode == TransportMode.SAME_LAN) {
                OutlinedTextField(
                    value = hotspotSsid,
                    onValueChange = { hotspotSsid = it },
                    label = { Text("Nome do Wi-Fi / SSID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = sameLanHost,
                    onValueChange = { sameLanHost = it },
                    label = { Text("IP/Host") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Dispositivos pareados
        SetupSectionCard("Dispositivos pareados") {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Perguntar qual dispositivo conectar",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
                Switch(checked = askWhichDevice, onCheckedChange = { askWhichDevice = it })
            }
        }

        // Aparência
        SetupSectionCard("Aparência") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = {
                            themeMode = mode
                            sessionManager.updateSettings(current.copy(themeMode = mode))
                        },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        // Autenticação MFi essencial
        SetupSectionCard("Autenticação MFi") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SetupMfiBackends.forEach { backend ->
                    FilterChip(
                        selected = mfiBackend == backend,
                        onClick = {
                            mfiBackend = backend
                            mfiFeedback = null
                            mfiOk = null
                        },
                        label = {
                            Text(
                                when (backend) {
                                    MfiBackend.LOCAL_DOCUMENT_FILES -> "Local (.p7b/.pk8)"
                                    MfiBackend.USB_CH341 -> "CH341 (1a86:5512)"
                                    else -> "Remote MFi"
                                },
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            when (mfiBackend) {
                MfiBackend.LOCAL_DOCUMENT_FILES -> {
                    Text(
                        "Apenas as URIs persistentes são salvas (nenhuma chave em SharedPreferences).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = openCertPicker,
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        ) {
                            Text(if (certUri.isBlank()) "Selecionar .p7b" else "Trocar .p7b")
                        }
                        OutlinedButton(
                            onClick = openKeyPicker,
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        ) {
                            Text(if (keyUri.isBlank()) "Selecionar .pk8" else "Trocar .pk8")
                        }
                    }
                    if (certUri.isNotBlank() || keyUri.isNotBlank()) {
                        Text(
                            text = "Cert: ${if (certUri.isBlank()) "—" else FilePickerHelper.displayNameFromUri(certUri)}\n" +
                                "Chave: ${if (keyUri.isBlank()) "—" else FilePickerHelper.displayNameFromUri(keyUri)}",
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

                MfiBackend.LINUX_I2C -> Unit
            }
            if (mfiFeedback != null) {
                Text(
                    text = mfiFeedback!!,
                    color = if (mfiOk == true) CarPlayColors.Success else CarPlayColors.Danger,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // Discreet delegation note
        Text(
            text = "Ajustes avançados de tela, áudio, cluster e volante ficam no BYD Max.",
            style = MaterialTheme.typography.bodyMedium,
        )

        // Primary save action
        Button(
            onClick = {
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
                        // Allow completing initial setup cleanly while surfacing the MFi notice.
                        mfiOk = false
                        mfiFeedback = result.reason
                    }
                }
                val updated = current.copy(
                    transportMode = transportMode,
                    hotspotSsid = hotspotSsid.trim(),
                    hotspotPassphrase = hotspotPassphrase,
                    sameLanHost = sameLanHost.trim(),
                    askWhichDevice = askWhichDevice,
                    themeMode = themeMode,
                    remoteMfiToken = remoteToken,
                )
                sessionManager.completeInitialSetup(updated)
                onSavedAndContinue()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text("Salvar e continuar", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
    }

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

@Composable
private fun SetupSectionCard(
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
