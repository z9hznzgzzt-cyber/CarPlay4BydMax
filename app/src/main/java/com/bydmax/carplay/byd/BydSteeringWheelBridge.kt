package com.bydmax.carplay.byd

import com.shilapi.xcertplay.hud.BydClusterNaviMode
import com.shilapi.xcertplay.hud.CarPlayCallCard
import com.shilapi.xcertplay.hud.CarPlayCallKeyPolicy

/**
 * Unified adapter for BYD steering-wheel call keys and cluster navigation mode reads.
 * Delegates protocol policies to `:shared` (`CarPlayCallKeyPolicy` and `BydClusterNaviMode`)
 * while gating generation-specific capabilities via [BydGenerationProfile].
 */
class BydSteeringWheelBridge(
    private val profile: BydGenerationProfile,
) {
    /**
     * Handles a direct Android `KeyEvent` key code while a CarPlay session/call is active.
     * On DiLink 3.0, dial/answer (313) arrives here, while hang-up (314) and multifunction (309)
     * arrive through [onHangUpBroadcast].
     */
    fun onKeyEvent(
        keyCode: Int,
        down: Boolean,
        activeCall: CarPlayCallCard?,
        sessionActive: Boolean,
    ): CarPlayCallKeyPolicy.Action =
        CarPlayCallKeyPolicy.onKey(keyCode, down, activeCall, sessionActive)

    /**
     * Handles BYD's `com.byd.btcall.action.CLOSE_BLUETOOTHSETTING` broadcast used on DiLink 3.0.
     * Returns [CarPlayCallKeyPolicy.Action.PASS] on generations that do not advertise the capability.
     */
    fun onHangUpBroadcast(
        keyCode: Int,
        activeCall: CarPlayCallCard?,
        sessionActive: Boolean,
    ): CarPlayCallKeyPolicy.Action {
        if (!profile.supports(BydCapability.WHEEL_CALL_KEY_BROADCAST)) {
            return CarPlayCallKeyPolicy.Action.PASS
        }
        return CarPlayCallKeyPolicy.onHangUpBroadcast(keyCode, activeCall, sessionActive)
    }

    /**
     * Reads the steering-wheel cluster navigation mode (`INSTRUMENT_NAVI_TYPE`) via the supplied
     * ADB shell runner. Returns null on DiLink 3.0 / Generic where the DiLink 4/5 property is absent.
     */
    fun readClusterNaviMode(runShell: (String) -> String?): BydClusterNaviMode? {
        if (!profile.supports(BydCapability.WHEEL_NAVI_MODE_READ)) return null
        return BydClusterNaviMode.parseRead(runShell(BydClusterNaviMode.READ_COMMAND))
    }

    companion object {
        const val ACTION_BYD_HANG_UP: String = CarPlayCallKeyPolicy.ACTION_BYD_HANG_UP
        const val EXTRA_KEYCODE: String = CarPlayCallKeyPolicy.EXTRA_KEYCODE
    }
}
