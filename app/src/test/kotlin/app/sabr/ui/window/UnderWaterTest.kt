package app.sabr.ui.window

import android.app.Application
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [Build.VERSION_CODES.VANILLA_ICE_CREAM])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UnderWaterTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `Android understands the water that bends the words`() {
        assertNotNull(waterShader(context))
    }

    /** Old and simulated graphics chips have lost count here, and read far outside of the drops. */
    @Test
    fun `no drop is looked up by a number that is counted`() {
        val water = context.assets.open("window/water.glsl").use { it.readBytes().decodeToString() }
        assertFalse(Regex("""drops\[\D""").containsMatchIn(water))
    }
}
