package com.bydmax.carplay.session

import android.content.Context
import com.bydmax.carplay.byd.BydClusterRoute
import com.shilapi.xcertplay.WeakDeviceProfile

/**
 * Private SharedPreferences persistence for non-secret CarPlay runtime settings.
 * MFi `.p7b` / `.pk8` credentials are strictly managed by `MfiUriStore` (URIs only).
 */
object CarPlaySettingsStore {
    private const val PREFS_NAME = "bydmax_carplay_settings"
    private const val KEY_INITIAL_SETUP_COMPLETED = "initial_setup_completed"
    private const val KEY_TRANSPORT_MODE = "transport_mode"
    private const val KEY_AUTO_START = "auto_start"
    private const val KEY_HOTSPOT_SSID = "hotspot_ssid"
    private const val KEY_HOTSPOT_PASSPHRASE = "hotspot_passphrase"
    private const val KEY_HOTSPOT_INTERFACE = "hotspot_interface"
    private const val KEY_SAME_LAN_HOST = "same_lan_host"
    private const val KEY_TARGET_BT_MAC = "target_bt_mac"
    private const val KEY_TARGET_BT_NAME = "target_bt_name"
    private const val KEY_ASK_WHICH_DEVICE = "ask_which_device"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DISPLAY_SCALE = "display_scale_percent"
    private const val KEY_DISPLAY_FPS = "display_fps"
    private const val KEY_WIDTH_MM = "display_width_physical_mm"
    private const val KEY_WEAK_DEVICE = "weak_device_mode"
    private const val KEY_AUDIO_FOCUS = "audio_focus_enabled"
    private const val KEY_BUFFERED_AUDIO = "buffered_audio_enabled"
    private const val KEY_MIC_ENABLED = "microphone_enabled"
    private const val KEY_MIC_OPUS = "microphone_opus_enabled"
    private const val KEY_SUSPEND_BT = "suspend_car_bt"
    private const val KEY_CLUSTER_SHAPE = "cluster_projection_shape"
    private const val KEY_CLUSTER_ROUTE = "cluster_route"
    private const val KEY_WHEEL_CALLS = "steering_wheel_calls"

    fun load(context: Context, defaultRoute: BydClusterRoute = BydClusterRoute.NONE): CarPlaySettings {
        val p = prefs(context)
        val transport = TransportMode.entries.firstOrNull {
            it.name == p.getString(KEY_TRANSPORT_MODE, null)
        } ?: TransportMode.USB
        val shape = ClusterProjectionShape.entries.firstOrNull {
            it.key == p.getString(KEY_CLUSTER_SHAPE, null)
        } ?: ClusterProjectionShape.HALF
        val route = BydClusterRoute.entries.firstOrNull {
            it.name == p.getString(KEY_CLUSTER_ROUTE, null)
        } ?: defaultRoute
        val theme = AppThemeMode.fromKey(p.getString(KEY_THEME_MODE, null))
        val weak = p.getBoolean(KEY_WEAK_DEVICE, false)
        val rawScale = p.getInt(KEY_DISPLAY_SCALE, 100).coerceIn(50, 160)
        val effectiveScale = if (weak) minOf(rawScale, WeakDeviceProfile.TARGET_DISPLAY_SCALE_PERCENT) else rawScale
        return CarPlaySettings(
            initialSetupCompleted = p.getBoolean(KEY_INITIAL_SETUP_COMPLETED, false),
            transportMode = transport,
            autoStart = p.getBoolean(KEY_AUTO_START, false),
            hotspotSsid = p.getString(KEY_HOTSPOT_SSID, "").orEmpty(),
            hotspotPassphrase = p.getString(KEY_HOTSPOT_PASSPHRASE, "").orEmpty(),
            hotspotInterface = p.getString(KEY_HOTSPOT_INTERFACE, "").orEmpty(),
            sameLanHost = p.getString(KEY_SAME_LAN_HOST, "").orEmpty(),
            targetBtMac = p.getString(KEY_TARGET_BT_MAC, "").orEmpty(),
            targetBtName = p.getString(KEY_TARGET_BT_NAME, "").orEmpty(),
            askWhichDevice = p.getBoolean(KEY_ASK_WHICH_DEVICE, false),
            themeMode = theme,
            displayScalePercent = effectiveScale,
            displayFps = p.getInt(KEY_DISPLAY_FPS, 60).let { if (it <= 30) 30 else 60 },
            displayWidthPhysicalMm = p.getInt(KEY_WIDTH_MM, 260).coerceIn(100, 500),
            weakDeviceMode = weak,
            audioFocusEnabled = p.getBoolean(KEY_AUDIO_FOCUS, true),
            mainBufferedAudioEnabled = p.getBoolean(KEY_BUFFERED_AUDIO, true),
            microphoneEnabled = p.getBoolean(KEY_MIC_ENABLED, true),
            microphoneOpusEnabled = p.getBoolean(KEY_MIC_OPUS, true),
            suspendCarBluetooth = p.getBoolean(KEY_SUSPEND_BT, false),
            clusterProjectionShape = shape,
            selectedClusterRoute = route,
            steeringWheelCallsEnabled = p.getBoolean(KEY_WHEEL_CALLS, true),
        )
    }

    fun save(context: Context, settings: CarPlaySettings) {
        prefs(context).edit()
            .putBoolean(KEY_INITIAL_SETUP_COMPLETED, settings.initialSetupCompleted)
            .putString(KEY_TRANSPORT_MODE, settings.transportMode.name)
            .putBoolean(KEY_AUTO_START, settings.autoStart)
            .putString(KEY_HOTSPOT_SSID, settings.hotspotSsid.trim())
            .putString(KEY_HOTSPOT_PASSPHRASE, settings.hotspotPassphrase)
            .putString(KEY_HOTSPOT_INTERFACE, settings.hotspotInterface.trim())
            .putString(KEY_SAME_LAN_HOST, settings.sameLanHost.trim())
            .putString(KEY_TARGET_BT_MAC, settings.targetBtMac.trim())
            .putString(KEY_TARGET_BT_NAME, settings.targetBtName.trim())
            .putBoolean(KEY_ASK_WHICH_DEVICE, settings.askWhichDevice)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putInt(KEY_DISPLAY_SCALE, settings.displayScalePercent.coerceIn(50, 160))
            .putInt(KEY_DISPLAY_FPS, if (settings.displayFps <= 30) 30 else 60)
            .putInt(KEY_WIDTH_MM, settings.displayWidthPhysicalMm.coerceIn(100, 500))
            .putBoolean(KEY_WEAK_DEVICE, settings.weakDeviceMode)
            .putBoolean(KEY_AUDIO_FOCUS, settings.audioFocusEnabled)
            .putBoolean(KEY_BUFFERED_AUDIO, settings.mainBufferedAudioEnabled)
            .putBoolean(KEY_MIC_ENABLED, settings.microphoneEnabled)
            .putBoolean(KEY_MIC_OPUS, settings.microphoneOpusEnabled)
            .putBoolean(KEY_SUSPEND_BT, settings.suspendCarBluetooth)
            .putString(KEY_CLUSTER_SHAPE, settings.clusterProjectionShape.key)
            .putString(KEY_CLUSTER_ROUTE, settings.selectedClusterRoute.name)
            .putBoolean(KEY_WHEEL_CALLS, settings.steeringWheelCallsEnabled)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
