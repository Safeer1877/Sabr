package app.sabr.core.hadith

import app.sabr.core.quran.Quran
import app.sabr.core.search.Topic
import app.sabr.core.search.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HadithsTest {

    private val none = Topics(emptyList())

    @Test
    fun `every hadith has its text, its source and its grade in every language`() {
        listOf("en" to 2_300, "ar" to 3_500, "ur" to 2_200).forEach { (language, least) ->
            val hadiths = Hadiths(asset("$language.tsv"), none)
            assertTrue(hadiths.all.size >= least)
            assertEquals(hadiths.all.size, hadiths.all.map { it.id }.toSet().size)
            hadiths.all.forEach { hadith ->
                assertTrue(
                    "$language ${hadith.id}",
                    listOf(hadith.text, hadith.source, hadith.grade).none(String::isBlank),
                )
            }
        }
    }

    @Test
    fun `the lesson belongs to the hadith that was opened`() {
        val lines = asset("en-more.tsv").lineSequence()
        val id = Hadiths(asset("en.tsv"), none).all.last().id
        val lesson = Hadiths.lesson(lines, id)!!
        assertTrue(lesson.explanation.length > 40)
        assertEquals(null, Hadiths.lesson(lines, 1))
    }

    @Test
    fun `a hadith is found by its words`() {
        val hadiths = Hadiths(asset("en.tsv"), none)
        assertTrue(hadiths.find("actions are judged by intentions").first().text.contains("intention"))
        assertTrue(
            hadiths.find("strong man controls himself anger").take(3).any { "anger" in it.text || "angry" in it.text },
        )
    }

    @Test
    fun `everything chosen for a topic exists`() {
        val quran = Quran(
            File("../app/src/main/assets/quran/uthmani.txt").readText(),
            File("../app/src/main/assets/quran/divisions.tsv").readText(),
        )
        val arabic = Hadiths(asset("ar.tsv"), none)
        val english = Hadiths(asset("en.tsv"), none)
        topics.all.forEach { topic ->
            assertEquals(topic.key, emptyList<String>(), topic.ayahs.filter { quran.ayah(it) == null })
            assertEquals(
                topic.key,
                emptyList<Int>(),
                topic.hadiths.filter { english[it] == null || arabic[it] == null },
            )
            assertTrue(topic.key, topic.ayahs.size >= 3 && topic.hadiths.size >= 3)
        }
    }

    @Test
    fun `questions in everyday words lead to the right topic in every language`() {
        val questions = mapOf(
            "I feel so depressed and alone" to "sadness", "how do I stop watching porn" to "desire", "i got angry at my son" to "anger",
            "i am addicted" to "desire", "cant sleep because of stress" to "worry", "my mother and I argue" to "parents",
            "will Allah forgive me" to "repentance", "I sinned again" to "repentance", "lost my job" to "money",
            "أنا حزين" to "sadness", "غض البصر" to "desire", "كيف أتوب من الذنوب" to "repentance",
            "مجھے بہت غصہ آتا ہے" to "anger", "گناہ کی معافی" to "repentance", "نماز میں سستی" to "prayer",
        )
        val wrong = questions.filter { (question, topic) -> topic !in topics.about(question).take(3).map { it.key } }
        assertEquals(emptyMap<String, String>(), wrong.mapValues { topics.about(it.key).map(Topic::key) })
    }

    private val topics = Topics.read(asset("topics.tsv"))

    private fun asset(name: String) = File("../app/src/main/assets/hadith/$name").readText()
}
