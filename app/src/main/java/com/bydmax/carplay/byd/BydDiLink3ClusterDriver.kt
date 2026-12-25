package com.bydmax.carplay.byd

/**
 * Safe DiLink 3.0 `AutoContainer` cluster mode driver adapted from DiPlay 0.2.23
 * (`BydDiLink3ClusterMode` / `DiLink3ClusterModeSession`).
 *
 * Key safety guarantees:
 * - Strictly refuses execution when [profile] does not allow [BydClusterRoute.DILINK3_AUTOCONTAINER].
 * - Enforces a minimum inter-command delay of at least `1_100 ms` ([BydGenerationProfile.AUTOCONTAINER_MIN_STEP_DELAY_MS])
 *   during multi-step transitions (`16 -> 17` for half-screen projection, and `16 -> 35 -> 18` for display creation).
 * - Persists a recovery journal before any mode-changing binder call, and restores `STOCK` (`18`) on failure.
 * - Never executes `pm uninstall` or `pm disable` on `com.byd.carplay.ui`.
 */
class BydDiLink3ClusterDriver(
    private val profile: BydGenerationProfile,
    private val runShell: (String) -> String?,
    private val loadRecoveryPending: () -> Boolean,
    private val saveRecoveryPending: (Boolean) -> Boolean,
    private val sleepMs: (Long) -> Unit = Thread::sleep,
    stepDelayMs: Long = BydGenerationProfile.AUTOCONTAINER_MIN_STEP_DELAY_MS,
) {
    /** Guaranteed to be at least [BydGenerationProfile.AUTOCONTAINER_MIN_STEP_DELAY_MS]. */
    val effectiveStepDelayMs: Long = maxOf(stepDelayMs, BydGenerationProfile.AUTOCONTAINER_MIN_STEP_DELAY_MS)

    enum class Mode(val infoCode: Int, val entryCode: Int? = null) {
        /** Half-screen projection: requires sending full-screen (16) before half-screen (17). */
        PROJECTION(infoCode = 17, entryCode = 16),

        /** Full-screen projection. */
        FULL_PROJECTION(infoCode = 16),

        /** Simple navigation guidance card mode (for `com.example.amapservice`). */
        SIMPLE_NAVIGATION(infoCode = 39),

        /** Restore stock instrument cluster view. */
        STOCK(infoCode = 18);

        val command: String get() = autoContainerCommand(infoCode)
        val entryCommand: String? get() = entryCode?.let(::autoContainerCommand)
    }

    private var owned = false
    private var restorePending = false
    private var appliedMode: Mode? = null

    init {
        profile.requireAllowedRoute(BydClusterRoute.DILINK3_AUTOCONTAINER)
    }

    /** Restores the stock cluster mode if a previous process left the recovery journal pending. */
    fun recoverIfNeeded(): Boolean =
        if (restorePending || (!owned && loadRecoveryPending())) restoreStock() else true

    /** Applies [mode] using the safe journaled AutoContainer sequence. */
    fun apply(mode: Mode): Boolean {
        if (!recoverIfNeeded()) return false
        if (mode == Mode.STOCK) return restoreStock()
        if (appliedMode == mode && loadRecoveryPending()) return true
        if (!saveRecoveryPending(true)) return false
        owned = true

        val entry = mode.entryCommand
        if (entry == null) {
            val accepted = isBinderCallAccepted(runShell(mode.command))
            appliedMode = if (accepted) mode else null
            return accepted
        }

        val accepted = try {
            if (!isBinderCallAccepted(runShell(entry))) {
                false
            } else {
                sleepMs(effectiveStepDelayMs)
                isBinderCallAccepted(runShell(mode.command))
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        } catch (_: Exception) {
            false
        }

        appliedMode = if (accepted) mode else null
        if (!accepted) {
            runCatching { restoreStock() }
        }
        return accepted
    }

    /**
     * Runs the safe `16 -> (delay >= 1100ms) -> 35 -> (delay >= 1100ms) -> 18` display-creation
     * sequence used to materialize `fission_bg_xdjaVirtualSurface` on DiLink 3.0.
     */
    fun prepareVirtualDisplay(displayAlreadyPresent: () -> Boolean): Boolean {
        if (!recoverIfNeeded()) return false
        if (displayAlreadyPresent()) return true
        if (!saveRecoveryPending(true)) return false
        owned = true
        appliedMode = null

        var completed = 0
        try {
            for (code in listOf(16, 35)) {
                if (!isBinderCallAccepted(runShell(autoContainerCommand(code)))) break
                sleepMs(effectiveStepDelayMs)
                completed++
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Exception) {
            completed = 0
        } finally {
            runCatching { restoreStock() }
        }
        return completed == 2 && displayAlreadyPresent()
    }

    private fun restoreStock(): Boolean {
        if (!owned && !loadRecoveryPending()) return true
        restorePending = true
        if (!isBinderCallAccepted(runShell(Mode.STOCK.command))) return false
        if (!saveRecoveryPending(false)) return false
        owned = false
        restorePending = false
        appliedMode = null
        return true
    }

    companion object {
        const val DILINK3_VIRTUAL_DISPLAY = "fission_bg_xdjaVirtualSurface"

        fun autoContainerCommand(infoCode: Int): String =
            "service call AutoContainer 2 i32 1000 i32 $infoCode s16 \"\""

        /** True when `service call` returned a zero Parcel exception code. */
        fun isBinderCallAccepted(output: String?): Boolean {
            val body = output?.substringAfter("Parcel(", "")?.substringBefore('\'') ?: return false
            val firstWord = body.trim().split(Regex("\\s+")).firstOrNull() ?: return false
            return firstWord.length == 8 && firstWord.toLongOrNull(16) == 0L
        }
    }
}
