package com.bydmax.carplay.session

import com.bydmax.carplay.byd.BydClusterRoute

/** Preferred connection transport selectable by the driver or IPC bridge. */
enum class TransportMode(val code: Int, val label: String) {
    AUTO(0, "Automático"),
    USB(1, "USB (Cabo)"),
    WIFI_DIRECT(2, "Wi-Fi Direct"),
    CAR_HOTSPOT(3, "Hotspot do carro"),
    SAME_LAN(4, "Mesma LAN");

    companion object {
        fun fromCode(code: Int): TransportMode = entries.firstOrNull { it.code == code } ?: AUTO
        fun fromName(name: String?): TransportMode? = entries.firstOrNull { it.name == name }
    }
}

/** App appearance preference selectable during setup and synced over IPC. */
enum class AppThemeMode(val key: String, val label: String) {
    AUTO("auto", "Automático"),
    LIGHT("light", "Claro"),
    DARK("dark", "Escuro");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: AUTO
    }
}

/** Minimal representation of a Bluetooth device paired with the car head unit. */
data class PairedDevice(
    val name: String,
    val mac: String,
) {
    val displayLabel: String get() = name.ifBlank { mac }
}

/** Normalized CarPlay session lifecycle state exposed to UI and IPC. */
enum class SessionState(val code: Int) {
    IDLE(0),
    WAITING_AUTH(1),
    CONNECTING(2),
    CONNECTED(3),
    RECONNECTING(4),
    ERROR(5),
}

/** Actionable health warnings surfaced to the UI banner and IPC bridge. */
enum class HealthWarningCode {
    MFI_MISSING,
    MFI_FAILED,
    CARPLAYSERV_CONFLICT,
    WIFI_BUSY,
    MIC_RECOVERY,
    CLUSTER_UNAVAILABLE,
}

data class HealthWarning(
    val code: HealthWarningCode,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

/** Physical screen width mode for icon scaling on central display. */
enum class PhysicalWidthMode(val key: String, val label: String) {
    AUTO("auto", "Automático (por tela)"),
    LARGE("large", "Grande"),
    BALANCED("balanced", "Equilibrado"),
    COMPACT("compact", "Compacto"),
    CUSTOM("custom", "Personalizado");

    companion object {
        fun fromKey(key: String?): PhysicalWidthMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: AUTO
    }
}

/** Position of the CarPlay dock edge. */
enum class DockPosition(val key: String, val label: String) {
    LEFT("left", "Esquerda"),
    RIGHT("right", "Direita");

    companion object {
        fun fromKey(key: String?): DockPosition =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: LEFT
    }
}

data class SessionSnapshot(
    val state: SessionState = SessionState.IDLE,
    val transport: TransportMode = TransportMode.AUTO,
    val phoneName: String = "",
    val mainDisplayActive: Boolean = false,
    val clusterActive: Boolean = false,
    val statusDetail: String = "Desconectado",
    val errorMessage: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingReconnectChanges: Boolean = false,
    val pendingReconnectFields: List<String> = emptyList(),
    val clusterSurfaceAttached: Boolean = false,
    val clusterStreamActive: Boolean = false,
) {
    val isSessionActive: Boolean
        get() = state == SessionState.CONNECTED ||
            state == SessionState.CONNECTING ||
            state == SessionState.RECONNECTING ||
            state == SessionState.WAITING_AUTH
}

data class TurnSnapshot(
    val active: Boolean = false,
    val maneuverCode: Int = 0,
    val roundaboutExit: Int = 0,
    val currentRoad: String = "",
    val nextRoad: String = "",
    val distanceMeters: Int = -1,
    val etaEpochSeconds: Long = -1L,
    val remainingSeconds: Int = -1,
    val remainingMeters: Int = -1,
)

data class NowPlayingSnapshot(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val artworkJpeg: ByteArray? = null,
) {
    /** Returns a copy enforcing the 64 KB cap for Binder / IPC transport. */
    fun sanitized(): NowPlayingSnapshot {
        val bounded = artworkJpeg?.takeIf { it.isNotEmpty() && it.size <= MAX_ARTWORK_BYTES }?.copyOf()
        return copy(artworkJpeg = bounded)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NowPlayingSnapshot) return false
        return title == other.title &&
            artist == other.artist &&
            album == other.album &&
            durationMs == other.durationMs &&
            positionMs == other.positionMs &&
            isPlaying == other.isPlaying &&
            ((artworkJpeg == null && other.artworkJpeg == null) ||
                (artworkJpeg != null && other.artworkJpeg != null && artworkJpeg.contentEquals(other.artworkJpeg)))
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + artist.hashCode()
        result = 31 * result + album.hashCode()
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + positionMs.hashCode()
        result = 31 * result + isPlaying.hashCode()
        result = 31 * result + (artworkJpeg?.contentHashCode() ?: 0)
        return result
    }

    companion object {
        const val MAX_ARTWORK_BYTES: Int = 64 * 1024
        const val MAX_ARTWORK_DIMENSION_PX: Int = 256
    }
}

/** Cluster target configuration received internally or via `ICarPlayBridgeV1.setClusterTarget`. */
data class ClusterTargetSpec(
    val displayId: Int = -1,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val fullScreenRccActive: Boolean = false,
    val safeLeftPx: Int = 0,
    val safeTopPx: Int = 0,
    val safeRightPx: Int = 0,
    val safeBottomPx: Int = 0,
    val requestedRoute: BydClusterRoute? = null,
)

/** Cluster projection shape for BYD head units that support switching (e.g. DiLink 3.0). */
enum class ClusterProjectionShape(val key: String, val label: String) {
    HALF("half", "Meia tela"),
    FULL("full", "Tela cheia"),
}

/** Immutable snapshot of non-secret runtime settings edited in setup or synced via BYD Max IPC. */
data class CarPlaySettings(
    val initialSetupCompleted: Boolean = false,
    val transportMode: TransportMode = TransportMode.CAR_HOTSPOT,
    val autoStart: Boolean = false,
    val autoConnectOnOpen: Boolean = false,
    val autoEnableHotspot: Boolean = true,
    val hotspotSsid: String = "",
    val hotspotPassphrase: String = "",
    val hotspotInterface: String = "",
    val sameLanHost: String = "",
    val targetBtMac: String = "",
    val targetBtName: String = "",
    val askWhichDevice: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.AUTO,
    val widthMode: PhysicalWidthMode = PhysicalWidthMode.AUTO,
    val displayScalePercent: Int = 100,
    val displayFps: Int = 30,
    val displayWidthPhysicalMm: Int = 320,
    val dockPosition: DockPosition = DockPosition.LEFT,
    val hideSystemBars: Boolean = true,
    val blackCornersDp: Int = 0,
    val weakDeviceMode: Boolean = false,
    val audioFocusEnabled: Boolean = true,
    val mainBufferedAudioEnabled: Boolean = false,
    val microphoneEnabled: Boolean = true,
    val microphoneOpusEnabled: Boolean = true,
    val suspendCarBluetooth: Boolean = false,
    val clusterProjectionShape: ClusterProjectionShape = ClusterProjectionShape.HALF,
    val selectedClusterRoute: BydClusterRoute = BydClusterRoute.NONE,
    val steeringWheelCallsEnabled: Boolean = true,
    val steeringWheelSiriEnabled: Boolean = true,
    val carButtonReturnsToBydMax: Boolean = true,
    val hevcEnabled: Boolean = false,
    val lowLatencyDecoderEnabled: Boolean = false,
    val remoteMfiToken: String = "",
)

/**
 * Pure JVM policy deciding which preference changes require explicit session renegotiation.
 * Video/display changes must NEVER auto-drop an active CarPlay session; instead they mark
 * pending reconnect state until the user explicitly triggers reconnect.
 */
object CarPlayReconnectPolicy {
    fun changedVideoFields(active: CarPlaySettings, updated: CarPlaySettings): List<String> = buildList {
        if (active.widthMode != updated.widthMode || active.displayWidthPhysicalMm != updated.displayWidthPhysicalMm) {
            add("display_width_physical_mm")
        }
        if (active.displayScalePercent != updated.displayScalePercent) add("display_scale_percent")
        if (active.displayFps != updated.displayFps) add("display_fps")
        if (active.hevcEnabled != updated.hevcEnabled) add("hevc_enabled")
        if (active.lowLatencyDecoderEnabled != updated.lowLatencyDecoderEnabled) add("low_latency_decoder_enabled")
        if (active.dockPosition != updated.dockPosition) add("dock_position")
        if (active.blackCornersDp != updated.blackCornersDp) add("black_corners_dp")
        if (active.weakDeviceMode != updated.weakDeviceMode) add("weak_device_mode")
    }

    fun requiresReconnect(active: CarPlaySettings, updated: CarPlaySettings): Boolean =
        changedVideoFields(active, updated).isNotEmpty()
}
