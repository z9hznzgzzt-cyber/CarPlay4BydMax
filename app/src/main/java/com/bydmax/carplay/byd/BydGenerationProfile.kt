package com.bydmax.carplay.byd

import android.content.Context
import android.os.Build
import com.shilapi.xcertplay.DiLink51Firmware

/**
 * BYD head-unit generation detected from build metadata, firmware version, and installed packages.
 * Covers DiLink 3.0, DiLink 4.0, Platform 21, DiLink 5.0/5.1, and a generic Android fallback.
 */
enum class BydGeneration(val key: String) {
    DILINK_3("dilink3"),
    DILINK_4("dilink4"),
    PLATFORM_21("platform21"),
    DILINK_5("dilink5"),
    GENERIC("generic"),
}

/** Cluster / HUD projection routes supported across BYD generations. */
enum class BydClusterRoute {
    NONE,
    DILINK3_AUTOCONTAINER,
    DILINK3_AMAP_SIMPLE_NAVI,
    DILINK4_XDJA_ADB,
    PLATFORM21_ADB,
    DILINK5_FISSION,
    DILINK5_STANDALONE_HUD,
}

/** High-level BYD capabilities gated per detected head-unit generation. */
enum class BydCapability {
    CLUSTER_AUTOCONTAINER,
    CLUSTER_AMAP_SIMPLE_NAVI,
    CLUSTER_XDJA_ADB_ROUTE,
    CLUSTER_PLATFORM21_ROUTE,
    CLUSTER_FISSION_LAYERS,
    STANDALONE_HUD_RECEIVER,
    WHEEL_CALL_KEY_BROADCAST,
    WHEEL_NAVI_MODE_READ,
    PROJECTION_SHAPE_SWITCH,
}

/** Confidence source for a [BydGenerationProfile] detection result. */
enum class DetectionSource {
    EXACT_FIRMWARE,
    SYSTEM_VERSION,
    CONTROLLER_VERSION,
    PACKAGE_HINT,
    FINGERPRINT_HEURISTIC,
    NONE,
}

/**
 * Immutable profile describing the detected BYD generation, its allowed cluster routes,
 * and its supported capabilities.
 *
 * Route isolation prevents dangerous cross-generation routes (for example, DiLink 4 / Platform 21
 * ADB cluster launches on a DiLink 3.0 head unit, which can break or blank the instrument cluster).
 */
data class BydGenerationProfile(
    val generation: BydGeneration,
    val source: DetectionSource,
    val evidence: String?,
    val sdkInt: Int,
    val allowedRoutes: Set<BydClusterRoute>,
    val capabilities: Set<BydCapability>,
    val autoContainerMinStepDelayMs: Long = AUTOCONTAINER_MIN_STEP_DELAY_MS,
) {
    /** Returns true only when [route] is compatible with this head-unit generation. */
    fun isRouteAllowed(route: BydClusterRoute): Boolean = route in allowedRoutes

    /** Filters [routes] to keep only entries compatible with this generation. */
    fun filterAllowedRoutes(routes: Iterable<BydClusterRoute>): List<BydClusterRoute> =
        routes.filter(::isRouteAllowed)

    /** Throws [IllegalArgumentException] when [route] is blocked on this generation. */
    fun requireAllowedRoute(route: BydClusterRoute): BydClusterRoute {
        require(isRouteAllowed(route)) {
            "Cluster route $route is blocked on $generation (allowed: $allowedRoutes)"
        }
        return route
    }

    /** Returns true when [capability] is supported on this generation. */
    fun supports(capability: BydCapability): Boolean = capability in capabilities

    /** Primary default route for this generation. */
    val defaultRoute: BydClusterRoute
        get() = when (generation) {
            BydGeneration.DILINK_3 -> BydClusterRoute.DILINK3_AUTOCONTAINER
            BydGeneration.DILINK_4 -> BydClusterRoute.DILINK4_XDJA_ADB
            BydGeneration.PLATFORM_21 -> BydClusterRoute.PLATFORM21_ADB
            BydGeneration.DILINK_5 -> if (BydClusterRoute.DILINK5_STANDALONE_HUD in allowedRoutes) {
                BydClusterRoute.DILINK5_STANDALONE_HUD
            } else {
                BydClusterRoute.DILINK5_FISSION
            }
            BydGeneration.GENERIC -> BydClusterRoute.NONE
        }

    companion object {
        /** Safe minimum delay between consecutive DiLink 3 AutoContainer binder calls. */
        const val AUTOCONTAINER_MIN_STEP_DELAY_MS: Long = 1_100L

        const val DILINK3_AMAP_PACKAGE = "com.example.amapservice"
        const val BYD_AMAP_PACKAGE = "com.byd.amapservice"
        private const val CONTROLLER_VERSION_PROPERTY = "apps.setting.product.outswver"
        private val DILINK_VERSION_REGEX = Regex("""DiLink\s*([345])(?:\.\d+)?""", RegexOption.IGNORE_CASE)
        private val PLATFORM_21_REGEX = Regex("""platform[\s_-]*21""", RegexOption.IGNORE_CASE)

        fun forGeneration(
            generation: BydGeneration,
            source: DetectionSource = DetectionSource.NONE,
            evidence: String? = null,
            sdkInt: Int = Build.VERSION.SDK_INT,
            hudReceiverVerified: Boolean = false,
        ): BydGenerationProfile = when (generation) {
            BydGeneration.DILINK_3 -> BydGenerationProfile(
                generation = BydGeneration.DILINK_3,
                source = source,
                evidence = evidence,
                sdkInt = sdkInt,
                // Strictly block DILINK4_XDJA_ADB, PLATFORM21_ADB, DILINK5_FISSION, and STANDALONE_HUD.
                allowedRoutes = setOf(
                    BydClusterRoute.NONE,
                    BydClusterRoute.DILINK3_AUTOCONTAINER,
                    BydClusterRoute.DILINK3_AMAP_SIMPLE_NAVI,
                ),
                capabilities = setOf(
                    BydCapability.CLUSTER_AUTOCONTAINER,
                    BydCapability.CLUSTER_AMAP_SIMPLE_NAVI,
                    BydCapability.WHEEL_CALL_KEY_BROADCAST,
                    BydCapability.PROJECTION_SHAPE_SWITCH,
                ),
                autoContainerMinStepDelayMs = AUTOCONTAINER_MIN_STEP_DELAY_MS,
            )

            BydGeneration.DILINK_4 -> BydGenerationProfile(
                generation = BydGeneration.DILINK_4,
                source = source,
                evidence = evidence,
                sdkInt = sdkInt,
                allowedRoutes = setOf(
                    BydClusterRoute.NONE,
                    BydClusterRoute.DILINK4_XDJA_ADB,
                ),
                capabilities = setOf(
                    BydCapability.CLUSTER_XDJA_ADB_ROUTE,
                    BydCapability.WHEEL_NAVI_MODE_READ,
                ),
            )

            BydGeneration.PLATFORM_21 -> BydGenerationProfile(
                generation = BydGeneration.PLATFORM_21,
                source = source,
                evidence = evidence,
                sdkInt = sdkInt,
                allowedRoutes = setOf(
                    BydClusterRoute.NONE,
                    BydClusterRoute.PLATFORM21_ADB,
                ),
                capabilities = setOf(
                    BydCapability.CLUSTER_PLATFORM21_ROUTE,
                    BydCapability.WHEEL_NAVI_MODE_READ,
                ),
            )

            BydGeneration.DILINK_5 -> BydGenerationProfile(
                generation = BydGeneration.DILINK_5,
                source = source,
                evidence = evidence,
                sdkInt = sdkInt,
                allowedRoutes = buildSet {
                    add(BydClusterRoute.NONE)
                    add(BydClusterRoute.DILINK5_FISSION)
                    if (hudReceiverVerified) add(BydClusterRoute.DILINK5_STANDALONE_HUD)
                },
                capabilities = buildSet {
                    add(BydCapability.CLUSTER_FISSION_LAYERS)
                    add(BydCapability.WHEEL_NAVI_MODE_READ)
                    if (hudReceiverVerified) add(BydCapability.STANDALONE_HUD_RECEIVER)
                },
            )

            BydGeneration.GENERIC -> BydGenerationProfile(
                generation = BydGeneration.GENERIC,
                source = source,
                evidence = evidence,
                sdkInt = sdkInt,
                allowedRoutes = setOf(BydClusterRoute.NONE),
                capabilities = emptySet(),
            )
        }

        /**
         * Pure detection helper suitable for unit testing without Android framework mocks.
         */
        fun detect(
            product: String?,
            fingerprint: String?,
            display: String?,
            sdkInt: Int,
            controllerVersion: String? = null,
            installedPackages: Set<String> = emptySet(),
        ): BydGenerationProfile {
            val normalizedFingerprint = fingerprint?.trim().orEmpty()

            // 1. Exact DiLink 5.1 firmware builds verified in DiPlay.
            if (normalizedFingerprint.isNotEmpty() && DiLink51Firmware.supported(normalizedFingerprint)) {
                return forGeneration(
                    generation = BydGeneration.DILINK_5,
                    source = DetectionSource.EXACT_FIRMWARE,
                    evidence = normalizedFingerprint,
                    sdkInt = sdkInt,
                    hudReceiverVerified = DiLink51Firmware.hudReceiverSupported(normalizedFingerprint),
                )
            }

            // 2. Explicit Platform 21 markers in build fields.
            for (value in listOf(product, fingerprint, display)) {
                if (value != null && PLATFORM_21_REGEX.containsMatchIn(value)) {
                    return forGeneration(
                        generation = BydGeneration.PLATFORM_21,
                        source = DetectionSource.SYSTEM_VERSION,
                        evidence = value,
                        sdkInt = sdkInt,
                    )
                }
            }

            // 3. Explicit DiLink 3/4/5 markers in build fields.
            for (value in listOf(product, fingerprint, display)) {
                val match = value?.let(DILINK_VERSION_REGEX::find) ?: continue
                val generation = when (match.groupValues[1]) {
                    "3" -> BydGeneration.DILINK_3
                    "4" -> BydGeneration.DILINK_4
                    else -> BydGeneration.DILINK_5
                }
                return forGeneration(
                    generation = generation,
                    source = DetectionSource.SYSTEM_VERSION,
                    evidence = value,
                    sdkInt = sdkInt,
                )
            }

            // 4. Controller major version (`apps.setting.product.outswver`).
            controllerVersion?.trim()?.takeIf { it.isNotEmpty() }?.let { version ->
                val major = version.substringBefore('.').toIntOrNull()
                val generation = when (major) {
                    13, 15, 18 -> BydGeneration.DILINK_3
                    16, 17 -> BydGeneration.DILINK_4
                    21 -> BydGeneration.PLATFORM_21
                    23, 34, 57, 59 -> BydGeneration.DILINK_5
                    else -> null
                }
                if (generation != null) {
                    return forGeneration(
                        generation = generation,
                        source = DetectionSource.CONTROLLER_VERSION,
                        evidence = version,
                        sdkInt = sdkInt,
                    )
                }
            }

            // 5. DiLink 3 AMap package hint (Android 10 / API 29 or older).
            if (DILINK3_AMAP_PACKAGE in installedPackages && sdkInt <= Build.VERSION_CODES.Q) {
                return forGeneration(
                    generation = BydGeneration.DILINK_3,
                    source = DetectionSource.PACKAGE_HINT,
                    evidence = DILINK3_AMAP_PACKAGE,
                    sdkInt = sdkInt,
                )
            }

            // 6. Generic BYD IVI Android 13+ heuristic -> DiLink 5.
            if (normalizedFingerprint.startsWith("BYD-AUTO/IVI/") && sdkInt >= Build.VERSION_CODES.TIRAMISU) {
                return forGeneration(
                    generation = BydGeneration.DILINK_5,
                    source = DetectionSource.FINGERPRINT_HEURISTIC,
                    evidence = normalizedFingerprint,
                    sdkInt = sdkInt,
                )
            }

            return forGeneration(
                generation = BydGeneration.GENERIC,
                source = DetectionSource.NONE,
                evidence = normalizedFingerprint.ifEmpty { null },
                sdkInt = sdkInt,
            )
        }

        /** Detects the running Android device's BYD generation profile. */
        fun detect(context: Context): BydGenerationProfile {
            val installed = buildSet {
                listOf(DILINK3_AMAP_PACKAGE, BYD_AMAP_PACKAGE).forEach { pkg ->
                    val present = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
                    if (present) add(pkg)
                }
            }
            return detect(
                product = Build.PRODUCT,
                fingerprint = Build.FINGERPRINT,
                display = Build.DISPLAY,
                sdkInt = Build.VERSION.SDK_INT,
                controllerVersion = readControllerVersion(),
                installedPackages = installed,
            )
        }

        private fun readControllerVersion(): String? = runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            val method = cls.getMethod("get", String::class.java, String::class.java)
            method.invoke(null, CONTROLLER_VERSION_PROPERTY, "")?.toString()
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }
}
