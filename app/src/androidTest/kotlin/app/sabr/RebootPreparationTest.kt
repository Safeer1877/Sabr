package app.sabr

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.ui.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RebootPreparationTest {

    @Test
    fun protectionIsActiveBeforeReboot() {
        ActivityScenario.launch(MainActivity::class.java)
        TestEnvironment.startProtection()
        assertTrue(TestEnvironment.container.vpnStatus.status.value.isRunning)
        assertFalse(TestEnvironment.resolves("pornhub.com"))
    }
}
