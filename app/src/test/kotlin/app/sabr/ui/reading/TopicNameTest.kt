package app.sabr.ui.reading

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.sabr.content.BookLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
        assertEquals(topics.all.map { it.key }.toSet(), TopicName.entries.map { it.key }.toSet())
        for (language in listOf("en", "ar", "ur")) {
            RuntimeEnvironment.setQualifiers("+$language")
            TopicName.entries.forEach { topic ->
                val name = application.getString(topic.label)
                assertEquals("$language $name", topic.key, topics.about(name).firstOrNull()?.key)
            }
        }
    }
}
