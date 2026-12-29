package com.bydmax.carplay.session

import com.shilapi.xcertplay.adb.LocalAdb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarHotspotAutoEnablerTest {

    @Test
    fun decideSkipsAdbWhenHotspotIsAlreadyOn() {
        assertEquals(
            CarHotspotAutoEnabler.Decision.ALREADY_ON,
            CarHotspotAutoEnabler.decide(hotspotEnabled = true, adbAccess = LocalAdb.Access.UNREACHABLE),
        )
        assertEquals(
            CarHotspotAutoEnabler.Decision.ALREADY_ON,
            CarHotspotAutoEnabler.decide(hotspotEnabled = true, adbAccess = LocalAdb.Access.NOT_APPROVED),
        )
    }

    @Test
    fun decideEnablesViaAdbWhenOffOrUnknownAndAdbIsReady() {
        assertEquals(
            CarHotspotAutoEnabler.Decision.ENABLE_VIA_ADB,
            CarHotspotAutoEnabler.decide(hotspotEnabled = false, adbAccess = LocalAdb.Access.READY),
        )
        assertEquals(
            CarHotspotAutoEnabler.Decision.ENABLE_VIA_ADB,
            CarHotspotAutoEnabler.decide(hotspotEnabled = null, adbAccess = LocalAdb.Access.READY),
        )
    }

    @Test
    fun decideReportsClearSkipReasonsWhenAdbUnavailable() {
        assertEquals(
            CarHotspotAutoEnabler.Decision.SKIP_NOT_APPROVED,
            CarHotspotAutoEnabler.decide(hotspotEnabled = false, adbAccess = LocalAdb.Access.NOT_APPROVED),
        )
        assertEquals(
            CarHotspotAutoEnabler.Decision.SKIP_UNSUPPORTED,
            CarHotspotAutoEnabler.decide(hotspotEnabled = false, adbAccess = LocalAdb.Access.UNSUPPORTED),
        )
        assertEquals(
            CarHotspotAutoEnabler.Decision.SKIP_UNREACHABLE,
            CarHotspotAutoEnabler.decide(hotspotEnabled = false, adbAccess = LocalAdb.Access.UNREACHABLE),
        )
    }

    @Test
    fun defaultSettingsEnableHotspotAutomatically() {
        assertTrue(CarPlaySettings().autoEnableHotspot)
    }

    @Test
    fun labelsAreDriverFriendlyPortuguese() {
        assertEquals("Acesso local pronto", CarHotspotAutoEnabler.formatAdbAccessLabel(LocalAdb.Access.READY))
        assertEquals(
            "Aguardando aprovação na central",
            CarHotspotAutoEnabler.formatAdbAccessLabel(LocalAdb.Access.NOT_APPROVED),
        )
        assertEquals(
            "Não suportado nesta central",
            CarHotspotAutoEnabler.formatAdbAccessLabel(LocalAdb.Access.UNSUPPORTED),
        )
        assertEquals(
            "Serviço local indisponível",
            CarHotspotAutoEnabler.formatAdbAccessLabel(LocalAdb.Access.UNREACHABLE),
        )
    }
}
