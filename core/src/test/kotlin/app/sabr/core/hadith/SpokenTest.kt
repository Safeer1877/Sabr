package app.sabr.core.hadith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SpokenTest {

    private fun said(text: String) = spokenParts(text).map(text::substring)

    @Test
    fun `what is said stands between quotation marks of any kind`() {
        assertEquals(listOf("\"Actions are by intentions.\""), said("He said: \"Actions are by intentions.\" Agreed."))
        assertEquals(listOf("«الدين النصيحة»"), said("قال: «الدين النصيحة»"))
        assertEquals(listOf("\"With the wrong end.”"), said("He said: \"With the wrong end.”"))
        assertTrue(said("Nobody says anything").isEmpty())
        assertTrue(said("He said: \"never closed at all").isEmpty())
    }

    @Test
    fun `every hadith can be cut into parts without losing or splitting a word`() {
        listOf("en", "ar", "ur").forEach { language ->
            File("../app/src/main/assets/hadith/$language.tsv").readLines()
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .map { it.split('\t')[3].replace("\\n", "\n") }
                .forEach { text ->
                    val parts = inParts(text, 500)
                    assertEquals(
                        text.filterNot(Char::isWhitespace),
                        parts.joinToString("").filterNot(Char::isWhitespace),
                    )
                    val words = text.split(Regex("\\s+")).filter(String::isNotEmpty)
                    // Two sentences may be written without a space between them. Nothing else may be split.
                    assertTrue(parts.sumOf { it.split(Regex("\\s+")).size } - words.size <= parts.size)
                }
        }
    }

    @Test
    fun `a sentence is never stopped in the middle, however long it is`() {
        val text = "There is no god but Allah, and this goes on for long. Then it ends."
        assertEquals(
            listOf("There is no god but Allah, and this goes on for long.", "Then it ends."),
            inParts(text, 20),
        )
        assertEquals(listOf(text), inParts(text, 200))
    }
}
