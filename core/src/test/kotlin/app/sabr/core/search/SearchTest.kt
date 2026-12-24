package app.sabr.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {

    @Test
    fun `words that differ only in spelling or ending are one`() {
        assertEquals(Words.of("Allāh’s mercy"), Words.of("allah's MERCY"))
        assertEquals(Words.of("prays praying prayed"), Words.of("pray pray pray"))
        assertEquals(Words.of("stopping"), Words.of("stop"))
        assertEquals(Words.of("الصَّلَاةُ"), Words.of("صلاة"))
        assertEquals(Words.of("الإحسان"), Words.of("احسان"))
        assertEquals(Words.of("کہف"), Words.of("كهف"))
    }

    @Test
    fun `a question is reduced to what it is about`() {
        assertEquals(Words.of("angry"), Words.ofQuestion("How do I stop being so angry?"))
        assertEquals(Words.of("who are you"), Words.ofQuestion("who are you"))
    }

    @Test
    fun `a text that answers more of the question comes first`() {
        val index = SearchIndex(listOf("fasting fasting fasting", "the fasting of a traveller", "a horse"))
        assertEquals(listOf(1, 0), index.find(wishes("fasting traveller")))
    }

    @Test
    fun `a word is found while it is still being typed`() {
        val index = SearchIndex(listOf("patience is light", "charity"))
        assertEquals(listOf(0), index.find(wishes("patie")))
        assertEquals(emptyList<Int>(), index.find(wishes("patie"), isTyping = false))
    }

    @Test
    fun `everyday words lead to the topic`() {
        val topics = Topics.read(
            "# note\nsadness\tsad, grief, depressed, حزن\t94:5\t12\nanger\tanger, angry\t3:134\t7\n",
        )
        assertEquals("sadness", topics.about("I feel depressed").first().key)
        val index = SearchIndex(listOf("a cure for grief", "a horse"))
        assertTrue(index.find(topics.wishes("depressed")).contains(0))
    }

    private fun wishes(question: String) = Topics(emptyList()).wishes(question)
}
