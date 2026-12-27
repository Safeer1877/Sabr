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

    /** Not for every age, or not for every eye. Only whoever looks for them, or whose notes ask for them, finds them. */
    private val personal = setOf("desire", "marriage", "alcohol")
    private val personalAyahs = setOf("2:187", "3:135")

    /**
     * These finish or begin a sentence that other ayahs carry. Whoever searches finds them where they belong;
     * a card on its own shows only what is whole on its own.
     */
    private val partOfMore = setOf(
        "2:156", "2:184", "3:134", "25:28", "25:70", "42:37", "43:67", "71:10", "73:4", "89:27", "90:17", "103:1",
        "104:1", "113:5", "114:4",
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

    /**
     * Everything that may stand on Home, which anyone who looks over a shoulder can read. The [chance] of
     * each visit decides which comes first, so that Home greets with other words every time.
     */
    fun forHome(topics: Topics, quran: Quran, hadiths: Hadiths, chance: Random): List<Card> {
        val (own, open) = topics.all.partition { it.key in personal }
        val ayahs = (own.flatMap { it.ayahs } + personalAyahs + partOfMore).mapNotNull(quran::ayah).toSet()
        val sayings = own.flatMap { it.hadiths }.toSet()
        val fitting = open.flatMap { it.ayahs }.mapNotNull(quran::ayah).filter { it !in ayahs }.map(Card::Ayah) +
            open.flatMap { it.hadiths }.filter { it !in sayings && hadiths[it] != null }.map(Card::OfHadith)
        return fitting.distinct().shuffled(chance)
    }

    /** The cards of the day, after the [first], whose words were on Home when they were opened. */
    fun after(first: Card?, cards: List<Card>): List<Card> = (listOfNotNull(first) + cards).distinct().take(COUNT)

    /** One theme fits the user's notes; the others change from day to day, and are for everybody. */
    private fun themes(hardest: Trigger?, topics: Topics, chance: Random): List<Topic> {
        val fitting = help[hardest].orEmpty().mapNotNull { key -> topics.all.find { it.key == key } }
        val others = topics.all.filter { it.key !in personal }
        return (fitting.shuffled(chance).take(1) + others.shuffled(chance)).distinct().take(THEMES)
    }

    private fun cardsOf(topic: Topic, quran: Quran, hadiths: Hadiths, chance: Random): List<Card> {
        val ayahs = (topic.ayahs - partOfMore).mapNotNull(quran::ayah).filter { quran.words(it).length <= LONGEST_AYAH }
            .shuffled(chance).map(Card::Ayah)
        val sayings = topic.hadiths.filter { id -> (hadiths[id]?.text?.length ?: Int.MAX_VALUE) <= LONGEST_HADITH }
            .shuffled(chance).map(Card::OfHadith)
        return (0 until maxOf(ayahs.size, sayings.size))
            .flatMap { listOfNotNull(ayahs.getOrNull(it), sayings.getOrNull(it)) }
    }
}
