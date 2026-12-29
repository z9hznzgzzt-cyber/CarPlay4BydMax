package com.bydmax.carplay.session

import android.content.Context
import com.bydmax.carplay.byd.BydClusterRoute
import com.shilapi.xcertplay.WeakDeviceProfile
import com.shilapi.xcertplay.network.CarHotspotSettings

/**
 * Private SharedPreferences persistence for non-secret CarPlay runtime settings.
 * MFi `.p7b` / `.pk8` credentials are strictly managed by `MfiUriStore` (URIs only).
 */
object CarPlaySettingsStore {
    private const val PREFS_NAME = "bydmax_carplay_settings"
    private const val KEY_INITIAL_SETUP_COMPLETED = "initial_setup_completed"
    private const val KEY_TRANSPORT_MODE = "transport_mode"
    private const val KEY_AUTO_START = "auto_start"
    private const val KEY_AUTO_CONNECT_ON_OPEN = "auto_connect_on_open"
    private const val KEY_AUTO_ENABLE_HOTSPOT = "auto_enable_hotspot"
    private const val KEY_HOTSPOT_SSID = "hotspot_ssid"
    private const val KEY_HOTSPOT_PASSPHRASE = "hotspot_passphrase"
    private const val KEY_HOTSPOT_INTERFACE = "hotspot_interface"
    private const val KEY_SAME_LAN_HOST = "same_lan_host"
    private const val KEY_TARGET_BT_MAC = "target_bt_mac"
    private const val KEY_TARGET_BT_NAME = "target_bt_name"
    private const val KEY_ASK_WHICH_DEVICE = "ask_which_device"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_WIDTH_MODE = "width_mode"
    private const val KEY_DISPLAY_SCALE = "display_scale_percent"
    private const val KEY_DISPLAY_FPS = "display_fps"
    private const val KEY_WIDTH_MM = "display_width_physical_mm"
    private const val KEY_DOCK_POSITION = "dock_position"
    private const val KEY_HIDE_SYSTEM_BARS = "hide_system_bars"
    private const val KEY_BLACK_CORNERS_DP = "black_corners_dp"
    private const val KEY_WEAK_DEVICE = "weak_device_mode"
    private const val KEY_AUDIO_FOCUS = "audio_focus_enabled"
    private const val KEY_BUFFERED_AUDIO = "buffered_audio_enabled"
    private const val KEY_MIC_ENABLED = "microphone_enabled"
    private const val KEY_MIC_OPUS = "microphone_opus_enabled"
    private const val KEY_SUSPEND_BT = "suspend_car_bt"
    private const val KEY_CLUSTER_SHAPE = "cluster_projection_shape"
    private const val KEY_CLUSTER_ROUTE = "cluster_route"
    private const val KEY_WHEEL_CALLS = "steering_wheel_calls"
    private const val KEY_WHEEL_SIRI = "steering_wheel_siri"
    private const val KEY_CAR_BUTTON_BYDMAX = "car_button_returns_to_bydmax"
    private const val KEY_HEVC_ENABLED = "hevc_enabled"
    private const val KEY_LOW_LATENCY_DECODER = "low_latency_decoder_enabled"

    fun load(context: Context, defaultRoute: BydClusterRoute = BydClusterRoute.NONE): CarPlaySettings {
        val p = prefs(context)
        val transport = TransportMode.entries.firstOrNull {
            it.name == p.getString(KEY_TRANSPORT_MODE, null)
        } ?: TransportMode.CAR_HOTSPOT
        val shape = ClusterProjectionShape.entries.firstOrNull {
            it.key == p.getString(KEY_CLUSTER_SHAPE, null)
        } ?: ClusterProjectionShape.HALF
        val route = BydClusterRoute.entries.firstOrNull {
            it.name == p.getString(KEY_CLUSTER_ROUTE, null)
        } ?: defaultRoute
        val theme = AppThemeMode.fromKey(p.getString(KEY_THEME_MODE, null))
        val widthMode = PhysicalWidthMode.fromKey(p.getString(KEY_WIDTH_MODE, null))
        val dockPosition = DockPosition.fromKey(p.getString(KEY_DOCK_POSITION, null))
        val weak = p.getBoolean(KEY_WEAK_DEVICE, false)
        val rawScale = p.getInt(KEY_DISPLAY_SCALE, 100).coerceIn(50, 160)
        val effectiveScale = if (weak) minOf(rawScale, WeakDeviceProfile.TARGET_DISPLAY_SCALE_PERCENT) else rawScale
        return CarPlaySettings(
            initialSetupCompleted = p.getBoolean(KEY_INITIAL_SETUP_COMPLETED, false),
            transportMode = transport,
            autoStart = p.getBoolean(KEY_AUTO_START, false),
            autoConnectOnOpen = p.getBoolean(KEY_AUTO_CONNECT_ON_OPEN, false),
            autoEnableHotspot = p.getBoolean(KEY_AUTO_ENABLE_HOTSPOT, true),
            hotspotSsid = p.getString(KEY_HOTSPOT_SSID, "").orEmpty(),
            hotspotPassphrase = p.getString(KEY_HOTSPOT_PASSPHRASE, "").orEmpty(),
            hotspotInterface = p.getString(KEY_HOTSPOT_INTERFACE, "").orEmpty(),
            sameLanHost = p.getString(KEY_SAME_LAN_HOST, "").orEmpty(),
            targetBtMac = p.getString(KEY_TARGET_BT_MAC, "").orEmpty(),
            targetBtName = p.getString(KEY_TARGET_BT_NAME, "").orEmpty(),
            askWhichDevice = p.getBoolean(KEY_ASK_WHICH_DEVICE, false),
            themeMode = theme,
            widthMode = widthMode,
            displayScalePercent = effectiveScale,
            displayFps = p.getInt(KEY_DISPLAY_FPS, 30).let { if (it <= 30) 30 else 60 },
            displayWidthPhysicalMm = p.getInt(KEY_WIDTH_MM, 320).coerceIn(100, 500),
            dockPosition = dockPosition,
            hideSystemBars = p.getBoolean(KEY_HIDE_SYSTEM_BARS, true),
            blackCornersDp = p.getInt(KEY_BLACK_CORNERS_DP, 0).coerceIn(0, 32),
            weakDeviceMode = weak,
            audioFocusEnabled = p.getBoolean(KEY_AUDIO_FOCUS, true),
            mainBufferedAudioEnabled = p.getBoolean(KEY_BUFFERED_AUDIO, false),
            microphoneEnabled = p.getBoolean(KEY_MIC_ENABLED, true),
            microphoneOpusEnabled = p.getBoolean(KEY_MIC_OPUS, true),
            suspendCarBluetooth = p.getBoolean(KEY_SUSPEND_BT, false),
            clusterProjectionShape = shape,
            selectedClusterRoute = route,
            steeringWheelCallsEnabled = p.getBoolean(KEY_WHEEL_CALLS, true),
            steeringWheelSiriEnabled = p.getBoolean(KEY_WHEEL_SIRI, true),
            carButtonReturnsToBydMax = p.getBoolean(KEY_CAR_BUTTON_BYDMAX, true),
            hevcEnabled = p.getBoolean(KEY_HEVC_ENABLED, false),
            lowLatencyDecoderEnabled = p.getBoolean(KEY_LOW_LATENCY_DECODER, false),
        )
    }

    fun save(context: Context, settings: CarPlaySettings) {
        prefs(context).edit()
            .putBoolean(KEY_INITIAL_SETUP_COMPLETED, settings.initialSetupCompleted)
            .putString(KEY_TRANSPORT_MODE, settings.transportMode.name)
            .putBoolean(KEY_AUTO_START, settings.autoStart)
            .putBoolean(KEY_AUTO_CONNECT_ON_OPEN, settings.autoConnectOnOpen)
            .putBoolean(KEY_AUTO_ENABLE_HOTSPOT, settings.autoEnableHotspot)
            .putString(KEY_HOTSPOT_SSID, settings.hotspotSsid.trim())
            .putString(KEY_HOTSPOT_PASSPHRASE, settings.hotspotPassphrase)
            .putString(KEY_HOTSPOT_INTERFACE, settings.hotspotInterface.trim())
            .putString(KEY_SAME_LAN_HOST, settings.sameLanHost.trim())
            .putString(KEY_TARGET_BT_MAC, settings.targetBtMac.trim())
            .putString(KEY_TARGET_BT_NAME, settings.targetBtName.trim())
            .putBoolean(KEY_ASK_WHICH_DEVICE, settings.askWhichDevice)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putString(KEY_WIDTH_MODE, settings.widthMode.name)
            .putInt(KEY_DISPLAY_SCALE, settings.displayScalePercent.coerceIn(50, 160))
            .putInt(KEY_DISPLAY_FPS, if (settings.displayFps <= 30) 30 else 60)
            .putInt(KEY_WIDTH_MM, settings.displayWidthPhysicalMm.coerceIn(100, 500))
            .putString(KEY_DOCK_POSITION, settings.dockPosition.name)
            .putBoolean(KEY_HIDE_SYSTEM_BARS, settings.hideSystemBars)
            .putInt(KEY_BLACK_CORNERS_DP, settings.blackCornersDp.coerceIn(0, 32))
            .putBoolean(KEY_WEAK_DEVICE, settings.weakDeviceMode)
            .putBoolean(KEY_AUDIO_FOCUS, settings.audioFocusEnabled)
            .putBoolean(KEY_BUFFERED_AUDIO, settings.mainBufferedAudioEnabled)
            .putBoolean(KEY_MIC_ENABLED, settings.microphoneEnabled)
            .putBoolean(KEY_MIC_OPUS, settings.microphoneOpusEnabled)
            .putBoolean(KEY_SUSPEND_BT, settings.suspendCarBluetooth)
            .putString(KEY_CLUSTER_SHAPE, settings.clusterProjectionShape.key)
            .putString(KEY_CLUSTER_ROUTE, settings.selectedClusterRoute.name)
            .putBoolean(KEY_WHEEL_CALLS, settings.steeringWheelCallsEnabled)
            .putBoolean(KEY_WHEEL_SIRI, settings.steeringWheelSiriEnabled)
            .putBoolean(KEY_CAR_BUTTON_BYDMAX, settings.carButtonReturnsToBydMax)
            .putBoolean(KEY_HEVC_ENABLED, settings.hevcEnabled)
            .putBoolean(KEY_LOW_LATENCY_DECODER, settings.lowLatencyDecoderEnabled)
            .apply()
        // Mantém sincronizado o flag lido por CarPlayController/CarHotspotTethering no módulo :shared.
        CarHotspotSettings.setEnabled(context, settings.autoEnableHotspot)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
