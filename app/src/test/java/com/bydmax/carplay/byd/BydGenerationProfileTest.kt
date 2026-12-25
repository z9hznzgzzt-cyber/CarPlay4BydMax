package com.bydmax.carplay.byd

import com.shilapi.xcertplay.DiLink51Firmware
import com.shilapi.xcertplay.hud.BydClusterNaviMode
import com.shilapi.xcertplay.hud.CarPlayCallCard
import com.shilapi.xcertplay.hud.CarPlayCallKeyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BydGenerationProfileTest {
    private val parcelOk = "Result: Parcel(00000000 '....')"
    private val parcelError = "Result: Parcel(ffffffff '....')"
    private val sampleUuid = "123e4567-e89b-12d3-a456-426614174000"

    @Test
    fun detectsDiLink3SongProAndControllerVersions() {
        val songPro = BydGenerationProfile.detect(
            product = "DiLink3.0",
            fingerprint = "BYD-AUTO/DiLink3.0/DiLink3.0:10/QKQ1.200830.002/13.1.22:user/release-keys",
            display = "13.1.22",
            sdkInt = 29,
            controllerVersion = "13.1.22.2409010.1",
            installedPackages = setOf(BydGenerationProfile.DILINK3_AMAP_PACKAGE),
        )
        assertEquals(BydGeneration.DILINK_3, songPro.generation)
        assertEquals(DetectionSource.SYSTEM_VERSION, songPro.source)
        assertEquals(BydClusterRoute.DILINK3_AUTOCONTAINER, songPro.defaultRoute)
        assertEquals(1_100L, songPro.autoContainerMinStepDelayMs)

        for (ver in listOf("13.1.0", "15.1.0", "18.1.0")) {
            val detected = BydGenerationProfile.detect(
                product = "generic_byd",
                fingerprint = "BYD-AUTO/IVI/IVI:10/QKQ1:user/release-keys",
                display = "build",
                sdkInt = 29,
                controllerVersion = ver,
            )
            assertEquals("Expected DILINK_3 for controller $ver", BydGeneration.DILINK_3, detected.generation)
            assertEquals(DetectionSource.CONTROLLER_VERSION, detected.source)
        }

        val packageHint = BydGenerationProfile.detect(
            product = "unknown",
            fingerprint = "vendor/model/device:10/QKQ1:user/release-keys",
            display = "build",
            sdkInt = 29,
            installedPackages = setOf(BydGenerationProfile.DILINK3_AMAP_PACKAGE),
        )
        assertEquals(BydGeneration.DILINK_3, packageHint.generation)
        assertEquals(DetectionSource.PACKAGE_HINT, packageHint.source)
    }

    @Test
    fun detectsDiLink4Platform21DiLink5AndGeneric() {
        val diLink4 = BydGenerationProfile.detect(
            product = "DiLink4.0",
            fingerprint = "BYD-AUTO/DiLink4.0/DiLink4.0:10/QKQ1:user/release-keys",
            display = "build",
            sdkInt = 29,
            controllerVersion = "16.1.10",
        )
        assertEquals(BydGeneration.DILINK_4, diLink4.generation)
        assertEquals(BydClusterRoute.DILINK4_XDJA_ADB, diLink4.defaultRoute)

        val diLink4ByController = BydGenerationProfile.detect(
            product = "IVI",
            fingerprint = "BYD-AUTO/IVI:10/QKQ1:user/release-keys",
            display = "build",
            sdkInt = 29,
            controllerVersion = "17.1.33",
        )
        assertEquals(BydGeneration.DILINK_4, diLink4ByController.generation)

        val platform21 = BydGenerationProfile.detect(
            product = "IVI",
            fingerprint = "BYD-AUTO/IVI:10/QKQ1:user/release-keys",
            display = "build",
            sdkInt = 29,
            controllerVersion = "21.1.0",
        )
        assertEquals(BydGeneration.PLATFORM_21, platform21.generation)
        assertEquals(BydClusterRoute.PLATFORM21_ADB, platform21.defaultRoute)

        val diLink51Verified = BydGenerationProfile.detect(
            product = "IVI",
            fingerprint = DiLink51Firmware.FINGERPRINT,
            display = "build",
            sdkInt = 33,
        )
        assertEquals(BydGeneration.DILINK_5, diLink51Verified.generation)
        assertEquals(DetectionSource.EXACT_FIRMWARE, diLink51Verified.source)
        assertTrue(diLink51Verified.isRouteAllowed(BydClusterRoute.DILINK5_STANDALONE_HUD))
        assertTrue(diLink51Verified.isRouteAllowed(BydClusterRoute.DILINK5_FISSION))

        val diLink5Heuristic = BydGenerationProfile.detect(
            product = "IVI",
            fingerprint = "BYD-AUTO/IVI/IVI:13/TP1A.999999.001/test:user/release-keys",
            display = "build",
            sdkInt = 33,
        )
        assertEquals(BydGeneration.DILINK_5, diLink5Heuristic.generation)
        assertEquals(DetectionSource.FINGERPRINT_HEURISTIC, diLink5Heuristic.source)
        assertFalse(diLink5Heuristic.isRouteAllowed(BydClusterRoute.DILINK5_STANDALONE_HUD))

        val generic = BydGenerationProfile.detect(
            product = "pixel",
            fingerprint = "google/husky/husky:15/AP3A:user/release-keys",
            display = "AP3A",
            sdkInt = 35,
        )
        assertEquals(BydGeneration.GENERIC, generic.generation)
        assertEquals(setOf(BydClusterRoute.NONE), generic.allowedRoutes)
    }

    @Test
    fun diLink3StrictlyBlocksDiLink4Platform21AndDiLink5Routes() {
        val profile = BydGenerationProfile.forGeneration(BydGeneration.DILINK_3, sdkInt = 29)
        val manager = BydClusterRouteManager(profile)

        val allowed = manager.availableRoutes()
        assertEquals(
            listOf(
                BydClusterRoute.NONE,
                BydClusterRoute.DILINK3_AUTOCONTAINER,
                BydClusterRoute.DILINK3_AMAP_SIMPLE_NAVI,
            ),
            allowed,
        )

        val forbidden = listOf(
            BydClusterRoute.DILINK4_XDJA_ADB,
            BydClusterRoute.PLATFORM21_ADB,
            BydClusterRoute.DILINK5_FISSION,
            BydClusterRoute.DILINK5_STANDALONE_HUD,
        )
        for (route in forbidden) {
            assertFalse("Route $route must be blocked on DILINK_3", profile.isRouteAllowed(route))
            assertThrowsIllegalArgument { manager.selectRoute(route) }
        }

        val fakeDump = """
            mBaseDisplayInfo=DisplayInfo{"fission_bg_xdjaVirtualSurface, displayId 5", uniqueId "virtual:1", real 1920 x 720, owner com.xdja.containerservice (uid 1000)}
        """.trimIndent()

        assertThrowsIllegalArgument {
            manager.resolveXdjaClusterDisplayId(BydClusterRoute.DILINK4_XDJA_ADB, fakeDump)
        }
        assertThrowsIllegalArgument {
            manager.resolveXdjaClusterDisplayId(BydClusterRoute.PLATFORM21_ADB, fakeDump)
        }
        assertThrowsIllegalArgument {
            manager.buildAdbClusterLaunchCommand(
                route = BydClusterRoute.DILINK4_XDJA_ADB,
                packageName = "com.bydmax.carplay",
                activityClass = "com.bydmax.carplay.ClusterActivity",
                displayId = 5,
                token = sampleUuid,
            )
        }
        assertThrowsIllegalArgument {
            manager.buildAdbClusterLaunchCommand(
                route = BydClusterRoute.PLATFORM21_ADB,
                packageName = "com.bydmax.carplay",
                activityClass = "com.bydmax.carplay.ClusterActivity",
                displayId = 5,
                token = sampleUuid,
            )
        }
        assertThrowsIllegalArgument {
            manager.selectDiLink5DisplayName(
                listOf(BydClusterRouteManager.DILINK5_FULL_LAYER),
                fullMap = true,
            )
        }
    }

    @Test
    fun diLink4Platform21AndDiLink5AllowOnlyTheirOwnRoutes() {
        val fakeDump = """
            mBaseDisplayInfo=DisplayInfo{"fission_bg_xdjaVirtualSurface, displayId 7", uniqueId "virtual:1", real 1920 x 720, owner com.xdja.containerservice (uid 1000)}
        """.trimIndent()

        val diLink4Manager = BydClusterRouteManager(BydGenerationProfile.forGeneration(BydGeneration.DILINK_4))
        assertEquals(7, diLink4Manager.resolveXdjaClusterDisplayId(BydClusterRoute.DILINK4_XDJA_ADB, fakeDump))
        assertEquals(
            "am start-activity --display 7 -f 0x18000000 -n com.bydmax.carplay/com.bydmax.carplay.ClusterActivity --es cluster_launch_token $sampleUuid",
            diLink4Manager.buildAdbClusterLaunchCommand(
                route = BydClusterRoute.DILINK4_XDJA_ADB,
                packageName = "com.bydmax.carplay",
                activityClass = "com.bydmax.carplay.ClusterActivity",
                displayId = 7,
                token = sampleUuid,
            ),
        )
        assertThrowsIllegalArgument { diLink4Manager.selectRoute(BydClusterRoute.DILINK3_AUTOCONTAINER) }
        assertThrowsIllegalArgument { diLink4Manager.selectRoute(BydClusterRoute.PLATFORM21_ADB) }

        val platform21Manager = BydClusterRouteManager(BydGenerationProfile.forGeneration(BydGeneration.PLATFORM_21))
        assertEquals(7, platform21Manager.resolveXdjaClusterDisplayId(BydClusterRoute.PLATFORM21_ADB, fakeDump))
        assertThrowsIllegalArgument { platform21Manager.selectRoute(BydClusterRoute.DILINK4_XDJA_ADB) }

        val diLink5Manager = BydClusterRouteManager(
            BydGenerationProfile.forGeneration(
                BydGeneration.DILINK_5,
                source = DetectionSource.EXACT_FIRMWARE,
                hudReceiverVerified = true,
            ),
        )
        val layers = listOf(
            BydClusterRouteManager.DILINK5_FULL_LAYER,
            BydClusterRouteManager.DILINK5_SIDE_LAYER,
        )
        assertEquals(
            BydClusterRouteManager.DILINK5_FULL_LAYER,
            diLink5Manager.selectDiLink5DisplayName(layers, fullMap = true),
        )
        assertEquals(
            BydClusterRouteManager.DILINK5_SIDE_LAYER,
            diLink5Manager.selectDiLink5DisplayName(layers, fullMap = false),
        )
        assertThrowsIllegalArgument { diLink5Manager.selectRoute(BydClusterRoute.DILINK3_AUTOCONTAINER) }
    }

    @Test
    fun diLink3AutoContainerEnforcesSafeSequenceAndMinDelay() {
        val commands = mutableListOf<String>()
        val delays = mutableListOf<Long>()
        var recoveryPending = false

        val driver = BydDiLink3ClusterDriver(
            profile = BydGenerationProfile.forGeneration(BydGeneration.DILINK_3, sdkInt = 29),
            runShell = { cmd ->
                commands.add(cmd)
                parcelOk
            },
            loadRecoveryPending = { recoveryPending },
            saveRecoveryPending = { pending ->
                recoveryPending = pending
                true
            },
            sleepMs = { delays.add(it) },
            // Even when a caller requests less than 1100 ms, the driver clamps to >= 1100 ms.
            stepDelayMs = 200L,
        )

        assertEquals(1_100L, driver.effectiveStepDelayMs)
        assertTrue(driver.apply(BydDiLink3ClusterDriver.Mode.PROJECTION))
        assertEquals(
            listOf(
                BydDiLink3ClusterDriver.autoContainerCommand(16),
                BydDiLink3ClusterDriver.autoContainerCommand(17),
            ),
            commands,
        )
        assertEquals(listOf(1_100L), delays)
        assertTrue(recoveryPending)

        // Switching back to STOCK clears the recovery journal.
        commands.clear()
        assertTrue(driver.apply(BydDiLink3ClusterDriver.Mode.STOCK))
        assertEquals(listOf(BydDiLink3ClusterDriver.autoContainerCommand(18)), commands)
        assertFalse(recoveryPending)
    }

    @Test
    fun diLink3AutoContainerCompensatesFailureWithStockRestore() {
        val commands = mutableListOf<String>()
        var recoveryPending = false

        val driver = BydDiLink3ClusterDriver(
            profile = BydGenerationProfile.forGeneration(BydGeneration.DILINK_3, sdkInt = 29),
            runShell = { cmd ->
                commands.add(cmd)
                if (cmd == BydDiLink3ClusterDriver.autoContainerCommand(17)) parcelError else parcelOk
            },
            loadRecoveryPending = { recoveryPending },
            saveRecoveryPending = { pending ->
                recoveryPending = pending
                true
            },
            sleepMs = {},
        )

        assertFalse(driver.apply(BydDiLink3ClusterDriver.Mode.PROJECTION))
        assertEquals(
            listOf(
                BydDiLink3ClusterDriver.autoContainerCommand(16),
                BydDiLink3ClusterDriver.autoContainerCommand(17),
                BydDiLink3ClusterDriver.autoContainerCommand(18),
            ),
            commands,
        )
        assertFalse(recoveryPending)
    }

    @Test
    fun diLink3PrepareVirtualDisplayUsesSafe16_35_18Sequence() {
        val commands = mutableListOf<String>()
        val delays = mutableListOf<Long>()
        var displayCreated = false
        var recoveryPending = false

        val driver = BydDiLink3ClusterDriver(
            profile = BydGenerationProfile.forGeneration(BydGeneration.DILINK_3, sdkInt = 29),
            runShell = { cmd ->
                commands.add(cmd)
                if (cmd == BydDiLink3ClusterDriver.autoContainerCommand(35)) displayCreated = true
                parcelOk
            },
            loadRecoveryPending = { recoveryPending },
            saveRecoveryPending = { pending ->
                recoveryPending = pending
                true
            },
            sleepMs = { delays.add(it) },
        )

        assertTrue(driver.prepareVirtualDisplay { displayCreated })
        assertEquals(
            listOf(
                BydDiLink3ClusterDriver.autoContainerCommand(16),
                BydDiLink3ClusterDriver.autoContainerCommand(35),
                BydDiLink3ClusterDriver.autoContainerCommand(18),
            ),
            commands,
        )
        assertEquals(listOf(1_100L, 1_100L), delays)
        assertFalse(recoveryPending)
    }

    @Test
    fun diLink3DriverCannotBeCreatedOnOtherGenerations() {
        for (gen in listOf(BydGeneration.DILINK_4, BydGeneration.PLATFORM_21, BydGeneration.DILINK_5, BydGeneration.GENERIC)) {
            assertThrowsIllegalArgument {
                BydDiLink3ClusterDriver(
                    profile = BydGenerationProfile.forGeneration(gen),
                    runShell = { parcelOk },
                    loadRecoveryPending = { false },
                    saveRecoveryPending = { true },
                )
            }
        }
    }

    @Test
    fun steeringWheelBridgeRespectsGenerationCapabilities() {
        val ringingCall = CarPlayCallCard(
            phase = CarPlayCallCard.Phase.RINGING,
            name = "Test",
        )

        val diLink3Wheel = BydSteeringWheelBridge(BydGenerationProfile.forGeneration(BydGeneration.DILINK_3))
        assertEquals(
            CarPlayCallKeyPolicy.Action.END,
            diLink3Wheel.onHangUpBroadcast(CarPlayCallKeyPolicy.KEYCODE_BYD_HANG_UP, ringingCall, sessionActive = true),
        )
        assertEquals(
            CarPlayCallKeyPolicy.Action.ANSWER,
            diLink3Wheel.onKeyEvent(CarPlayCallKeyPolicy.KEYCODE_BYD_DIAL_ANSWER, down = false, activeCall = ringingCall, sessionActive = true),
        )
        assertNull(diLink3Wheel.readClusterNaviMode { "Result: Parcel(00000000 00000003 '........')" })

        val diLink5Wheel = BydSteeringWheelBridge(BydGenerationProfile.forGeneration(BydGeneration.DILINK_5))
        assertEquals(
            CarPlayCallKeyPolicy.Action.PASS,
            diLink5Wheel.onHangUpBroadcast(CarPlayCallKeyPolicy.KEYCODE_BYD_HANG_UP, ringingCall, sessionActive = true),
        )
        assertEquals(
            BydClusterNaviMode.SMALL,
            diLink5Wheel.readClusterNaviMode { "Result: Parcel(00000000 00000003 '........')" },
        )
    }

    private fun assertThrowsIllegalArgument(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }
}
