package com.bydmax.carplay.session

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.Log
import android.view.Surface
import java.io.ByteArrayOutputStream
import com.bydmax.carplay.byd.BydClusterRoute
import com.bydmax.carplay.byd.BydClusterRouteManager
import com.bydmax.carplay.byd.BydDiLink3ClusterDriver
import com.bydmax.carplay.byd.BydGeneration
import com.bydmax.carplay.byd.BydGenerationProfile
import com.bydmax.carplay.byd.BydSteeringWheelBridge
import com.bydmax.carplay.mfi.MfiBackend
import com.bydmax.carplay.mfi.MfiConfig
import com.bydmax.carplay.mfi.MfiUriStore
import com.bydmax.carplay.mfi.MfiValidationResult
import com.bydmax.carplay.mfi.RuntimeMfiProvider
import com.shilapi.xcertplay.WeakDeviceProfile
import com.shilapi.xcertplay.airplay.AirPlayConfig
import com.shilapi.xcertplay.airplay.AirPlayContact
import com.shilapi.xcertplay.airplay.AirPlayDeviceInfo
import com.shilapi.xcertplay.airplay.AirPlayDisplayConfig
import com.shilapi.xcertplay.airplay.AirPlayIcon
import com.shilapi.xcertplay.airplay.AirPlayIdentity
import com.shilapi.xcertplay.airplay.AirPlaySession
import com.shilapi.xcertplay.airplay.AirPlaySessionListener
import com.shilapi.xcertplay.airplay.CarPlayMediaEngine
import com.shilapi.xcertplay.airplay.PairingStore
import com.shilapi.xcertplay.hud.BydNavigationOutputs
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.AndroidMediaSink
import com.shilapi.xcertplay.orchestration.CarPlayController
import com.shilapi.xcertplay.orchestration.CarPlayRuntimeConfig
import com.shilapi.xcertplay.orchestration.CarPlayStatus
import com.shilapi.xcertplay.orchestration.CarPlayTransport
import com.shilapi.xcertplay.orchestration.MfiTarget
import com.shilapi.xcertplay.orchestration.WirelessHotspotMode
import com.shilapi.xcertplay.transport.Iap2IdentificationConfig
import com.shilapi.xcertplay.transport.Iap2WirelessIdentification
import com.shilapi.xcertplay.transport.UsbDeviceId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Process-wide CarPlay session orchestrator connecting `:shared` ([CarPlayController]),
 * `com.bydmax.carplay.byd` generation-safe cluster routing, and `com.bydmax.carplay.mfi`.
 *
 * Completely standalone: works without `com.bydmax.app` installed and never executes
 * `pm uninstall` or `pm disable` on `com.byd.carplay.ui`.
 */
class CarPlaySessionManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "bydmax-carplay-session").apply { isDaemon = true }
    }
    private val sessionLock = Any()

    val profile: BydGenerationProfile = BydGenerationProfile.detect(appContext)
    val routeManager: BydClusterRouteManager = BydClusterRouteManager(profile)
    val steeringWheel: BydSteeringWheelBridge = BydSteeringWheelBridge(profile)

    private val _settings = MutableStateFlow(
        CarPlaySettingsStore.load(appContext, defaultRoute = profile.defaultRoute).let { loaded ->
            if (profile.isRouteAllowed(loaded.selectedClusterRoute)) loaded
            else loaded.copy(selectedClusterRoute = profile.defaultRoute)
        },
    )
    val settings: StateFlow<CarPlaySettings> = _settings.asStateFlow()

    private val _session = MutableStateFlow(
        SessionSnapshot(transport = _settings.value.transportMode),
    )
    val session: StateFlow<SessionSnapshot> = _session.asStateFlow()

    private val _turn = MutableStateFlow(TurnSnapshot())
    val turn: StateFlow<TurnSnapshot> = _turn.asStateFlow()

    private val _nowPlaying = MutableStateFlow(NowPlayingSnapshot())
    val nowPlaying: StateFlow<NowPlayingSnapshot> = _nowPlaying.asStateFlow()

    private val _warnings = MutableStateFlow<List<HealthWarning>>(emptyList())
    val warnings: StateFlow<List<HealthWarning>> = _warnings.asStateFlow()

    private val _clusterTarget = MutableStateFlow<ClusterTargetSpec?>(null)
    val clusterTarget: StateFlow<ClusterTargetSpec?> = _clusterTarget.asStateFlow()

    private val _hostUiRequestCount = MutableStateFlow(0L)
    val hostUiRequestCount: StateFlow<Long> = _hostUiRequestCount.asStateFlow()

    @Volatile private var controller: CarPlayController? = null
    @Volatile private var mediaSink: AndroidMediaSink? = null
    @Volatile private var mediaEngine: CarPlayMediaEngine? = null
    @Volatile private var activeSurface: Surface? = null
    @Volatile private var mainSurfaceWidth: Int = 1280
    @Volatile private var mainSurfaceHeight: Int = 720
    private val surfaceAttachments = AtomicLong(0L)
    @Volatile private var transientRemoteToken: String = ""

    private val identity: AirPlayIdentity by lazy { loadOrCreateIdentity() }
    private val pairings: PairingStore by lazy { loadPairingStore() }

    private val turnListener: (ClusterTurnGuidance?) -> Unit = { guidance ->
        _turn.value = if (guidance == null) {
            TurnSnapshot(active = false)
        } else {
            TurnSnapshot(
                active = true,
                maneuverCode = guidance.icon,
                roundaboutExit = guidance.roundaboutExit,
                currentRoad = "",
                nextRoad = guidance.road,
                distanceMeters = guidance.distanceMeters,
                etaEpochSeconds = guidance.arrivalEpochSeconds ?: -1L,
                remainingSeconds = guidance.remainingSeconds?.toInt() ?: -1,
                remainingMeters = guidance.remainingMeters?.toInt() ?: -1,
            )
        }
    }

    init {
        BydNavigationOutputs.setTurnOverlayListener(turnListener)
        checkPassiveStockConflict()
    }

    /** Updates non-secret settings and clamps cluster route to [profile]. */
    fun updateSettings(updated: CarPlaySettings) {
        val safeRoute = if (profile.isRouteAllowed(updated.selectedClusterRoute)) {
            updated.selectedClusterRoute
        } else {
            profile.defaultRoute
        }
        val normalized = updated.copy(selectedClusterRoute = safeRoute)
        transientRemoteToken = normalized.remoteMfiToken
        _settings.value = normalized
        CarPlaySettingsStore.save(appContext, normalized)
        if (_session.value.state == SessionState.IDLE) {
            _session.update { it.copy(transport = normalized.transportMode, updatedAtMs = System.currentTimeMillis()) }
        }
    }

    /** Saves initial setup settings and marks first-run onboarding as completed. */
    fun completeInitialSetup(updated: CarPlaySettings) {
        updateSettings(updated.copy(initialSetupCompleted = true))
    }

    /** Remembers the Bluetooth device chosen by the driver for quick wireless reconnect. */
    fun selectPairedDevice(device: PairedDevice) {
        updateSettings(
            _settings.value.copy(
                targetBtMac = device.mac.trim(),
                targetBtName = device.displayLabel.trim(),
            ),
        )
    }

    /** Applies a config update received over `ICarPlayBridgeV1.applyConfig`. */
    fun applyConfigFromIpc(updated: CarPlaySettings): Boolean {
        updateSettings(updated)
        return true
    }

    /** Attaches or detaches the main `displayId = 0` video surface. */
    fun attachMainSurface(surface: Surface?, width: Int, height: Int) {
        val previous = activeSurface
        activeSurface = surface
        if (width > 0) mainSurfaceWidth = width
        if (height > 0) mainSurfaceHeight = height
        val sink = mediaSink
        if (surface != null) {
            surfaceAttachments.incrementAndGet()
            sink?.setSurface(MAIN_SCREEN_TYPE, surface)
            Log.i(TAG, "Main surface attached ${width}x${height} sinkReady=${sink != null}")
        } else if (previous != null) {
            sink?.clearSurface(MAIN_SCREEN_TYPE, previous)
            Log.i(TAG, "Main surface detached")
        }
        _session.update {
            it.copy(
                mainDisplayActive = surface != null && it.state == SessionState.CONNECTED,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    /** Forwards touch contacts from `CarPlayMainActivity` to the active CarPlay controller. */
    fun sendTouch(contacts: List<AirPlayContact>): Boolean =
        controller?.sendTouch(contacts) ?: false

    /** Starts or reconnects the CarPlay session using the requested [transportMode]. */
    fun connect(transportMode: TransportMode = _settings.value.transportMode): Boolean {
        val effectiveTransport = transportMode
        if (_settings.value.transportMode != effectiveTransport) {
            updateSettings(_settings.value.copy(transportMode = effectiveTransport))
        }

        val mfiConfig = MfiUriStore.loadConfig(appContext, remoteBearerToken = transientRemoteToken.ifEmpty { null })
        val mfiValidation = mfiConfig.validate()
        if (mfiValidation is MfiValidationResult.Invalid) {
            addWarning(HealthWarningCode.MFI_MISSING, mfiValidation.reason)
            _session.value = SessionSnapshot(
                state = SessionState.ERROR,
                transport = effectiveTransport,
                statusDetail = "MFi não configurado",
                errorMessage = mfiValidation.reason,
            )
            return false
        }
        clearWarning(HealthWarningCode.MFI_MISSING)
        clearWarning(HealthWarningCode.MFI_FAILED)
        checkPassiveStockConflict()

        // Ensure foreground service runs to protect active session from background kill.
        startForegroundServiceSafe()

        worker.execute {
            startControllerLocked(effectiveTransport, mfiConfig)
        }
        return true
    }

    /** Cleanly disconnects the active CarPlay session without tearing down user settings. */
    fun disconnect(): Boolean {
        _session.update {
            it.copy(
                state = SessionState.IDLE,
                mainDisplayActive = false,
                clusterActive = false,
                statusDetail = "Desconectado",
                errorMessage = null,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
        worker.execute {
            stopControllerLocked(preserveClusterTarget = false)
            stopForegroundServiceSafe()
        }
        return true
    }

    /**
     * Releases CarPlay cleanly so BYD's stock CarPlay / cluster / Wi-Fi / BT stack can take over.
     * Never executes `pm uninstall` or `pm disable` on `com.byd.carplay.ui`.
     */
    fun prepareHandoverToStock(): Boolean {
        synchronized(sessionLock) {
            closeControllerUnsafe()
            releaseClusterTargetInternal()
            activeSurface = null
            _turn.value = TurnSnapshot(active = false)
            _nowPlaying.value = NowPlayingSnapshot()
            _session.value = SessionSnapshot(
                state = SessionState.IDLE,
                transport = _settings.value.transportMode,
                mainDisplayActive = false,
                clusterActive = false,
                statusDetail = "Pronto para retorno ao sistema original",
                errorMessage = null,
            )
        }
        stopForegroundServiceSafe()
        return true
    }

    /** Applies a cluster target request after enforcing [BydGenerationProfile] route isolation. */
    fun setClusterTarget(target: ClusterTargetSpec): Boolean {
        val route = target.requestedRoute ?: _settings.value.selectedClusterRoute
        if (!profile.isRouteAllowed(route)) {
            addWarning(
                HealthWarningCode.CLUSTER_UNAVAILABLE,
                "Rota de cluster $route bloqueada em ${profile.generation}",
            )
            return false
        }
        if (route == BydClusterRoute.NONE || (target.widthPx < 0 || target.heightPx < 0)) {
            return releaseClusterTarget()
        }
        clearWarning(HealthWarningCode.CLUSTER_UNAVAILABLE)
        _clusterTarget.value = target.copy(requestedRoute = route)
        _session.update {
            it.copy(clusterActive = true, updatedAtMs = System.currentTimeMillis())
        }
        if (route == BydClusterRoute.DILINK3_AUTOCONTAINER && target.displayId >= 0) {
            BydNavigationOutputs.setClusterMapShown(shown = true, mirrored = false)
        }
        return true
    }

    /** Releases the active cluster target and restores BYD stock view when applicable. */
    fun releaseClusterTarget(): Boolean {
        synchronized(sessionLock) {
            releaseClusterTargetInternal()
        }
        return true
    }

    /** Updates live Now Playing metadata (e.g. from iAP2/media listener), clamping artwork to <= 64 KB. */
    fun publishNowPlaying(snapshot: NowPlayingSnapshot) {
        _nowPlaying.value = snapshot.sanitized()
    }

    fun clearWarning(code: HealthWarningCode) {
        _warnings.update { list -> list.filterNot { it.code == code } }
    }

    fun addWarning(code: HealthWarningCode, message: String) {
        _warnings.update { list ->
            val filtered = list.filterNot { it.code == code }
            filtered + HealthWarning(code = code, message = message)
        }
    }

    private fun startControllerLocked(transportMode: TransportMode, mfiConfig: MfiConfig) {
        synchronized(sessionLock) {
            closeControllerUnsafe()
            _session.value = SessionSnapshot(
                state = SessionState.WAITING_AUTH,
                transport = transportMode,
                statusDetail = "Inicializando autenticação MFi...",
            )

            val runtimeConfig = buildRuntimeConfig(transportMode, mfiConfig)
            val currentSettings = _settings.value
            val airPlayConfig = buildAirPlayConfig(currentSettings)
            val sink = AndroidMediaSink(
                surface = activeSurface,
                videoWidth = airPlayConfig.main.widthPixels,
                videoHeight = airPlayConfig.main.heightPixels,
                audioFocusEnabled = currentSettings.audioFocusEnabled,
                context = appContext,
                mainVideoFrameRate = currentSettings.displayFps,
                onScreenStreamActiveChanged = { type, active ->
                    if (type == MAIN_SCREEN_TYPE) {
                        Log.i(TAG, "Main screen stream active=$active")
                        _session.update {
                            it.copy(
                                mainDisplayActive = active && activeSurface != null,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                        }
                    }
                },
            )
            val engine = CarPlayMediaEngine(
                sink = sink,
                microphoneEnabled = currentSettings.microphoneEnabled,
            )
            mediaSink = sink
            mediaEngine = engine

            val localProvider = if (mfiConfig is MfiConfig.LocalDocumentFiles) {
                { RuntimeMfiProvider.openLocalDocuments(appContext, mfiConfig) }
            } else {
                null
            }

            val created = try {
                CarPlayController(
                    context = appContext,
                    config = runtimeConfig,
                    airPlayConfig = airPlayConfig,
                    identity = identity,
                    pairings = pairings,
                    listener = sessionListener,
                    media = engine,
                    reportStatus = ::onControllerStatus,
                    localMfiProvider = localProvider,
                )
            } catch (error: Exception) {
                runCatching { sink.close() }
                mediaSink = null
                mediaEngine = null
                Log.e(TAG, "Failed to start CarPlayController", error)
                addWarning(HealthWarningCode.MFI_FAILED, error.message ?: "Falha ao iniciar CarPlayController")
                _session.value = SessionSnapshot(
                    state = SessionState.ERROR,
                    transport = transportMode,
                    statusDetail = "Falha na inicialização",
                    errorMessage = error.message,
                )
                return
            }

            controller = created
            created.start()
            Log.i(TAG, "CarPlayController started transport=$transportMode mfi=${mfiConfig.backend}")
        }
    }

    private fun stopControllerLocked(preserveClusterTarget: Boolean) {
        synchronized(sessionLock) {
            closeControllerUnsafe()
            if (!preserveClusterTarget) {
                releaseClusterTargetInternal()
            }
            _turn.value = TurnSnapshot(active = false)
            _nowPlaying.value = NowPlayingSnapshot()
        }
    }

    private fun closeControllerUnsafe() {
        val current = controller
        controller = null
        if (current != null) {
            runCatching { current.close() }
        }
        val sink = mediaSink
        mediaSink = null
        mediaEngine = null
        if (sink != null) {
            runCatching { sink.close() }
        }
        BydNavigationOutputs.endNow(preserveTurnOverlay = false)
    }

    private fun releaseClusterTargetInternal() {
        _clusterTarget.value = null
        BydNavigationOutputs.setClusterMapShown(shown = false, mirrored = false)
        if (profile.generation == BydGeneration.DILINK_3) {
            // Safe recovery-only driver; does not send commands unless a prior session wrote the journal.
            runCatching {
                val driver = BydDiLink3ClusterDriver(
                    profile = profile,
                    runShell = { null },
                    loadRecoveryPending = { false },
                    saveRecoveryPending = { true },
                )
                driver.recoverIfNeeded()
            }
        }
        _session.update {
            it.copy(clusterActive = false, updatedAtMs = System.currentTimeMillis())
        }
    }

    private fun onControllerStatus(status: CarPlayStatus) {
        Log.i(TAG, "Controller status=$status")
        val now = System.currentTimeMillis()
        when (status) {
            is CarPlayStatus.DiscoveringMfi,
            is CarPlayStatus.WaitingForMfi,
            is CarPlayStatus.RequestingMfiPermission,
            -> _session.update {
                it.copy(
                    state = SessionState.WAITING_AUTH,
                    statusDetail = "Aguardando autenticação MFi",
                    errorMessage = null,
                    updatedAtMs = now,
                )
            }

            is CarPlayStatus.MfiReady -> {
                clearWarning(HealthWarningCode.MFI_MISSING)
                clearWarning(HealthWarningCode.MFI_FAILED)
                _session.update {
                    it.copy(
                        state = SessionState.CONNECTING,
                        statusDetail = "MFi pronto; aguardando iPhone",
                        errorMessage = null,
                        updatedAtMs = now,
                    )
                }
            }

            is CarPlayStatus.StartingHotspot,
            is CarPlayStatus.HotspotReady,
            is CarPlayStatus.WaitingForPairedIphone,
            is CarPlayStatus.ConnectingBluetooth,
            is CarPlayStatus.DiscoveringIphone,
            is CarPlayStatus.WaitingForIphone,
            is CarPlayStatus.IphoneNotListed,
            is CarPlayStatus.RequestingIphonePermission,
            is CarPlayStatus.WaitingForReenumeration,
            is CarPlayStatus.SelectingConfiguration,
            is CarPlayStatus.OpeningDataPaths,
            is CarPlayStatus.Pairing,
            is CarPlayStatus.ConnectingControl,
            is CarPlayStatus.AttachingNetwork,
            -> _session.update {
                it.copy(
                    state = SessionState.CONNECTING,
                    statusDetail = status.javaClass.simpleName,
                    errorMessage = null,
                    updatedAtMs = now,
                )
            }

            is CarPlayStatus.RunningWireless,
            is CarPlayStatus.WirelessActive,
            is CarPlayStatus.WirelessActiveFallback,
            is CarPlayStatus.RunningControl,
            -> _session.update {
                it.copy(
                    state = SessionState.CONNECTED,
                    mainDisplayActive = activeSurface != null,
                    clusterActive = _clusterTarget.value != null,
                    statusDetail = "Conectado",
                    errorMessage = null,
                    updatedAtMs = now,
                )
            }

            is CarPlayStatus.ControlEnded -> _session.update {
                it.copy(
                    state = SessionState.RECONNECTING,
                    mainDisplayActive = false,
                    statusDetail = "Sessão encerrada; aguardando reconexão",
                    updatedAtMs = now,
                )
            }

            is CarPlayStatus.Failed -> {
                if (status.wifiResetRequired) {
                    addWarning(HealthWarningCode.WIFI_BUSY, status.message)
                } else if (status.message.contains("MFi", ignoreCase = true)) {
                    addWarning(HealthWarningCode.MFI_FAILED, status.message)
                }
                _session.update {
                    it.copy(
                        state = SessionState.ERROR,
                        mainDisplayActive = false,
                        statusDetail = "Erro na sessão",
                        errorMessage = status.message,
                        updatedAtMs = now,
                    )
                }
            }
        }
    }

    private val sessionListener = object : AirPlaySessionListener {
        override val wantsTrace: Boolean = false

        override fun onSessionActive(session: AirPlaySession) {
            BydNavigationOutputs.carPlaySessionStarted()
            _session.update {
                it.copy(
                    state = SessionState.CONNECTED,
                    mainDisplayActive = activeSurface != null,
                    clusterActive = _clusterTarget.value != null,
                    statusDetail = "CarPlay ativo",
                    errorMessage = null,
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
        }

        override fun onSessionEnded(session: AirPlaySession) {
            _session.update {
                it.copy(
                    state = SessionState.RECONNECTING,
                    mainDisplayActive = false,
                    statusDetail = "Reconectando...",
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
        }

        override fun onDeviceInfo(session: AirPlaySession, info: AirPlayDeviceInfo) {
            val label = info.name.ifBlank { info.model }
            if (label.isNotBlank()) {
                _session.update { it.copy(phoneName = label, updatedAtMs = System.currentTimeMillis()) }
            }
        }

        override fun onHostUiRequested(session: AirPlaySession) {
            Log.i(TAG, "CarPlay requested host UI (BYD OEM icon tapped)")
            _hostUiRequestCount.update { it + 1L }
        }

        override fun onTransportError(message: String) {
            _session.update {
                it.copy(
                    state = SessionState.ERROR,
                    mainDisplayActive = false,
                    statusDetail = "Erro de transporte",
                    errorMessage = message,
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
        }
    }

    private fun buildRuntimeConfig(transportMode: TransportMode, mfiConfig: MfiConfig): CarPlayRuntimeConfig {
        val current = _settings.value
        val transport = when (transportMode) {
            TransportMode.USB -> CarPlayTransport.WIRED
            TransportMode.AUTO,
            TransportMode.WIFI_DIRECT,
            TransportMode.CAR_HOTSPOT,
            TransportMode.SAME_LAN,
            -> CarPlayTransport.WIRELESS
        }
        val hotspotMode = when (transportMode) {
            TransportMode.CAR_HOTSPOT -> WirelessHotspotMode.MANUAL
            TransportMode.SAME_LAN -> WirelessHotspotMode.EXISTING_WIFI
            else -> if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                WirelessHotspotMode.LOCAL_ONLY_HOTSPOT
            } else {
                WirelessHotspotMode.WIFI_P2P
            }
        }
        val mfiTarget = when (mfiConfig.backend) {
            MfiBackend.LOCAL_DOCUMENT_FILES -> MfiTarget.LOCAL
            MfiBackend.USB_CH341 -> MfiTarget.USB_CH341
            MfiBackend.LINUX_I2C -> MfiTarget.I2C
            MfiBackend.REMOTE_HTTP -> MfiTarget.REMOTE
        }
        val ch341 = if (mfiConfig is MfiConfig.UsbCh341) {
            listOf(UsbDeviceId(mfiConfig.vendorId, mfiConfig.productId))
        } else {
            emptyList()
        }
        val i2cPath = (mfiConfig as? MfiConfig.LinuxI2c)?.devicePath
        val remoteServer = (mfiConfig as? MfiConfig.RemoteHttp)?.serverUrl
        val remoteToken = (mfiConfig as? MfiConfig.RemoteHttp)?.bearerToken

        val idConfig = if (transport == CarPlayTransport.WIRELESS) {
            Iap2IdentificationConfig(
                name = "CarPlay4BydMax",
                modelIdentifier = "BYDMax",
                manufacturer = "BYDMax",
                serialNumber = "BYDMAX-0001",
                firmwareVersion = "1.0.0",
                hardwareVersion = profile.generation.key,
                wireless = Iap2WirelessIdentification(
                    bluetoothMac = "00:00:00:00:00:00",
                    ssid = current.hotspotSsid.ifBlank { "CarPlay4BydMax" },
                ),
            )
        } else {
            Iap2IdentificationConfig(
                name = "CarPlay4BydMax",
                modelIdentifier = "BYDMax",
                manufacturer = "BYDMax",
                serialNumber = "BYDMAX-0001",
                firmwareVersion = "1.0.0",
                hardwareVersion = profile.generation.key,
                carPlayUsbInterfaceNumber = 0,
            )
        }

        return CarPlayRuntimeConfig(
            mfiTarget = mfiTarget,
            ch341Devices = ch341,
            linuxI2cPath = i2cPath,
            remoteMfiServer = remoteServer,
            remoteMfiToken = remoteToken,
            identification = idConfig,
            label = "CarPlay4BydMax",
            hostName = "carplay4bydmax",
            transport = transport,
            wirelessHotspotMode = hotspotMode,
            manualHotspotSsid = current.hotspotSsid.takeIf { hotspotMode == WirelessHotspotMode.MANUAL && it.isNotBlank() },
            manualHotspotPassphrase = current.hotspotPassphrase.takeIf { hotspotMode == WirelessHotspotMode.MANUAL },
            manualHotspotInterface = current.hotspotInterface.takeIf { hotspotMode == WirelessHotspotMode.MANUAL && it.isNotBlank() },
            existingWifiSsid = if (hotspotMode == WirelessHotspotMode.EXISTING_WIFI) current.hotspotSsid else "",
            existingWifiPassphrase = if (hotspotMode == WirelessHotspotMode.EXISTING_WIFI) current.hotspotPassphrase else "",
            existingWifiInterface = current.hotspotInterface.takeIf { hotspotMode == WirelessHotspotMode.EXISTING_WIFI && it.isNotBlank() },
            wirelessBluetoothDeviceAddress = current.targetBtMac.takeIf { it.isNotBlank() },
        )
    }

    private fun buildAirPlayConfig(current: CarPlaySettings): AirPlayConfig {
        val scale = if (current.weakDeviceMode) {
            minOf(current.displayScalePercent, WeakDeviceProfile.TARGET_DISPLAY_SCALE_PERCENT)
        } else {
            current.displayScalePercent
        }
        val scaledWidth = (mainSurfaceWidth * scale / 100).coerceAtLeast(640)
        val scaledHeight = (mainSurfaceHeight * scale / 100).coerceAtLeast(360)
        val target = _clusterTarget.value
        val clusterDisplay = if (target != null && target.widthPx > 0 && target.heightPx > 0) {
            AirPlayDisplayConfig(
                widthPixels = target.widthPx,
                heightPixels = target.heightPx,
                fps = 30,
            )
        } else {
            null
        }
        return AirPlayConfig(
            deviceName = "CarPlay4BydMax",
            deviceId = identity.pairingId,
            btMac = "00:00:00:00:00:00",
            sourceVersion = "220.68",
            main = AirPlayDisplayConfig(
                widthPixels = scaledWidth,
                heightPixels = scaledHeight,
                widthPhysicalMm = current.displayWidthPhysicalMm,
                fps = current.displayFps,
            ),
            cluster = clusterDisplay,
            manufacturer = "BYDMax",
            model = "CarPlay4BydMax",
            oemLabel = "BYD",
            icons = listOf(buildOemReturnIcon()),
            microphone = current.microphoneEnabled,
            microphoneOpus = current.microphoneOpusEnabled,
            mainBufferedAudio = current.mainBufferedAudioEnabled,
        )
    }

    /** Generates a clean 120x120 PNG OEM return icon ("BYD") in memory. */
    private fun buildOemReturnIcon(): AirPlayIcon {
        val size = 120
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rect = RectF(6f, 6f, size - 6f, size - 6f)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 36) }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(56, 189, 248)
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 38f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawRoundRect(rect, 26f, 26f, bg)
        canvas.drawRoundRect(rect, 26f, 26f, border)
        val baseline = (size / 2f) - ((text.descent() + text.ascent()) / 2f)
        canvas.drawText("BYD", size / 2f, baseline, text)
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        bitmap.recycle()
        return AirPlayIcon(widthPixels = size, heightPixels = size, data = bytes)
    }

    private fun checkPassiveStockConflict() {
        val stockPresent = try {
            appContext.packageManager.getPackageInfo("com.byd.carplay.ui", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        if (stockPresent) {
            addWarning(
                HealthWarningCode.CARPLAYSERV_CONFLICT,
                "App CarPlay original (com.byd.carplay.ui) detectado; gerencie a desativação apenas pelo BYD Max.",
            )
        } else {
            clearWarning(HealthWarningCode.CARPLAYSERV_CONFLICT)
        }
    }

    private fun startForegroundServiceSafe() {
        val intent = Intent(appContext, CarPlayForegroundService::class.java).apply {
            action = CarPlayForegroundService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }
    }

    private fun stopForegroundServiceSafe() {
        val intent = Intent(appContext, CarPlayForegroundService::class.java).apply {
            action = CarPlayForegroundService.ACTION_STOP
        }
        runCatching { appContext.stopService(intent) }
    }

    private fun loadOrCreateIdentity(): AirPlayIdentity {
        val prefs = appContext.getSharedPreferences(IDENTITY_PREFS, Context.MODE_PRIVATE)
        val privHex = prefs.getString("private", null)
        val pubHex = prefs.getString("public", null)
        val pairId = prefs.getString("pairing_id", null)
        if (privHex != null && pubHex != null && pairId != null) {
            return AirPlayIdentity(privHex.decodeHex(), pubHex.decodeHex(), pairId)
        }
        return AirPlayIdentity.generate().also { generated ->
            prefs.edit()
                .putString("private", generated.privateKey.toHex())
                .putString("public", generated.publicKey.toHex())
                .putString("pairing_id", generated.pairingId)
                .apply()
        }
    }

    private fun loadPairingStore(): PairingStore {
        val prefs = appContext.getSharedPreferences(IDENTITY_PREFS, Context.MODE_PRIVATE)
        val store = PairingStore { id, key ->
            val ids = prefs.getStringSet("pairing_ids", emptySet()).orEmpty().toMutableSet()
            ids.add(id)
            prefs.edit()
                .putString("pairing.$id", key.toHex())
                .putStringSet("pairing_ids", ids)
                .apply()
        }
        for (id in prefs.getStringSet("pairing_ids", emptySet()).orEmpty()) {
            prefs.getString("pairing.$id", null)?.let { store.save(id, it.decodeHex()) }
        }
        return store
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    private fun String.decodeHex(): ByteArray {
        require(length % 2 == 0) { "Hex string must have even length" }
        return ByteArray(length / 2) { index ->
            substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        private const val TAG = "CarPlay4BydMax"
        private const val MAIN_SCREEN_TYPE = 110
        private const val IDENTITY_PREFS = "bydmax_airplay_identity"

        @Volatile private var instance: CarPlaySessionManager? = null

        fun getInstance(context: Context): CarPlaySessionManager =
            instance ?: synchronized(this) {
                instance ?: CarPlaySessionManager(context).also { instance = it }
            }
    }
}
