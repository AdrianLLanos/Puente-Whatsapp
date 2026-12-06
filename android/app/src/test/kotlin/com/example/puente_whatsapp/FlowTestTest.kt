package com.example.puente_whatsapp

import org.junit.Assert.*
import org.junit.Test

class FlowTestTest {
    @Test fun aNewTestCannotReportAnEarlierDirectAttempt() {
        val probe = FlowTest()
        probe.start()
        probe.recordEntry(FlowTest.DIRECT_LINK)
        probe.start()
        assertEquals(FlowTest.WAITING, probe.route)
        probe.recordEntry(FlowTest.CALL_REDIRECTION)
        assertEquals(FlowTest.CALL_REDIRECTION, probe.route)
    }

    @Test fun manualReopenDoesNotChangeTheObservedPhoneEntry() {
        val probe = FlowTest()
        probe.start()
        probe.recordEntry(FlowTest.CALL_REDIRECTION)
        probe.recordEntry("MANUAL")
        assertEquals(FlowTest.CALL_REDIRECTION, probe.route)
    }

    @Test fun observationIsOptInAndDoesNotSurviveProcessDeath() {
        val probe = FlowTest()
        probe.recordEntry(FlowTest.DIRECT_LINK)
        assertNull(probe.route)
        probe.start()
        probe.recordEntry(FlowTest.DIRECT_LINK)
        assertNull(FlowTest().route)
    }
}
