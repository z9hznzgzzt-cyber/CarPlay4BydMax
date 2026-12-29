package com.bydmax.carplay.ui

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.DiagnosticReportExporter
import com.bydmax.carplay.session.PairedDeviceReader

private val GuideSteps = listOf(
    "1. Pareamento Bluetooth" to "Pareie o iPhone nas configurações Bluetooth da central BYD e selecione o aparelho na tela principal.",
    "2. Hotspot do carro" to "Ative o ponto de acesso (hotspot) da central, informe SSID e senha em Configuração e conecte o iPhone à mesma rede.",
    "3. Wi-Fi Direct" to "Mantenha Wi-Fi e Bluetooth ligados na central e no iPhone, selecione Wi-Fi Direct e toque em Iniciar conexão.",
    "4. Mesma rede (Wi-Fi)" to "Conecte central e iPhone ao mesmo roteador e informe o SSID e o IP/Host em Configuração.",
    "5. USB (Cabo)" to "Use cabo de dados na porta USB principal, escolha USB (Cabo) e toque em Iniciar conexão.",
    "Conflito de Bluetooth / Wi-Fi" to "Se não conectar, desligue e ligue o Wi-Fi/BT do iPhone e evite usar dois apps CarPlay ao mesmo tempo.",
)

/**
 * Guia de conexão 100% offline alinhado ao `UI_SPEC.md` do BYD Max (GPL-3.0).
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

    CarPlayGuideContent(
        savedMessage = savedMessage,
        saveSucceeded = saveSucceeded,
        onBack = onBack,
        onSaveDiagnostic = {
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
    )
}

@Composable
internal fun CarPlayGuideContent(
    savedMessage: String?,
    saveSucceeded: Boolean,
    onBack: () -> Unit,
    onSaveDiagnostic: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CarPlayColors.Background)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CarPlayTopHeader(
            title = "Guia de conexão",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GuideSteps.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    pair.forEach { (title, body) ->
                        GuideStepCard(
                            title = title,
                            body = body,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (savedMessage != null) {
            Text(
                text = savedMessage,
                color = if (saveSucceeded) CarPlayColors.Success else CarPlayColors.Danger,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Button(
            onClick = onSaveDiagnostic,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CarPlayColors.Primary,
                contentColor = CarPlayColors.OnPrimary,
            ),
        ) {
            Text(
                text = "Salvar diagnóstico local",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun GuideStepCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
        border = BorderStroke(1.dp, CarPlayColors.Border),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                color = CarPlayColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = body,
                color = CarPlayColors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Preview(
    name = "Guia (12.8 Dark)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Preview(
    name = "Guia (12.8 Light)",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
    showBackground = true,
)
@Composable
private fun CarPlayGuideScreenPreview() {
    CarPlayTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = CarPlayColors.Background) {
            CarPlayGuideContent(
                savedMessage = null,
                saveSucceeded = false,
                onBack = {},
                onSaveDiagnostic = {},
            )
        }
    }
}
