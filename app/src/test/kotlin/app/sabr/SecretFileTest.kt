package app.sabr

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.sabr.journey.Seal
import app.sabr.journey.SecretFile
import app.sabr.journey.SecretFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executor

/** A diary must outlive a phone whose secure hardware refuses to answer for a moment. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SecretFileTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val seal = StubbornSeal()
    private val folder: File = context.noBackupFilesDir

    private fun open() = SecretFile(context, NAME, SecretFormat("", { it }, { it }), Executor { it.run() }, {}, seal)

    @Test
    fun `what was written is there again`() {
        open().update { "one" }
        assertEquals("one", open().value.value)
    }

    @Test
    fun `a change made while the file cannot be read is added to it`() {
        open().update { "one" }
        seal.refusals = 1
        val early = open()
        assertEquals("", early.value.value)
        early.update { "$it two" }
        assertEquals("one two", early.value.value)
        assertEquals("one two", open().value.value)
    }

    @Test
    fun `a file that stays closed is put aside and not written over`() {
        open().update { "one" }
        seal.refusals = Int.MAX_VALUE
        val file = open()
        file.update { "two" }
        seal.refusals = 0
        assertEquals("two", open().value.value)
        assertTrue(File(folder, "$NAME.unread").readText().endsWith("one"))
        file.erase()
        assertFalse(File(folder, "$NAME.unread").exists())
        assertFalse(File(folder, NAME).exists())
    }

    private class StubbornSeal : Seal {
        var refusals = 0

        override fun close(plain: ByteArray): ByteArray = "sealed ".toByteArray() + plain

        override fun open(sealed: ByteArray): ByteArray {
            check(refusals-- <= 0) { "Not now" }
            return String(sealed).removePrefix("sealed ").toByteArray()
        }

        override fun forget() = Unit
    }

    private companion object {
        const val NAME = "test"
    }
}
