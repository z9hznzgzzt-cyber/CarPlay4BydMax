package com.bydmax.carplay.ipc

import com.bydmax.carplay.byd.BydClusterRoute
import com.bydmax.carplay.byd.BydGeneration
import com.bydmax.carplay.byd.BydGenerationProfile
import com.bydmax.carplay.session.AppThemeMode
import com.bydmax.carplay.session.CarPlayReconnectPolicy
import com.bydmax.carplay.session.CarPlaySettings
import com.bydmax.carplay.session.ClusterProjectionShape
import com.bydmax.carplay.session.ClusterTargetSpec
import com.bydmax.carplay.session.DockPosition
import com.bydmax.carplay.session.HealthWarning
import com.bydmax.carplay.session.HealthWarningCode
import com.bydmax.carplay.session.NowPlayingSnapshot
import com.bydmax.carplay.session.PhysicalWidthMode
import com.bydmax.carplay.session.SessionSnapshot
import com.bydmax.carplay.session.SessionState
import com.bydmax.carplay.session.TransportMode
import com.bydmax.carplay.session.TurnSnapshot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPlayBridgeContractTest {
    @Test
    fun serializesCapabilitiesSessionTurnAndWarning() {
        val profile = BydGenerationProfile.forGeneration(BydGeneration.DILINK_3, sdkInt = 29)
        val caps = BridgeContractV1.capabilitiesToMap(profile)
        assertEquals(BridgeContractV1.PROTOCOL_VERSION, caps[BridgeContractV1.KEY_PROTOCOL_VERSION])
        assertEquals("DILINK_3", caps[BridgeContractV1.KEY_GENERATION])
        assertEquals(true, caps[BridgeContractV1.KEY_SUPPORTS_CLUSTER_TARGET])
        assertEquals(true, caps[BridgeContractV1.KEY_SUPPORTS_SAFE_INSETS])
        assertEquals(1_100L, caps[BridgeContractV1.KEY_AUTOCONTAINER_MIN_DELAY_MS])
        @Suppress("UNCHECKED_CAST")
        val routes = caps[BridgeContractV1.KEY_ALLOWED_ROUTES] as List<String>
        assertTrue("DILINK3_AUTOCONTAINER" in routes)
        assertFalse("DILINK4_XDJA_ADB" in routes)
        assertFalse("PLATFORM21_ADB" in routes)

        val session = BridgeContractV1.sessionToMap(
            SessionSnapshot(
                state = SessionState.CONNECTED,
                transport = TransportMode.USB,
                phoneName = "iPhone 15 Pro",
                mainDisplayActive = true,
                clusterActive = true,
                statusDetail = "CarPlay ativo",
            ),
        )
        assertEquals("CONNECTED", session[BridgeContractV1.KEY_SESSION_STATE])
        assertEquals(SessionState.CONNECTED.code, session[BridgeContractV1.KEY_SESSION_STATE_CODE])
        assertEquals("USB", session[BridgeContractV1.KEY_TRANSPORT_MODE])
        assertEquals("iPhone 15 Pro", session[BridgeContractV1.KEY_PHONE_NAME])
        assertEquals(true, session[BridgeContractV1.KEY_MAIN_DISPLAY_ACTIVE])
        assertEquals(true, session[BridgeContractV1.KEY_CLUSTER_ACTIVE])

        val turn = BridgeContractV1.turnToMap(
            TurnSnapshot(
                active = true,
                maneuverCode = 2,
                roundaboutExit = 3,
                currentRoad = "Av. Brasil",
                nextRoad = "Rua A",
                distanceMeters = 250,
                etaEpochSeconds = 1_700_000_000L,
                remainingSeconds = 600,
                remainingMeters = 4500,
            ),
        )
        assertEquals(true, turn[BridgeContractV1.KEY_TURN_ACTIVE])
        assertEquals(250, turn[BridgeContractV1.KEY_TURN_DISTANCE_METERS])
        assertEquals("Rua A", turn[BridgeContractV1.KEY_TURN_NEXT_ROAD])

        val warning = BridgeContractV1.warningToMap(
            HealthWarning(HealthWarningCode.MFI_MISSING, "MFi ausente", timestampMs = 42L),
        )
        assertEquals("MFI_MISSING", warning[BridgeContractV1.KEY_WARNING_CODE])
        assertEquals("MFi ausente", warning[BridgeContractV1.KEY_WARNING_MESSAGE])
        assertEquals(42L, warning[BridgeContractV1.KEY_WARNING_TIMESTAMP_MS])
    }

    @Test
    fun enforces64KbCapForArtworkJpeg() {
        val exactLimit = ByteArray(BridgeContractV1.MAX_ARTWORK_BYTES) { 0x42 }
        val okMedia = BridgeContractV1.nowPlayingToMap(
            NowPlayingSnapshot(title = "Track", artist = "Artist", isPlaying = true, artworkJpeg = exactLimit),
        )
        assertArrayEquals(exactLimit, okMedia[BridgeContractV1.KEY_MEDIA_ARTWORK_JPEG] as ByteArray)
        assertEquals(false, okMedia[BridgeContractV1.KEY_MEDIA_ARTWORK_TRUNCATED])

        val oversized = ByteArray(BridgeContractV1.MAX_ARTWORK_BYTES + 1) { 0x24 }
        val cappedMedia = BridgeContractV1.nowPlayingToMap(
            NowPlayingSnapshot(title = "Track", artist = "Artist", isPlaying = true, artworkJpeg = oversized),
        )
        assertNull(cappedMedia[BridgeContractV1.KEY_MEDIA_ARTWORK_JPEG])
        assertEquals(true, cappedMedia[BridgeContractV1.KEY_MEDIA_ARTWORK_TRUNCATED])

        // Snapshot helper also enforces the 64 KB cap.
        assertNull(NowPlayingSnapshot(artworkJpeg = oversized).sanitized().artworkJpeg)
        assertEquals(
            BridgeContractV1.MAX_ARTWORK_BYTES,
            NowPlayingSnapshot(artworkJpeg = exactLimit).sanitized().artworkJpeg?.size,
        )
    }

    @Test
    fun parsesClusterTargetWithFullScreenRccActiveTrueAndFalse() {
        val activeTarget = ClusterTargetSpec(
            displayId = 2,
            widthPx = 1280,
            heightPx = 480,
            fullScreenRccActive = true,
            safeLeftPx = 40,
            safeTopPx = 20,
            safeRightPx = 60,
            safeBottomPx = 30,
            requestedRoute = BydClusterRoute.DILINK3_AUTOCONTAINER,
        )
        val parsedActive = BridgeContractV1.parseClusterTarget(
            BridgeContractV1.clusterTargetToMap(activeTarget),
        )
        assertEquals(activeTarget, parsedActive)
        assertTrue(parsedActive.fullScreenRccActive)

        val inactiveTarget = activeTarget.copy(
            fullScreenRccActive = false,
            safeLeftPx = 0,
            safeRightPx = 0,
        )
        val parsedInactive = BridgeContractV1.parseClusterTarget(
            BridgeContractV1.clusterTargetToMap(inactiveTarget),
        )
        assertEquals(inactiveTarget, parsedInactive)
        assertFalse(parsedInactive.fullScreenRccActive)
    }

    @Test
    fun verifiesCallerSignatureSha256Digests() {
        val hashA = CallerSignatureVerifier.sha256Hex("bydmax-signing-key-a".toByteArray())
        val hashB = CallerSignatureVerifier.sha256Hex("bydmax-signing-key-b".toByteArray())

        assertTrue(CallerSignatureVerifier.matchesDigest(hashA, hashA.uppercase()))
        assertFalse(CallerSignatureVerifier.matchesDigest(hashA, hashB))
        assertFalse(CallerSignatureVerifier.matchesDigest("", hashA))

        assertTrue(CallerSignatureVerifier.hasMatchingDigest(setOf(hashA), setOf(hashB, hashA)))
        assertFalse(CallerSignatureVerifier.hasMatchingDigest(setOf(hashA), setOf(hashB)))
        assertFalse(CallerSignatureVerifier.hasMatchingDigest(emptySet(), setOf(hashA)))
        assertFalse(CallerSignatureVerifier.hasMatchingDigest(setOf(hashA), emptySet()))
    }

    @Test
    fun roundTripsConfigAcrossAllModesThemeAndPairedDevice() {
        val modes = listOf(
            TransportMode.USB,
            TransportMode.WIFI_DIRECT,
            TransportMode.CAR_HOTSPOT,
            TransportMode.SAME_LAN,
        )
        for (mode in modes) {
            val theme = when (mode) {
                TransportMode.USB -> AppThemeMode.DARK
                TransportMode.WIFI_DIRECT -> AppThemeMode.LIGHT
                else -> AppThemeMode.AUTO
            }
            val original = CarPlaySettings(
                initialSetupCompleted = true,
                transportMode = mode,
                autoStart = true,
                hotspotSsid = "BYD-Hotspot",
                hotspotPassphrase = "secret-password-123",
                hotspotInterface = "ap0",
                sameLanHost = "192.168.1.42",
                targetBtMac = "AA:BB:CC:DD:EE:FF",
                targetBtName = "iPhone de Pedro",
                askWhichDevice = true,
                themeMode = theme,
                displayScalePercent = 85,
                displayFps = 30,
                displayWidthPhysicalMm = 280,
                weakDeviceMode = true,
                audioFocusEnabled = false,
                mainBufferedAudioEnabled = true,
                microphoneEnabled = true,
                microphoneOpusEnabled = false,
                suspendCarBluetooth = true,
                clusterProjectionShape = ClusterProjectionShape.FULL,
                selectedClusterRoute = BydClusterRoute.DILINK3_AUTOCONTAINER,
                steeringWheelCallsEnabled = false,
            )
            val map = BridgeContractV1.configToMap(original)
            val parsed = BridgeContractV1.parseConfig(map)
            assertEquals(original, parsed)
            assertEquals(mode, parsed.transportMode)
            assertEquals(theme, parsed.themeMode)
            assertEquals("AA:BB:CC:DD:EE:FF", parsed.targetBtMac)
            assertEquals("iPhone de Pedro", parsed.targetBtName)
            assertTrue(parsed.askWhichDevice)
            assertEquals("192.168.1.42", parsed.sameLanHost)
        }
    }

    @Test
    fun roundTrips079ExtendedConfigAndSafeReconnectPolicy() {
        val base = CarPlaySettings(
            transportMode = TransportMode.CAR_HOTSPOT,
            autoStart = false,
            autoConnectOnOpen = true,
            themeMode = AppThemeMode.AUTO,
            widthMode = PhysicalWidthMode.BALANCED,
            displayWidthPhysicalMm = 320,
            displayScalePercent = 100,
            displayFps = 30,
            dockPosition = DockPosition.LEFT,
            hideSystemBars = true,
            blackCornersDp = 0,
            mainBufferedAudioEnabled = false,
            steeringWheelCallsEnabled = true,
            steeringWheelSiriEnabled = true,
            carButtonReturnsToBydMax = true,
            hevcEnabled = false,
            lowLatencyDecoderEnabled = false,
        )
        val roundTripped = BridgeContractV1.parseConfig(BridgeContractV1.configToMap(base))
        assertEquals(base, roundTripped)

        // Video/display edits must mark pending reconnect instead of auto-dropping session
        val widthChanged = base.copy(widthMode = PhysicalWidthMode.CUSTOM, displayWidthPhysicalMm = 340)
        assertTrue(CarPlayReconnectPolicy.requiresReconnect(base, widthChanged))
        assertTrue("display_width_physical_mm" in CarPlayReconnectPolicy.changedVideoFields(base, widthChanged))

        val codecChanged = base.copy(displayFps = 60, hevcEnabled = true, lowLatencyDecoderEnabled = true)
        val codecFields = CarPlayReconnectPolicy.changedVideoFields(base, codecChanged)
        assertTrue("display_fps" in codecFields)
        assertTrue("hevc_enabled" in codecFields)
        assertTrue("low_latency_decoder_enabled" in codecFields)

        // Non-video settings must NOT require reconnect
        val nonVideo = base.copy(
            themeMode = AppThemeMode.DARK,
            autoStart = true,
            autoConnectOnOpen = false,
            steeringWheelSiriEnabled = false,
        )
        assertFalse(CarPlayReconnectPolicy.requiresReconnect(base, nonVideo))

        // Session snapshot carries pending reconnect and cluster surface state
        val sessionMap = BridgeContractV1.sessionToMap(
            SessionSnapshot(
                state = SessionState.CONNECTED,
                pendingReconnectChanges = true,
                pendingReconnectFields = listOf("display_width_physical_mm"),
                clusterSurfaceAttached = true,
                clusterStreamActive = true,
            ),
        )
        assertEquals(true, sessionMap[BridgeContractV1.KEY_PENDING_RECONNECT])
        assertEquals(listOf("display_width_physical_mm"), sessionMap[BridgeContractV1.KEY_PENDING_RECONNECT_FIELDS])
        assertEquals(true, sessionMap[BridgeContractV1.KEY_CLUSTER_SURFACE_ATTACHED])
        assertEquals(true, sessionMap[BridgeContractV1.KEY_CLUSTER_STREAM_ACTIVE])

        val caps = BridgeContractV1.capabilitiesToMap(
            BydGenerationProfile.forGeneration(BydGeneration.DILINK_3, sdkInt = 29),
        )
        assertEquals(true, caps[BridgeContractV1.KEY_SUPPORTS_CLUSTER_SURFACE])
        assertEquals(true, caps[BridgeContractV1.KEY_SUPPORTS_SAFE_RECONNECT])

        // Safe area pixel insets sent by BYD Max map to exact CarPlay percentage insets
        val hybridSafe = com.bydmax.carplay.session.CarPlaySessionManager.computeClusterSafeAreaPercent(
            target = ClusterTargetSpec(
                widthPx = 1280,
                heightPx = 480,
                safeLeftPx = 460,
                safeTopPx = 115,
                safeRightPx = 51,
                safeBottomPx = 28,
            ),
            widthPx = 1280,
            heightPx = 480,
        )
        assertEquals(35, hybridSafe.left)
        assertEquals(23, hybridSafe.top)
        assertEquals(3, hybridSafe.right)
        assertEquals(5, hybridSafe.bottom)
    }
}
