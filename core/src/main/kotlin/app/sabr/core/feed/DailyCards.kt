package app.sabr.core.feed

import app.sabr.core.hadith.Hadiths
import app.sabr.core.journey.Trigger
import app.sabr.core.quran.Quran
import app.sabr.core.search.Topic
import app.sabr.core.search.Topics
import kotlin.random.Random

/** One card of the daily moment. */
sealed interface Card {
    data class Ayah(val number: Int) : Card

    data class OfHadith(val id: Int) : Card
}

/**
 * A few ayahs and hadiths for one day, and then it ends. It is not made to keep anyone scrolling: the
 * same day always has the same cards. What the user's own notes say is hard for them comes first.
 */
object DailyCards {
    const val COUNT = 7
    private const val THEMES = 3
    private const val LONGEST_HADITH = 420
    private const val LONGEST_AYAH = 420

    private val help: Map<Trigger, List<String>> = mapOf(
        Trigger.ALONE to listOf("loneliness", "desire", "trust"),
        Trigger.TIRED to listOf("patience", "prayer", "gratitude"),
        Trigger.BORED to listOf("time", "quran", "gratitude"),
        Trigger.STRESSED to listOf("worry", "trust", "patience"),
        Trigger.SAD to listOf("sadness", "gratitude", "repentance"),
        Trigger.SCROLLING to listOf("time", "desire", "heart"),
    )

    /** The topics that fit what someone's own notes say is hard for them. */
    fun helpful(hardest: Trigger?): List<String> = help[hardest].orEmpty()

    fun of(day: Long, hardest: Trigger?, topics: Topics, quran: Quran, hadiths: Hadiths): List<Card> {
        val chance = Random(day)
        val cards = themes(hardest, topics, chance).map { cardsOf(it, quran, hadiths, chance) }
        val longest = cards.maxOf { it.size }
        // One card of each theme in turn, so that no two in a row say the same.
        return (0 until longest).flatMap { place -> cards.mapNotNull { it.getOrNull(place) } }.distinct().take(COUNT)
    }

    /** One theme fits the user's notes; the others change from day to day. */
    private fun themes(hardest: Trigger?, topics: Topics, chance: Random): List<Topic> {
        val fitting = help[hardest].orEmpty().mapNotNull { key -> topics.all.find { it.key == key } }
        return (fitting.shuffled(chance).take(1) + topics.all.shuffled(chance)).distinct().take(THEMES)
    }

    private fun cardsOf(topic: Topic, quran: Quran, hadiths: Hadiths, chance: Random): List<Card> {
        val ayahs = topic.ayahs.mapNotNull(quran::ayah).filter { quran.words(it).length <= LONGEST_AYAH }
            .shuffled(chance).map(Card::Ayah)
        val sayings = topic.hadiths.filter { id -> (hadiths[id]?.text?.length ?: Int.MAX_VALUE) <= LONGEST_HADITH }
            .shuffled(chance).map(Card::OfHadith)
        return (0 until maxOf(ayahs.size, sayings.size))
            .flatMap { listOfNotNull(ayahs.getOrNull(it), sayings.getOrNull(it)) }
    }
}
