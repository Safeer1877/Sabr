package app.sabr

import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.core.journey.Entry
import app.sabr.core.journey.Mood
import app.sabr.core.practice.SavedKind
import app.sabr.move.MoveResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant

/** The way of a file from one phone to the next, with the phone's own cryptography and storage. */
@RunWith(AndroidJUnit4::class)
class MoverTest {

    private val container = TestEnvironment.container
    private val file = File(TestEnvironment.context.cacheDir, "move-test.sabr")

    @After
    fun tidyUp() {
        file.delete()
        container.journeys.erase()
        container.practice.erase()
    }

    @Test
    fun whatIsTheUsersOwnReachesTheNextPhone() = runBlocking {
        container.practice.update { it.visit(DAY).readPage(3, PAGES).toggleSaved(SavedKind.AYAH, 262, 1) }
        container.journeys.update { it.write(Entry(Instant.ofEpochMilli(1_000), Mood.CALM, "Alhamdulillah")) }
        assertEquals(MoveResult.WRITTEN, container.mover.write(file.toUri(), PASSWORD))
        assertTrue("The diary can be read in the file", "Alhamdulillah" !in file.readText(Charsets.ISO_8859_1))
        container.practice.erase()
        container.journeys.erase()

        assertEquals(MoveResult.WRONG_PASSWORD, container.mover.open(file.toUri(), "another password"))
        assertTrue(container.practice.value.value.days.isEmpty())

        repeat(2) { assertEquals(MoveResult.JOINED, container.mover.open(file.toUri(), PASSWORD)) }
        val practice = container.practice.value.value
        assertEquals(setOf(DAY), practice.days.keys)
        assertEquals(setOf(3), practice.pages)
        assertTrue(practice.isSaved(SavedKind.AYAH, 262))
        assertEquals(listOf("Alhamdulillah"), container.journeys.value.value.entries.map { it.text })
    }

    @Test
    fun anythingElseIsRefusedAndLeftAlone() = runBlocking {
        file.writeText("not from Sabr")
        assertEquals(MoveResult.UNKNOWN, container.mover.open(file.toUri(), PASSWORD))
        file.delete()
        assertEquals(MoveResult.UNKNOWN, container.mover.open(file.toUri(), PASSWORD))
    }

    private companion object {
        const val DAY = 20_000L
        const val PAGES = 604
        const val PASSWORD = "sabr jamil 12"
    }
}
