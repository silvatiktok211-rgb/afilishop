package com.afilishop.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupGateTest {
    @Test fun cachedDataDoesNotReleaseSplashBeforePresentation() {
        val gate = StartupGate<String>()
        gate.sessionResolved = true
        gate.home = "cached-home"
        assertFalse(gate.ready)
        gate.homePresented("cached-home")
        assertTrue(gate.ready)
    }

    @Test fun renderedHomeStillWaitsForLocalSession() {
        val gate = StartupGate<String>()
        gate.home = "home"
        gate.homePresented("home")
        assertFalse(gate.ready)
        gate.sessionResolved = true
        assertTrue(gate.ready)
    }

    @Test fun delayedImageCallbackCannotReleaseANewerHome() {
        val gate = StartupGate<String>()
        gate.sessionResolved = true
        gate.home = "bundled"
        gate.home = "new-room-snapshot"
        gate.homePresented("bundled")
        assertFalse(gate.ready)
        gate.homePresented("new-room-snapshot")
        assertTrue(gate.ready)
        gate.home = "refreshed"
        assertFalse(gate.ready)
    }

    @Test fun failedEmptyLoadCanRecoverAfterRetry() {
        val gate = StartupGate<String>()
        gate.sessionResolved = true
        gate.homePresented("missing")
        assertFalse(gate.ready)
        gate.home = "retry-result"
        assertFalse(gate.ready)
        gate.homePresented("retry-result")
        assertTrue(gate.ready)
    }

    @Test fun deepLinkDoesNotWaitForAnUnrelatedHome() {
        val gate = StartupGate<String>()
        gate.sessionResolved = true
        gate.routeChanged("reset-password")
        gate.secondaryRoutePresented("login")
        assertFalse(gate.ready)
        gate.secondaryRoutePresented("reset-password")
        assertTrue(gate.ready)
        gate.routeChanged("home")
        assertFalse(gate.ready)
    }
}
