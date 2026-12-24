package app.sabr.core.quran

import org.junit.Assert.assertEquals
import org.junit.Test

class BeginningTest {
    @Test
    fun `a short text stays whole`() = assertEquals(
        "There is no god but Allah.",
        "There is no god but Allah.".beginning(40),
    )

    @Test
    fun `it ends with the last sentence that fits`() =
        assertEquals("He said: \"Be patient.\" …", "He said: \"Be patient.\" There is no god but Allah.".beginning(30))

    @Test
    fun `the notes of the translator stay with their sentence`() =
        assertEquals(
            "The Self-Sustaining.[99] …",
            "The Self-Sustaining.[99] Neither drowsiness overtakes Him nor sleep.".beginning(40),
        )

    @Test
    fun `a comma is no place to stop`() {
        val text = "No distress befalls a Muslim, even if it were a thorn, but Allah forgives some of his sins."
        assertEquals(text, text.beginning(40))
    }

    @Test
    fun `a sentence is never broken off`() {
        val text = "There is no god but Allah the Most Great the Forbearing. He is the Lord."
        assertEquals("There is no god but Allah the Most Great the Forbearing. …", text.beginning(18))
        assertEquals("There is no god but Allah", "There is no god but Allah".beginning(15))
    }
}
