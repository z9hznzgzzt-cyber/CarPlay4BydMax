package com.bydmax.carplay.ui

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
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.HealthWarning
import com.bydmax.carplay.session.NowPlayingSnapshot
import com.bydmax.carplay.session.SessionSnapshot
import com.bydmax.carplay.session.SessionState
import com.bydmax.carplay.session.TurnSnapshot
import com.shilapi.xcertplay.airplay.AirPlayContact

/**
 * Fullscreen automotive launcher activity for CarPlay4BydMax.
 * Written from scratch in Kotlin + Jetpack Compose (GPL-3.0).
 */
class CarPlayMainActivity : ComponentActivity() {
    private lateinit var sessionManager: CarPlaySessionManager
    private var showSettings by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = CarPlaySessionManager.getInstance(this)
        showSettings = intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true
        applyFullscreen()

        setContent {
            CarPlayTheme {
                val session by sessionManager.session.collectAsState()
                val warnings by sessionManager.warnings.collectAsState()
                val turn by sessionManager.turn.collectAsState()
                val nowPlaying by sessionManager.nowPlaying.collectAsState()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CarPlayColors.Background,
                ) {
                    if (showSettings) {
                        CarPlaySettingsScreen(
                            sessionManager = sessionManager,
                            onBack = { showSettings = false },
                        )
                    } else if (session.state == SessionState.CONNECTED) {
                        ConnectedCarPlayView(
                            session = session,
                            sessionManager = sessionManager,
                            onOpenSettings = { showSettings = true },
                            onDisconnect = { sessionManager.disconnect() },
                        )
                    } else {
                        DisconnectedDashboard(
                            session = session,
                            warnings = warnings,
                            turn = turn,
                            nowPlaying = nowPlaying,
                            generationLabel = sessionManager.profile.generation.name,
                            detectionSource = sessionManager.profile.source.name,
                            allowedRouteCount = sessionManager.profile.allowedRoutes.size,
                            onConnect = { sessionManager.connect() },
                            onDisconnect = { sessionManager.disconnect() },
                            onOpenSettings = { showSettings = true },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
            showSettings = true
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

        // Slim high-contrast floating bar for safe quick access while driving.
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .background(CarPlayColors.Surface.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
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
                Text("Configurações")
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
private fun DisconnectedDashboard(
    session: SessionSnapshot,
    warnings: List<HealthWarning>,
    turn: TurnSnapshot,
    nowPlaying: NowPlayingSnapshot,
    generationLabel: String,
    detectionSource: String,
    allowedRouteCount: Int,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("CarPlay4BydMax", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Standalone • Transporte: ${session.transport.label}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = CarPlayColors.SurfaceElevated),
                border = BorderStroke(1.dp, statusColor),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = session.state.name,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    color = statusColor,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        // HealthWarning banner(s)
        warnings.forEach { warning ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CarPlayColors.Warning.copy(alpha = 0.16f)),
                border = BorderStroke(1.dp, CarPlayColors.Warning),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = warning.code.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = CarPlayColors.Warning,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(text = warning.message, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        // Session status + BYD profile card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
            border = BorderStroke(1.dp, CarPlayColors.Border),
            shape = RoundedCornerShape(14.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Status da sessão", style = MaterialTheme.typography.titleMedium)
                Text(session.statusDetail, style = MaterialTheme.typography.bodyLarge)
                if (!session.errorMessage.isNullOrBlank()) {
                    Text(
                        text = session.errorMessage,
                        color = CarPlayColors.Danger,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Geração BYD detectada: $generationLabel ($detectionSource) • Rotas permitidas: $allowedRouteCount",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (session.phoneName.isNotBlank()) {
                    Text("iPhone: ${session.phoneName}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Primary automotive actions (>= 56dp height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Button(
                onClick = if (busy) onDisconnect else onConnect,
                modifier = Modifier.weight(1f).height(58.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (busy) CarPlayColors.Danger else CarPlayColors.Primary,
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = if (busy) "Desconectar" else "Conectar",
                    color = if (busy) Color.White else CarPlayColors.OnPrimary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f).height(58.dp),
                border = BorderStroke(1.5.dp, CarPlayColors.Primary),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "Configurações",
                    color = CarPlayColors.Primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        if (turn.active || nowPlaying.title.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CarPlayColors.Surface),
                border = BorderStroke(1.dp, CarPlayColors.Border),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (turn.active) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Navegação", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${turn.nextRoad} (${turn.distanceMeters} m)",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    if (turn.active && nowPlaying.title.isNotBlank()) {
                        Spacer(Modifier.width(16.dp))
                    }
                    if (nowPlaying.title.isNotBlank()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tocando agora", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${nowPlaying.title} — ${nowPlaying.artist}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}
