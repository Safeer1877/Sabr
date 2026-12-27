package app.sabr.system

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import app.sabr.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 30, 34], qualifiers = "en")
class LanguagesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    class Page : Activity() {
        override fun attachBaseContext(newBase: Context) {
            super.attachBaseContext(newBase)
            speakChosenLanguage(newBase)
        }
    }

    @Test
    fun `a choice is remembered, and taken back`() {
        assertNull(Languages.chosen(context))
        Languages.choose(context, Language.URDU)
        assertEquals(Language.URDU, Languages.chosen(context))
        Languages.choose(context, null)
        assertNull(Languages.chosen(context))
    }

    /** From Android 13 on the phone does this itself. */
    @Test
    @Config(sdk = [28, 30])
    fun `a page opens in the chosen language, whatever the phone speaks`() {
        assertEquals("Sabr", newPage().getString(R.string.app_name))
        Languages.choose(context, Language.ARABIC)
        assertEquals("ar", newPage().getString(R.string.content_language))
        Languages.choose(context, Language.URDU)
        assertEquals("ur", newPage().getString(R.string.content_language))
        Languages.choose(context, null)
        assertEquals("en", newPage().getString(R.string.content_language))
    }

    /** The guard has to know the names under which Android shows Sabr, also while Sabr speaks another language. */
    @Test
    fun `the texts of every language can be read at any time`() {
        val names = Language.entries.map {
            context.speaking(LocaleList.forLanguageTags(it.tag)).getString(R.string.guard_service_label)
        }
        assertEquals(3, names.distinct().size)
        assertEquals("en", Languages.ofPhone(context)[0].language)
    }

    private fun newPage(): Page = Robolectric.buildActivity(Page::class.java).create().get()
}
