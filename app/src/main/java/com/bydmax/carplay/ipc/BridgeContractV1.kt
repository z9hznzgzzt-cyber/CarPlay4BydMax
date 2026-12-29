package com.bydmax.carplay.ipc

import android.os.Bundle
import com.bydmax.carplay.byd.BydClusterRoute
import com.bydmax.carplay.byd.BydGenerationProfile
import com.bydmax.carplay.session.AppThemeMode
import com.bydmax.carplay.session.CarPlaySettings
import com.bydmax.carplay.session.ClusterProjectionShape
import com.bydmax.carplay.session.ClusterTargetSpec
import com.bydmax.carplay.session.DockPosition
import com.bydmax.carplay.session.HealthWarning
import com.bydmax.carplay.session.NowPlayingSnapshot
import com.bydmax.carplay.session.PhysicalWidthMode
import com.bydmax.carplay.session.SessionSnapshot
import com.bydmax.carplay.session.TransportMode
import com.bydmax.carplay.session.TurnSnapshot

/**
 * Frozen V1 IPC Bundle contract between `CarPlay4BydMax` (`com.bydmax.carplay`)
 * and `BYD Max 0.7.7+` (`com.bydmax.app`).
 *
 * Pure map codecs mirror the exact `Bundle` keys so unit tests can verify every field
 * and boundary check directly on the JVM.
 */
object BridgeContractV1 {
    const val PROTOCOL_VERSION: Int = 1
    const val BIND_ACTION: String = "com.bydmax.carplay.action.BIND_BRIDGE_V1"
    const val PERMISSION_NAME: String = "com.bydmax.permission.CARPLAY_BRIDGE"

    /** Strict Binder payload cap for embedded album artwork JPEG bytes. */
    const val MAX_ARTWORK_BYTES: Int = 64 * 1024

    // Capabilities bundle keys
    const val KEY_PROTOCOL_VERSION = "protocol_version"
    const val KEY_GENERATION = "byd_generation"
    const val KEY_DETECTION_SOURCE = "detection_source"
    const val KEY_ALLOWED_ROUTES = "allowed_routes"
    const val KEY_CAPABILITIES = "capabilities"
    const val KEY_SUPPORTS_CLUSTER_TARGET = "supports_cluster_target"
    const val KEY_SUPPORTS_CLUSTER_SURFACE = "supports_cluster_surface"
    const val KEY_SUPPORTS_SAFE_RECONNECT = "supports_safe_reconnect"
    const val KEY_SUPPORTS_SAFE_INSETS = "supports_safe_insets"
    const val KEY_AUTOCONTAINER_MIN_DELAY_MS = "autocontainer_min_delay_ms"

    // Session state bundle keys
    const val KEY_SESSION_STATE = "state"
    const val KEY_SESSION_STATE_CODE = "state_code"
    const val KEY_TRANSPORT_MODE = "transport_mode"
    const val KEY_TRANSPORT_MODE_CODE = "transport_mode_code"
    const val KEY_PHONE_NAME = "phone_name"
    const val KEY_MAIN_DISPLAY_ACTIVE = "main_display_active"
    const val KEY_CLUSTER_ACTIVE = "cluster_active"
    const val KEY_CLUSTER_SURFACE_ATTACHED = "cluster_surface_attached"
    const val KEY_CLUSTER_STREAM_ACTIVE = "cluster_stream_active"
    const val KEY_PENDING_RECONNECT = "pending_reconnect_changes"
    const val KEY_PENDING_RECONNECT_FIELDS = "pending_reconnect_fields"
    const val KEY_STATUS_DETAIL = "status_detail"
    const val KEY_ERROR_MESSAGE = "error_message"
    const val KEY_UPDATED_AT_MS = "updated_at_ms"

    // Cluster target bundle keys (includes future 0.7.8 RCC & safe-area keys)
    const val KEY_TARGET_DISPLAY_ID = "display_id"
    const val KEY_TARGET_WIDTH_PX = "width_px"
    const val KEY_TARGET_HEIGHT_PX = "height_px"
    const val KEY_FULL_SCREEN_RCC_ACTIVE = "full_screen_rcc_active"
    const val KEY_SAFE_LEFT_PX = "safe_left_px"
    const val KEY_SAFE_TOP_PX = "safe_top_px"
    const val KEY_SAFE_RIGHT_PX = "safe_right_px"
    const val KEY_SAFE_BOTTOM_PX = "safe_bottom_px"
    const val KEY_TARGET_ROUTE = "route"

    // Turn metadata bundle keys
    const val KEY_TURN_ACTIVE = "active"
    const val KEY_TURN_MANEUVER_CODE = "maneuver_code"
    const val KEY_TURN_ROUNDABOUT_EXIT = "roundabout_exit"
    const val KEY_TURN_CURRENT_ROAD = "current_road"
    const val KEY_TURN_NEXT_ROAD = "next_road"
    const val KEY_TURN_DISTANCE_METERS = "distance_meters"
    const val KEY_TURN_ETA_EPOCH_SECONDS = "eta_epoch_seconds"
    const val KEY_TURN_REMAINING_SECONDS = "remaining_seconds"
    const val KEY_TURN_REMAINING_METERS = "remaining_meters"

    // Now Playing bundle keys
    const val KEY_MEDIA_TITLE = "title"
    const val KEY_MEDIA_ARTIST = "artist"
    const val KEY_MEDIA_ALBUM = "album"
    const val KEY_MEDIA_DURATION_MS = "duration_ms"
    const val KEY_MEDIA_POSITION_MS = "position_ms"
    const val KEY_MEDIA_IS_PLAYING = "is_playing"
    const val KEY_MEDIA_ARTWORK_JPEG = "artwork_jpeg"
    const val KEY_MEDIA_ARTWORK_TRUNCATED = "artwork_truncated"

    // Health warning bundle keys
    const val KEY_WARNING_CODE = "code"
    const val KEY_WARNING_MESSAGE = "message"
    const val KEY_WARNING_TIMESTAMP_MS = "timestamp_ms"

    // Config bundle keys (getConfig / applyConfig)
    const val KEY_CFG_INITIAL_SETUP_COMPLETED = "initial_setup_completed"
    const val KEY_CFG_TRANSPORT_MODE = "transport_mode"
    const val KEY_CFG_HOTSPOT_SSID = "hotspot_ssid"
    const val KEY_CFG_HOTSPOT_PASSPHRASE = "hotspot_passphrase"
    const val KEY_CFG_HOTSPOT_INTERFACE = "hotspot_interface"
    const val KEY_CFG_SAME_LAN_HOST = "same_lan_host"
    const val KEY_CFG_TARGET_BT_MAC = "target_bt_mac"
    const val KEY_CFG_TARGET_BT_NAME = "target_bt_name"
    const val KEY_CFG_ASK_WHICH_DEVICE = "ask_which_device"
    const val KEY_CFG_THEME_MODE = "theme_mode"
    const val KEY_CFG_AUTO_START = "auto_start"
    const val KEY_CFG_AUTO_CONNECT_ON_OPEN = "auto_connect_on_open"
    const val KEY_CFG_WIDTH_MODE = "width_mode"
    const val KEY_CFG_DISPLAY_SCALE = "display_scale_percent"
    const val KEY_CFG_DISPLAY_FPS = "display_fps"
    const val KEY_CFG_WIDTH_MM = "display_width_physical_mm"
    const val KEY_CFG_DOCK_POSITION = "dock_position"
    const val KEY_CFG_HIDE_SYSTEM_BARS = "hide_system_bars"
    const val KEY_CFG_BLACK_CORNERS_DP = "black_corners_dp"
    const val KEY_CFG_WEAK_DEVICE = "weak_device_mode"
    const val KEY_CFG_AUDIO_FOCUS = "audio_focus_enabled"
    const val KEY_CFG_BUFFERED_AUDIO = "buffered_audio_enabled"
    const val KEY_CFG_MIC_ENABLED = "microphone_enabled"
    const val KEY_CFG_MIC_OPUS = "microphone_opus_enabled"
    const val KEY_CFG_SUSPEND_BT = "suspend_car_bt"
    const val KEY_CFG_CLUSTER_SHAPE = "cluster_projection_shape"
    const val KEY_CFG_CLUSTER_ROUTE = "selected_cluster_route"
    const val KEY_CFG_WHEEL_CALLS = "steering_wheel_calls_enabled"
    const val KEY_CFG_WHEEL_SIRI = "steering_wheel_siri_enabled"
    const val KEY_CFG_CAR_BUTTON_BYDMAX = "car_button_returns_to_bydmax"
    const val KEY_CFG_HEVC_ENABLED = "hevc_enabled"
    const val KEY_CFG_LOW_LATENCY_DECODER = "low_latency_decoder_enabled"

    /** Drops/bounds artwork exceeding [MAX_ARTWORK_BYTES] to protect Binder transaction buffer. */
    fun sanitizeArtwork(bytes: ByteArray?): Pair<ByteArray?, Boolean> {
        if (bytes == null || bytes.isEmpty()) return null to false
        return if (bytes.size <= MAX_ARTWORK_BYTES) {
            bytes.copyOf() to false
        } else {
            // Do not send a corrupted half-JPEG across Binder; omit oversized artwork and flag truncation.
            null to true
        }
    }

    fun capabilitiesToMap(profile: BydGenerationProfile): Map<String, Any?> = mapOf(
        KEY_PROTOCOL_VERSION to PROTOCOL_VERSION,
        KEY_GENERATION to profile.generation.name,
        KEY_DETECTION_SOURCE to profile.source.name,
        KEY_ALLOWED_ROUTES to profile.allowedRoutes.map { it.name },
        KEY_CAPABILITIES to profile.capabilities.map { it.name },
        KEY_SUPPORTS_CLUSTER_TARGET to profile.allowedRoutes.any { it != BydClusterRoute.NONE },
        KEY_SUPPORTS_CLUSTER_SURFACE to true,
        KEY_SUPPORTS_SAFE_RECONNECT to true,
        KEY_SUPPORTS_SAFE_INSETS to true,
        KEY_AUTOCONTAINER_MIN_DELAY_MS to profile.autoContainerMinStepDelayMs,
    )

    fun sessionToMap(snapshot: SessionSnapshot): Map<String, Any?> = mapOf(
        KEY_SESSION_STATE to snapshot.state.name,
        KEY_SESSION_STATE_CODE to snapshot.state.code,
        KEY_TRANSPORT_MODE to snapshot.transport.name,
        KEY_TRANSPORT_MODE_CODE to snapshot.transport.code,
        KEY_PHONE_NAME to snapshot.phoneName,
        KEY_MAIN_DISPLAY_ACTIVE to snapshot.mainDisplayActive,
        KEY_CLUSTER_ACTIVE to snapshot.clusterActive,
        KEY_CLUSTER_SURFACE_ATTACHED to snapshot.clusterSurfaceAttached,
        KEY_CLUSTER_STREAM_ACTIVE to snapshot.clusterStreamActive,
        KEY_PENDING_RECONNECT to snapshot.pendingReconnectChanges,
        KEY_PENDING_RECONNECT_FIELDS to snapshot.pendingReconnectFields,
        KEY_STATUS_DETAIL to snapshot.statusDetail,
        KEY_ERROR_MESSAGE to snapshot.errorMessage,
        KEY_UPDATED_AT_MS to snapshot.updatedAtMs,
    )

    fun turnToMap(snapshot: TurnSnapshot): Map<String, Any?> = mapOf(
        KEY_TURN_ACTIVE to snapshot.active,
        KEY_TURN_MANEUVER_CODE to snapshot.maneuverCode,
        KEY_TURN_ROUNDABOUT_EXIT to snapshot.roundaboutExit,
        KEY_TURN_CURRENT_ROAD to snapshot.currentRoad,
        KEY_TURN_NEXT_ROAD to snapshot.nextRoad,
        KEY_TURN_DISTANCE_METERS to snapshot.distanceMeters,
        KEY_TURN_ETA_EPOCH_SECONDS to snapshot.etaEpochSeconds,
        KEY_TURN_REMAINING_SECONDS to snapshot.remainingSeconds,
        KEY_TURN_REMAINING_METERS to snapshot.remainingMeters,
    )

    fun nowPlayingToMap(snapshot: NowPlayingSnapshot): Map<String, Any?> {
        val (safeArtwork, truncated) = sanitizeArtwork(snapshot.artworkJpeg)
        return mapOf(
            KEY_MEDIA_TITLE to snapshot.title,
            KEY_MEDIA_ARTIST to snapshot.artist,
            KEY_MEDIA_ALBUM to snapshot.album,
            KEY_MEDIA_DURATION_MS to snapshot.durationMs,
            KEY_MEDIA_POSITION_MS to snapshot.positionMs,
            KEY_MEDIA_IS_PLAYING to snapshot.isPlaying,
            KEY_MEDIA_ARTWORK_JPEG to safeArtwork,
            KEY_MEDIA_ARTWORK_TRUNCATED to truncated,
        )
    }

    fun warningToMap(warning: HealthWarning): Map<String, Any?> = mapOf(
        KEY_WARNING_CODE to warning.code.name,
        KEY_WARNING_MESSAGE to warning.message,
        KEY_WARNING_TIMESTAMP_MS to warning.timestampMs,
    )

    fun clusterTargetToMap(spec: ClusterTargetSpec): Map<String, Any?> = mapOf(
        KEY_TARGET_DISPLAY_ID to spec.displayId,
        KEY_TARGET_WIDTH_PX to spec.widthPx,
        KEY_TARGET_HEIGHT_PX to spec.heightPx,
        KEY_FULL_SCREEN_RCC_ACTIVE to spec.fullScreenRccActive,
        KEY_SAFE_LEFT_PX to spec.safeLeftPx,
        KEY_SAFE_TOP_PX to spec.safeTopPx,
        KEY_SAFE_RIGHT_PX to spec.safeRightPx,
        KEY_SAFE_BOTTOM_PX to spec.safeBottomPx,
        KEY_TARGET_ROUTE to spec.requestedRoute?.name,
    )

    fun parseClusterTarget(map: Map<String, Any?>): ClusterTargetSpec {
        val routeName = map[KEY_TARGET_ROUTE] as? String
        val route = routeName?.let { raw ->
            BydClusterRoute.entries.firstOrNull { it.name == raw }
        }
        return ClusterTargetSpec(
            displayId = (map[KEY_TARGET_DISPLAY_ID] as? Number)?.toInt() ?: -1,
            widthPx = ((map[KEY_TARGET_WIDTH_PX] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            heightPx = ((map[KEY_TARGET_HEIGHT_PX] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            fullScreenRccActive = (map[KEY_FULL_SCREEN_RCC_ACTIVE] as? Boolean) ?: false,
            safeLeftPx = ((map[KEY_SAFE_LEFT_PX] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            safeTopPx = ((map[KEY_SAFE_TOP_PX] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            safeRightPx = ((map[KEY_SAFE_RIGHT_PX] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            safeBottomPx = ((map[KEY_SAFE_BOTTOM_PX] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            requestedRoute = route,
        )
    }

    fun configToMap(settings: CarPlaySettings): Map<String, Any?> = mapOf(
        KEY_CFG_INITIAL_SETUP_COMPLETED to settings.initialSetupCompleted,
        KEY_CFG_TRANSPORT_MODE to settings.transportMode.name,
        KEY_CFG_HOTSPOT_SSID to settings.hotspotSsid,
        KEY_CFG_HOTSPOT_PASSPHRASE to settings.hotspotPassphrase,
        KEY_CFG_HOTSPOT_INTERFACE to settings.hotspotInterface,
        KEY_CFG_SAME_LAN_HOST to settings.sameLanHost,
        KEY_CFG_TARGET_BT_MAC to settings.targetBtMac,
        KEY_CFG_TARGET_BT_NAME to settings.targetBtName,
        KEY_CFG_ASK_WHICH_DEVICE to settings.askWhichDevice,
        KEY_CFG_THEME_MODE to settings.themeMode.name,
        KEY_CFG_AUTO_START to settings.autoStart,
        KEY_CFG_AUTO_CONNECT_ON_OPEN to settings.autoConnectOnOpen,
        KEY_CFG_WIDTH_MODE to settings.widthMode.name,
        KEY_CFG_DISPLAY_SCALE to settings.displayScalePercent,
        KEY_CFG_DISPLAY_FPS to settings.displayFps,
        KEY_CFG_WIDTH_MM to settings.displayWidthPhysicalMm,
        KEY_CFG_DOCK_POSITION to settings.dockPosition.name,
        KEY_CFG_HIDE_SYSTEM_BARS to settings.hideSystemBars,
        KEY_CFG_BLACK_CORNERS_DP to settings.blackCornersDp,
        KEY_CFG_WEAK_DEVICE to settings.weakDeviceMode,
        KEY_CFG_AUDIO_FOCUS to settings.audioFocusEnabled,
        KEY_CFG_BUFFERED_AUDIO to settings.mainBufferedAudioEnabled,
        KEY_CFG_MIC_ENABLED to settings.microphoneEnabled,
        KEY_CFG_MIC_OPUS to settings.microphoneOpusEnabled,
        KEY_CFG_SUSPEND_BT to settings.suspendCarBluetooth,
        KEY_CFG_CLUSTER_SHAPE to settings.clusterProjectionShape.key,
        KEY_CFG_CLUSTER_ROUTE to settings.selectedClusterRoute.name,
        KEY_CFG_WHEEL_CALLS to settings.steeringWheelCallsEnabled,
        KEY_CFG_WHEEL_SIRI to settings.steeringWheelSiriEnabled,
        KEY_CFG_CAR_BUTTON_BYDMAX to settings.carButtonReturnsToBydMax,
        KEY_CFG_HEVC_ENABLED to settings.hevcEnabled,
        KEY_CFG_LOW_LATENCY_DECODER to settings.lowLatencyDecoderEnabled,
    )

    fun parseConfig(map: Map<String, Any?>, base: CarPlaySettings = CarPlaySettings()): CarPlaySettings {
        val transportRaw = map[KEY_CFG_TRANSPORT_MODE] as? String
        val transport = TransportMode.fromName(transportRaw) ?: base.transportMode
        val shapeRaw = map[KEY_CFG_CLUSTER_SHAPE] as? String
        val shape = ClusterProjectionShape.entries.firstOrNull {
            it.key.equals(shapeRaw, ignoreCase = true) || it.name.equals(shapeRaw, ignoreCase = true)
        } ?: base.clusterProjectionShape
        val routeRaw = map[KEY_CFG_CLUSTER_ROUTE] as? String
        val route = BydClusterRoute.entries.firstOrNull { it.name == routeRaw } ?: base.selectedClusterRoute
        val themeRaw = map[KEY_CFG_THEME_MODE] as? String
        val theme = if (themeRaw != null) AppThemeMode.fromKey(themeRaw) else base.themeMode
        val widthModeRaw = map[KEY_CFG_WIDTH_MODE] as? String
        val widthMode = if (widthModeRaw != null) PhysicalWidthMode.fromKey(widthModeRaw) else base.widthMode
        val dockRaw = map[KEY_CFG_DOCK_POSITION] as? String
        val dockPosition = if (dockRaw != null) DockPosition.fromKey(dockRaw) else base.dockPosition
        return base.copy(
            initialSetupCompleted = (map[KEY_CFG_INITIAL_SETUP_COMPLETED] as? Boolean) ?: base.initialSetupCompleted,
            transportMode = transport,
            hotspotSsid = (map[KEY_CFG_HOTSPOT_SSID] as? String) ?: base.hotspotSsid,
            hotspotPassphrase = (map[KEY_CFG_HOTSPOT_PASSPHRASE] as? String) ?: base.hotspotPassphrase,
            hotspotInterface = (map[KEY_CFG_HOTSPOT_INTERFACE] as? String) ?: base.hotspotInterface,
            sameLanHost = (map[KEY_CFG_SAME_LAN_HOST] as? String) ?: base.sameLanHost,
            targetBtMac = (map[KEY_CFG_TARGET_BT_MAC] as? String) ?: base.targetBtMac,
            targetBtName = (map[KEY_CFG_TARGET_BT_NAME] as? String) ?: base.targetBtName,
            askWhichDevice = (map[KEY_CFG_ASK_WHICH_DEVICE] as? Boolean) ?: base.askWhichDevice,
            themeMode = theme,
            autoStart = (map[KEY_CFG_AUTO_START] as? Boolean) ?: base.autoStart,
            autoConnectOnOpen = (map[KEY_CFG_AUTO_CONNECT_ON_OPEN] as? Boolean) ?: base.autoConnectOnOpen,
            widthMode = widthMode,
            displayScalePercent = ((map[KEY_CFG_DISPLAY_SCALE] as? Number)?.toInt() ?: base.displayScalePercent)
                .coerceIn(50, 160),
            displayFps = ((map[KEY_CFG_DISPLAY_FPS] as? Number)?.toInt() ?: base.displayFps)
                .let { if (it <= 30) 30 else 60 },
            displayWidthPhysicalMm = ((map[KEY_CFG_WIDTH_MM] as? Number)?.toInt() ?: base.displayWidthPhysicalMm)
                .coerceIn(100, 500),
            dockPosition = dockPosition,
            hideSystemBars = (map[KEY_CFG_HIDE_SYSTEM_BARS] as? Boolean) ?: base.hideSystemBars,
            blackCornersDp = ((map[KEY_CFG_BLACK_CORNERS_DP] as? Number)?.toInt() ?: base.blackCornersDp)
                .coerceIn(0, 32),
            weakDeviceMode = (map[KEY_CFG_WEAK_DEVICE] as? Boolean) ?: base.weakDeviceMode,
            audioFocusEnabled = (map[KEY_CFG_AUDIO_FOCUS] as? Boolean) ?: base.audioFocusEnabled,
            mainBufferedAudioEnabled = (map[KEY_CFG_BUFFERED_AUDIO] as? Boolean) ?: base.mainBufferedAudioEnabled,
            microphoneEnabled = (map[KEY_CFG_MIC_ENABLED] as? Boolean) ?: base.microphoneEnabled,
            microphoneOpusEnabled = (map[KEY_CFG_MIC_OPUS] as? Boolean) ?: base.microphoneOpusEnabled,
            suspendCarBluetooth = (map[KEY_CFG_SUSPEND_BT] as? Boolean) ?: base.suspendCarBluetooth,
            clusterProjectionShape = shape,
            selectedClusterRoute = route,
            steeringWheelCallsEnabled = (map[KEY_CFG_WHEEL_CALLS] as? Boolean) ?: base.steeringWheelCallsEnabled,
            steeringWheelSiriEnabled = (map[KEY_CFG_WHEEL_SIRI] as? Boolean) ?: base.steeringWheelSiriEnabled,
            carButtonReturnsToBydMax = (map[KEY_CFG_CAR_BUTTON_BYDMAX] as? Boolean) ?: base.carButtonReturnsToBydMax,
            hevcEnabled = (map[KEY_CFG_HEVC_ENABLED] as? Boolean) ?: base.hevcEnabled,
            lowLatencyDecoderEnabled = (map[KEY_CFG_LOW_LATENCY_DECODER] as? Boolean) ?: base.lowLatencyDecoderEnabled,
        )
    }

    // Android Bundle adapters
    fun capabilitiesBundle(profile: BydGenerationProfile): Bundle = mapToBundle(capabilitiesToMap(profile))
    fun sessionBundle(snapshot: SessionSnapshot): Bundle = mapToBundle(sessionToMap(snapshot))
    fun turnBundle(snapshot: TurnSnapshot): Bundle = mapToBundle(turnToMap(snapshot))
    fun nowPlayingBundle(snapshot: NowPlayingSnapshot): Bundle = mapToBundle(nowPlayingToMap(snapshot))
    fun warningBundle(warning: HealthWarning): Bundle = mapToBundle(warningToMap(warning))
    fun clusterTargetBundle(spec: ClusterTargetSpec): Bundle = mapToBundle(clusterTargetToMap(spec))
    fun configBundle(settings: CarPlaySettings): Bundle = mapToBundle(configToMap(settings))

    fun parseConfig(bundle: Bundle?, base: CarPlaySettings = CarPlaySettings()): CarPlaySettings {
        if (bundle == null) return base
        val map = mutableMapOf<String, Any?>()
        for (key in bundle.keySet()) {
            @Suppress("DEPRECATION")
            map[key] = bundle.get(key)
        }
        return parseConfig(map, base)
    }

    fun parseClusterTarget(bundle: Bundle?): ClusterTargetSpec {
        if (bundle == null) return ClusterTargetSpec()
        val map = mapOf(
            KEY_TARGET_DISPLAY_ID to bundle.getInt(KEY_TARGET_DISPLAY_ID, -1),
            KEY_TARGET_WIDTH_PX to bundle.getInt(KEY_TARGET_WIDTH_PX, 0),
            KEY_TARGET_HEIGHT_PX to bundle.getInt(KEY_TARGET_HEIGHT_PX, 0),
            KEY_FULL_SCREEN_RCC_ACTIVE to bundle.getBoolean(KEY_FULL_SCREEN_RCC_ACTIVE, false),
            KEY_SAFE_LEFT_PX to bundle.getInt(KEY_SAFE_LEFT_PX, 0),
            KEY_SAFE_TOP_PX to bundle.getInt(KEY_SAFE_TOP_PX, 0),
            KEY_SAFE_RIGHT_PX to bundle.getInt(KEY_SAFE_RIGHT_PX, 0),
            KEY_SAFE_BOTTOM_PX to bundle.getInt(KEY_SAFE_BOTTOM_PX, 0),
            KEY_TARGET_ROUTE to bundle.getString(KEY_TARGET_ROUTE),
        )
        return parseClusterTarget(map)
    }

    private fun mapToBundle(map: Map<String, Any?>): Bundle = Bundle().apply {
        for ((key, value) in map) {
            when (value) {
                null -> Unit
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is Long -> putLong(key, value)
                is String -> putString(key, value)
                is ByteArray -> putByteArray(key, value)
                is List<*> -> putStringArrayList(key, ArrayList(value.filterIsInstance<String>()))
            }
        }
    }
}
