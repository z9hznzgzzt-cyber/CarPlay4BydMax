package com.bydmax.carplay.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.DiagnosticReportExporter
import com.bydmax.carplay.session.PairedDeviceReader

/**
 * Short 100% offline connection guide and secret-free diagnostic exporter (GPL-3.0).
 */
@Composable
fun CarPlayGuideScreen(
    sessionManager: CarPlaySessionManager,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings by sessionManager.settings.collectAsState()
    val session by sessionManager.session.collectAsState()
    val warnings by sessionManager.warnings.collectAsState()
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var saveSucceeded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Guia de conexão", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Voltar")
            }
        }

        GuideStepCard(
            title = "1. Pareamento Bluetooth",
            body = "Pareie o iPhone nas configurações Bluetooth da central BYD. Depois selecione o aparelho no card principal do CarPlay4BydMax.",
        )
        GuideStepCard(
            title = "2. USB (Cabo)",
            body = "Use cabo de dados na porta USB principal, selecione USB (Cabo) em Configuração e toque em Iniciar conexão. A internet do carro permanece intacta.",
        )
        GuideStepCard(
            title = "3. Wi-Fi Direct",
            body = "Mantenha Wi-Fi e Bluetooth ligados na central e no iPhone. Selecione Wi-Fi Direct, escolha o iPhone pareado e toque em Iniciar conexão.",
        )
        GuideStepCard(
            title = "4. Hotspot do carro",
            body = "Ative o ponto de acesso (hotspot) da central, informe o Nome do Wi-Fi/SSID e a Senha em Configuração e conecte o iPhone à mesma rede.",
        )
        GuideStepCard(
            title = "5. Mesma LAN / Wi-Fi existente",
            body = "Conecte central e iPhone ao mesmo roteador/Wi-Fi. Informe o SSID e o IP/Host em Configuração para iniciar a sessão sem hotspot próprio.",
        )
        GuideStepCard(
            title = "Conflito rápido de Bluetooth / Wi-Fi",
            body = "Se não conectar: desligue e ligue o Wi-Fi/BT do iPhone, feche outros apps de projeção e evite usar dois aplicativos CarPlay simultâneos.",
        )

        Button(
            onClick = {
                val bonded = PairedDeviceReader.readBonded(context).devices
                val report = DiagnosticReportExporter.buildReport(
                    context = context,
                    profile = sessionManager.profile,
                    settings = settings,
                    session = session,
                    warnings = warnings,
                    pairedDevices = bonded,
                )
                DiagnosticReportExporter.save(context, report)
                    .onSuccess { path ->
                        saveSucceeded = true
                        savedMessage = "Diagnóstico salvo em: $path"
                    }
                    .onFailure { error ->
                        saveSucceeded = false
                        savedMessage = "Falha ao salvar diagnóstico: ${error.message}"
                    }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Salvar diagnóstico local", style = MaterialTheme.typography.titleMedium)
        }

        if (savedMessage != null) {
            Text(
                text = savedMessage!!,
                color = if (saveSucceeded) CarPlayColors.Success else CarPlayColors.Danger,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun GuideStepCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
        border = BorderStroke(1.dp, CarPlayColors.Border),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
