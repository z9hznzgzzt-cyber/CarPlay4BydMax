package com.bydmax.carplay.byd

import java.util.UUID

/**
 * Coordinates cluster projection routes while strictly enforcing [BydGenerationProfile] isolation.
 *
 * - DiLink 3.0 (`DILINK_3`): only `AutoContainer` (safe >= 1100 ms sequence) and AMap simple navi.
 *   Explicitly rejects DiLink 4 (`DILINK4_XDJA_ADB`), Platform 21 (`PLATFORM21_ADB`), and DiLink 5 routes.
 * - DiLink 4.0 (`DILINK_4`): XDJA 1920x720 ADB display discovery and launch command builder.
 * - Platform 21 (`PLATFORM_21`): legacy ADB cluster task launch command builder.
 * - DiLink 5.0/5.1 (`DILINK_5`): fission shared-layer display selection (`_0` full / `_1` side)
 *   and standalone HUD receiver when exact firmware is verified.
 * - Generic (`GENERIC`): no BYD-specific cluster routes.
 *
 * Responsibility isolation: this class **never** invokes `pm uninstall` or `pm disable` on
 * `com.byd.carplay.ui` (owned exclusively by `com.bydmax.app`).
 */
class BydClusterRouteManager(
    val profile: BydGenerationProfile,
) {
    /** Routes available to expose in UI/IPC for this head unit. */
    fun availableRoutes(): List<BydClusterRoute> =
        BydClusterRoute.entries.filter(profile::isRouteAllowed)

    /** Validates and selects [route], throwing [IllegalArgumentException] if blocked on [profile]. */
    fun selectRoute(route: BydClusterRoute): BydClusterRoute = profile.requireAllowedRoute(route)

    /** Builds a DiLink 3.0 AutoContainer driver (throws if [profile] is not `DILINK_3`). */
    fun createDiLink3Driver(
        runShell: (String) -> String?,
        loadRecoveryPending: () -> Boolean,
        saveRecoveryPending: (Boolean) -> Boolean,
        sleepMs: (Long) -> Unit = Thread::sleep,
        stepDelayMs: Long = BydGenerationProfile.AUTOCONTAINER_MIN_STEP_DELAY_MS,
    ): BydDiLink3ClusterDriver = BydDiLink3ClusterDriver(
        profile = profile,
        runShell = runShell,
        loadRecoveryPending = loadRecoveryPending,
        saveRecoveryPending = saveRecoveryPending,
        sleepMs = sleepMs,
        stepDelayMs = stepDelayMs,
    )

    /**
     * Parses the DiLink 4.0 / Platform 21 1920x720 `com.xdja.containerservice` projection display ID
     * from a `dumpsys display` output. Strictly rejected on `DILINK_3`, `DILINK_5`, and `GENERIC`.
     */
    fun resolveXdjaClusterDisplayId(
        route: BydClusterRoute,
        dumpsysDisplay: String,
    ): Int? {
        require(route == BydClusterRoute.DILINK4_XDJA_ADB || route == BydClusterRoute.PLATFORM21_ADB) {
            "Route $route does not use XDJA ADB display resolution"
        }
        profile.requireAllowedRoute(route)

        val matches = dumpsysDisplay.lineSequence().mapNotNull { line ->
            if (!line.contains("mBaseDisplayInfo=DisplayInfo{\"$XDJA_DISPLAY_NAME, displayId ") ||
                !XDJA_GEOMETRY_REGEX.containsMatchIn(line) ||
                !line.contains("owner com.xdja.containerservice (uid 1000)")
            ) {
                return@mapNotNull null
            }
            DISPLAY_ID_REGEX.find(line)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
        }.distinct().toList()
        return matches.singleOrNull()
    }

    /**
     * Builds the ADB `am start-activity` command for DiLink 4.0 / Platform 21 cluster projection.
     * Strictly rejected on `DILINK_3`, `DILINK_5`, and `GENERIC`.
     */
    fun buildAdbClusterLaunchCommand(
        route: BydClusterRoute,
        packageName: String,
        activityClass: String,
        displayId: Int,
        token: String,
    ): String {
        require(route == BydClusterRoute.DILINK4_XDJA_ADB || route == BydClusterRoute.PLATFORM21_ADB) {
            "Route $route does not support ADB cluster activity launch"
        }
        profile.requireAllowedRoute(route)
        require(displayId > 0) { "displayId must be positive" }
        require(PACKAGE_REGEX.matches(packageName)) { "Invalid package name: $packageName" }
        require(ACTIVITY_REGEX.matches(activityClass)) { "Invalid activity class: $activityClass" }
        require(runCatching { UUID.fromString(token).toString() == token }.getOrDefault(false)) {
            "Launch token must be a canonical UUID"
        }
        return "am start-activity --display $displayId -f 0x18000000 " +
            "-n $packageName/$activityClass --es cluster_launch_token $token"
    }

    /**
     * Selects the DiLink 5.0 / 5.1 fission projection display name.
     * Strictly rejected on non-DiLink-5 generations.
     */
    fun selectDiLink5DisplayName(
        availableDisplayNames: List<String>,
        fullMap: Boolean,
    ): String? {
        profile.requireAllowedRoute(BydClusterRoute.DILINK5_FISSION)
        val exactVerified = profile.source == DetectionSource.EXACT_FIRMWARE
        if (exactVerified) {
            val target = if (fullMap) DILINK5_FULL_LAYER else DILINK5_SIDE_LAYER
            return target.takeIf { it in availableDisplayNames }
        }
        return availableDisplayNames.firstOrNull { it == DILINK5_BASE_LAYER }
            ?: availableDisplayNames.firstOrNull { it.contains(DILINK5_BASE_LAYER) && it.endsWith("_0") }
            ?: availableDisplayNames.firstOrNull { it.contains(DILINK5_BASE_LAYER) }
    }

    companion object {
        const val XDJA_DISPLAY_NAME = "fission_bg_xdjaVirtualSurface"
        const val DILINK5_BASE_LAYER = "fission_bg_XDJAScreenProjection"
        const val DILINK5_FULL_LAYER = "shared_${DILINK5_BASE_LAYER}_0"
        const val DILINK5_SIDE_LAYER = "shared_${DILINK5_BASE_LAYER}_1"

        private val XDJA_GEOMETRY_REGEX = Regex("\\breal 1920 x 720\\b")
        private val DISPLAY_ID_REGEX = Regex("displayId (\\d+)\"")
        private val PACKAGE_REGEX = Regex("[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)+")
        private val ACTIVITY_REGEX = Regex("[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)*")
    }
}
