package com.bydmax.carplay.ipc

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteCallbackList
import android.os.RemoteException
import android.util.Log
import android.view.Surface
import com.bydmax.carplay.session.CarPlaySessionManager
import com.bydmax.carplay.session.HealthWarning
import com.bydmax.carplay.session.NowPlayingSnapshot
import com.bydmax.carplay.session.SessionSnapshot
import com.bydmax.carplay.session.TransportMode
import com.bydmax.carplay.session.TurnSnapshot
import com.bydmax.carplay.ui.CarPlayMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Signature-protected AIDL bridge service (`ICarPlayBridgeV1`) for `BYD Max 0.7.7+`.
 *
 * - Enforces `com.bydmax.permission.CARPLAY_BRIDGE` (`signature`) in manifest AND verifies caller
 *   certificate SHA-256 on every Binder call via [CallerSignatureVerifier].
 * - Uses [RemoteCallbackList] plus explicit [IBinder.DeathRecipient] cleanup to prevent dead-client leaks.
 * - Never executes `pm uninstall` or `pm disable` on `com.byd.carplay.ui`.
 */
class CarPlayBridgeService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val callbacks = RemoteCallbackList<ICarPlayBridgeCallbackV1>()
    private val deathRecipients = ConcurrentHashMap<IBinder, IBinder.DeathRecipient>()

    private lateinit var sessionManager: CarPlaySessionManager
    private lateinit var callerVerifier: CallerSignatureVerifier
    private val lastWarningTimestamps = ConcurrentHashMap<String, Long>()

    private val binder = object : ICarPlayBridgeV1.Stub() {
        override fun getProtocolVersion(): Int {
            callerVerifier.enforceCallerAuthorized()
            return BridgeContractV1.PROTOCOL_VERSION
        }

        override fun getCapabilities(): Bundle {
            callerVerifier.enforceCallerAuthorized()
            return BridgeContractV1.capabilitiesBundle(sessionManager.profile)
        }

        override fun getCurrentSessionState(): Bundle {
            callerVerifier.enforceCallerAuthorized()
            return BridgeContractV1.sessionBundle(sessionManager.session.value)
        }

        override fun getConfig(): Bundle {
            callerVerifier.enforceCallerAuthorized()
            return BridgeContractV1.configBundle(sessionManager.settings.value)
        }

        override fun applyConfig(config: Bundle?): Boolean {
            callerVerifier.enforceCallerAuthorized()
            if (config == null) return false
            val merged = BridgeContractV1.parseConfig(config, base = sessionManager.settings.value)
            return sessionManager.applyConfigFromIpc(merged)
        }

        override fun registerCallback(callback: ICarPlayBridgeCallbackV1?) {
            callerVerifier.enforceCallerAuthorized()
            if (callback == null) return
            val remote = callback.asBinder()
            callbacks.register(callback)
            val recipient = IBinder.DeathRecipient {
                Log.i(TAG, "Bridge callback binder died; cleaning up")
                cleanupCallback(callback, remote)
            }
            if (runCatching { remote.linkToDeath(recipient, 0) }.isSuccess) {
                deathRecipients.put(remote, recipient)?.let { old ->
                    runCatching { remote.unlinkToDeath(old, 0) }
                }
            }
            // Push initial state immediately to the newly attached caller.
            dispatchSafe(callback) {
                it.onSessionStateChanged(BridgeContractV1.sessionBundle(sessionManager.session.value))
            }
        }

        override fun unregisterCallback(callback: ICarPlayBridgeCallbackV1?) {
            callerVerifier.enforceCallerAuthorized()
            if (callback == null) return
            cleanupCallback(callback, callback.asBinder())
        }

        override fun openMainDisplay(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return launchMainActivity(openSettings = false)
        }

        override fun openSettings(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return launchMainActivity(openSettings = true)
        }

        override fun connect(transportMode: Int): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.connect(TransportMode.fromCode(transportMode))
        }

        override fun disconnect(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.disconnect()
        }

        override fun prepareHandoverToStock(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.prepareHandoverToStock()
        }

        override fun setClusterTarget(target: Bundle?): Boolean {
            callerVerifier.enforceCallerAuthorized()
            val spec = BridgeContractV1.parseClusterTarget(target)
            return sessionManager.setClusterTarget(spec)
        }

        override fun releaseClusterTarget(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.releaseClusterTarget()
        }

        override fun hasPendingReconnectChanges(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.hasPendingReconnectChanges()
        }

        override fun reconnectSession(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.reconnectSession()
        }

        override fun setClusterSurface(surface: Surface?, widthPx: Int, heightPx: Int, dpi: Int): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.setClusterSurface(surface, widthPx, heightPx, dpi)
        }

        override fun clearClusterSurface(): Boolean {
            callerVerifier.enforceCallerAuthorized()
            return sessionManager.clearClusterSurface()
        }
    }

    override fun onCreate() {
        super.onCreate()
        sessionManager = CarPlaySessionManager.getInstance(this)
        callerVerifier = CallerSignatureVerifier(this)
        observeSessionStreams()
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action != BridgeContractV1.BIND_ACTION) return null
        return binder
    }

    override fun onDestroy() {
        serviceScope.cancel()
        deathRecipients.forEach { (remote, recipient) ->
            runCatching { remote.unlinkToDeath(recipient, 0) }
        }
        deathRecipients.clear()
        callbacks.kill()
        super.onDestroy()
    }

    private fun observeSessionStreams() {
        serviceScope.launch {
            sessionManager.session.collectLatest(::broadcastSessionState)
        }
        serviceScope.launch {
            sessionManager.turn.collectLatest(::broadcastTurn)
        }
        serviceScope.launch {
            sessionManager.nowPlaying.collectLatest(::broadcastNowPlaying)
        }
        serviceScope.launch {
            sessionManager.warnings.collectLatest(::broadcastWarnings)
        }
    }

    private fun broadcastSessionState(snapshot: SessionSnapshot) {
        val bundle = BridgeContractV1.sessionBundle(snapshot)
        broadcast { it.onSessionStateChanged(bundle) }
    }

    private fun broadcastTurn(snapshot: TurnSnapshot) {
        val bundle = BridgeContractV1.turnBundle(snapshot)
        broadcast { it.onTurnMetadata(bundle) }
    }

    private fun broadcastNowPlaying(snapshot: NowPlayingSnapshot) {
        val bundle = BridgeContractV1.nowPlayingBundle(snapshot)
        broadcast { it.onNowPlayingChanged(bundle) }
    }

    private fun broadcastWarnings(warnings: List<HealthWarning>) {
        val activeCodes = warnings.map { it.code.name }.toSet()
        lastWarningTimestamps.keys.retainAll(activeCodes)
        for (warning in warnings) {
            val prev = lastWarningTimestamps.put(warning.code.name, warning.timestampMs)
            if (prev == warning.timestampMs) continue
            val bundle = BridgeContractV1.warningBundle(warning)
            broadcast { it.onHealthWarning(bundle) }
        }
    }

    private fun broadcast(deliver: (ICarPlayBridgeCallbackV1) -> Unit) {
        val count = callbacks.beginBroadcast()
        try {
            for (i in 0 until count) {
                val callback = callbacks.getBroadcastItem(i)
                dispatchSafe(callback, deliver)
            }
        } finally {
            callbacks.finishBroadcast()
        }
    }

    private fun dispatchSafe(
        callback: ICarPlayBridgeCallbackV1,
        deliver: (ICarPlayBridgeCallbackV1) -> Unit,
    ) {
        try {
            deliver(callback)
        } catch (_: DeadObjectException) {
            cleanupCallback(callback, callback.asBinder())
        } catch (error: RemoteException) {
            Log.w(TAG, "oneway bridge callback failed", error)
        }
    }

    private fun cleanupCallback(callback: ICarPlayBridgeCallbackV1, remote: IBinder) {
        callbacks.unregister(callback)
        deathRecipients.remove(remote)?.let { recipient ->
            runCatching { remote.unlinkToDeath(recipient, 0) }
        }
    }

    private fun launchMainActivity(openSettings: Boolean): Boolean = runCatching {
        val intent = Intent(this, CarPlayMainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(CarPlayMainActivity.EXTRA_OPEN_SETTINGS, openSettings)
        }
        startActivity(intent)
        true
    }.getOrDefault(false)

    companion object {
        private const val TAG = "CarPlayBridgeService"
    }
}
