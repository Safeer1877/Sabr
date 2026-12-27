package app.sabr.ui.window

import android.app.Application
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [Build.VERSION_CODES.VANILLA_ICE_CREAM])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UnderWaterTest {
    /** Android refuses a program it does not understand, and then the words would stay dry without a sound. */
    @Test
    fun `Android understands the water that bends the words`() {
        assertNotNull(waterShader(ApplicationProvider.getApplicationContext()))
    }
}
