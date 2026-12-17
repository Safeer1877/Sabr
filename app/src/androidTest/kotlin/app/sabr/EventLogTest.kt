package app.sabr

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.system.EventLog
import app.sabr.system.ServiceEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventLogTest {

    @Test
    fun eventsSurviveAProcessRestartAndStayBounded() {
        var now = 1_000L
        val log = EventLog(TestEnvironment.context) { now++ }
        repeat(100) { log.record(ServiceEvent.NETWORK_CHANGED, "wifi\tline\nbreak") }
        log.record(ServiceEvent.TUNNEL_FAILED, "ErrnoException")
        val reloaded = EventLog(TestEnvironment.context) { now }.events.value
        assertEquals(80, reloaded.size)
        assertEquals(ServiceEvent.TUNNEL_FAILED, reloaded.last().event)
        assertFalse(reloaded.first().detail.contains('\n') || reloaded.first().detail.contains('\t'))
    }

    @Test
    fun runningFlagDetectsUnexpectedStops() {
        val log = EventLog(TestEnvironment.context, System::currentTimeMillis)
        log.markServiceRunning(true)
        assertTrue(EventLog(TestEnvironment.context, System::currentTimeMillis).wasServiceRunning())
        log.markServiceRunning(false)
        assertFalse(EventLog(TestEnvironment.context, System::currentTimeMillis).wasServiceRunning())
    }
}
