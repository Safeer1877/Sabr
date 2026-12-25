package app.sabr.ui.reading

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.sabr.content.BookLibrary
import app.sabr.core.feed.HadithFeed
import app.sabr.core.feed.HadithTaste
import app.sabr.ui.feed.Signs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TopicNameTest {

    @Test
    fun `every need that can be tapped leads to its own topic in every language`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val topics = runBlocking { BookLibrary(application, CoroutineScope(Dispatchers.Default)).topics() }
        val tapped = TopicName.entries.filterNot { it.isForHadiths }
        assertEquals(topics.all.map { it.key }.toSet(), tapped.map { it.key }.toSet())
        for (language in listOf("en", "ar", "ur")) {
            RuntimeEnvironment.setQualifiers("+$language")
            tapped.forEach { topic ->
                val name = application.getString(topic.label)
                assertEquals("$language $name", topic.key, topics.about(name).firstOrNull()?.key)
            }
        }
    }

    @Test
    fun `every need has a sign and enough hadiths in every language`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val books = BookLibrary(application, CoroutineScope(Dispatchers.Default))
        val signs = Signs.of(application)
        for (language in listOf("en", "ar", "ur")) {
            val feed = runBlocking { books.feed(language) }
            TopicName.entries.forEach { topic ->
                assertTrue(topic.key, topic.key in signs)
                val cards = feed.forNeeds(setOf(topic.key), HadithTaste(), emptySet(), HadithFeed.PART)
                assertTrue("$language ${topic.key} ${cards.size}", cards.size >= FEWEST)
            }
        }
    }

    private companion object {
        const val FEWEST = 5
    }
}
