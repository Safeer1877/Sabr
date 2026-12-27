package app.sabr.ui.feed

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.sabr.R
import app.sabr.content.BookLibrary
import app.sabr.core.feed.FeedCard
import app.sabr.core.feed.HadithTaste
import app.sabr.core.feed.Signal
import app.sabr.core.practice.Practice
import app.sabr.core.quran.ayahInParts
import app.sabr.core.window.Light
import app.sabr.sound.Bed
import app.sabr.ui.SabrTheme
import app.sabr.ui.TestTags
import app.sabr.ui.reading.FindPlace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class FeedTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val books = BookLibrary(context, CoroutineScope(Dispatchers.Default))
    private val hadiths = runBlocking { books.hadiths("en") }
    private val cards = listOf(FeedCard(4309, "heart"), FeedCard(3298, "patience"), FeedCard(5845, "speech"))
    private var taste by mutableStateOf(HadithTaste())
    private val signals = mutableListOf<Pair<Int, Signal>>()
    private var mores = 0
    private var backs = 0

    private fun show() {
        val place = FindPlace(books, runBlocking { books.quran() }, "en", null, "en")
        val feed = Feed(hadiths, cards, "en", hasMore = true)
        compose.setContent {
            FeedScreen(
                place,
                FeedState(feed, emptySet(), taste, Practice(), Bed.NONE),
                FeedActions(
                    onLearn = { card, signal -> signals += card.id to signal },
                    onLike = { taste = taste.toggleLike(it.id) },
                    onMore = { mores++ },
                    onBack = { backs++ },
                ),
            )
        }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(500)
    }

    @Test
    fun `the heart likes a hadith and takes it back`() {
        show()
        val heart = compose.onAllNodesWithTag(TestTags.FEED_LIKE).onFirst()
        heart.performClick()
        assertEquals(setOf(4309), taste.liked)
        compose.mainClock.advanceTimeBy(500)
        heart.performClick()
        assertTrue(taste.liked.isEmpty())
    }

    @Test
    fun `two taps on a card like it, and two more do not take it back`() {
        show()
        repeat(2) {
            compose.onNodeWithTag(TestTags.FEED).performTouchInput { doubleClick(center.copy(y = height * 0.2f)) }
            compose.mainClock.advanceTimeBy(1_500)
            assertEquals(setOf(4309), taste.liked)
        }
    }

    @Test
    fun `the feed ends and only goes on when it is asked to`() {
        show()
        compose.onNodeWithTag(TestTags.FEED).performScrollToKey("rest")
        compose.mainClock.advanceTimeBy(500)
        assertEquals(0, mores)
        compose.onNodeWithText(context.getString(R.string.feed_more)).performClick()
        assertEquals(1, mores)
        compose.onNodeWithText(context.getString(R.string.moment_done)).performClick()
        assertEquals(1, backs)
    }

    @Test
    fun `time on a card says whether it was read, passed, or the phone was put away`() {
        val hadith = hadiths[4309]!!
        assertEquals(Signal.PASSED, lookedFor(cards[0], hadith, 400))
        assertNull(lookedFor(cards[0], hadith, 4_000))
        assertEquals(Signal.READ, lookedFor(cards[0], hadith, 25_000))
        assertNull(lookedFor(cards[0], hadith, 60 * 60_000))
    }

    @Test
    fun `no card has the scene of the card before it`() {
        val many = List(60) { FeedCard(it * 7, listOf("heart", "patience", "prayer")[it % 3 / 2]) }
        scenesFor(many).zipWithNext { before, after -> assertNotEquals(before, after) }
    }

    /** The pictures are also written to build/screens/shared, to be looked at. */
    @Test
    fun `a hadith becomes one picture, or several when its words would get too small`() {
        lateinit var painter: PicturePainter
        val longest = (hadiths.all.filter { it.text.length <= 700 }.maxBy { it.text.length })
        compose.setContent {
            SabrTheme(Light.FAJR) { painter = rememberPicturePainter() }
        }
        compose.waitForIdle()
        val arabic = runBlocking { books.hadiths("ar") }
        val folder = File("build/screens/shared").apply { mkdirs() }
        fun paint(id: Int, kind: SceneKind, shape: PictureShape, hasArabic: Boolean): Int {
            val hadith = context.shareable(hadiths[id]!!, books, sign = "heart") as Shareable.OfHadith
            val words = hadith.words(arabic[id]?.text.takeIf { hasArabic })
            val all = runBlocking { painter.paint(words, PictureLook(kind, id), shape) }
            all.forEachIndexed { index, bitmap ->
                assertEquals(shape.wide to shape.high, bitmap.width to bitmap.height)
                File(
                    folder,
                    "$id-${shape.name}-$index.png",
                ).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            return all.size
        }
        assertEquals(1, paint(4309, SceneKind.GARDEN, PictureShape.POST, hasArabic = false))
        assertEquals(1, paint(3298, SceneKind.NIGHT, PictureShape.STORY, hasArabic = true))
        assertEquals(1, paint(5845, SceneKind.LANTERNS, PictureShape.POST, hasArabic = false))
        assertTrue(paint(longest.id, SceneKind.DUNES, PictureShape.POST, hasArabic = true) in 2..4)
        // The longest single sentences there are. They are never cut, and never run over the edge.
        val hardest = listOf(66234, 3503, 3293, 4817).map { id ->
            PictureWords(arabic[id]!!.text, (hadiths[id] ?: arabic[id]!!).text, "")
        }
        PictureShape.entries.forEach { shape ->
            val pages = hardest.flatMap { painter.pagesOf(it, shape) }
            assertTrue(pages.all { with(painter) { it.height() <= roomIn(shape) } })
        }
    }

    /** Every one of the 6236 can be shared. None runs over the edge, and none loses a word. */
    @Test
    fun `an ayah of any length becomes pictures with every word of it`() {
        lateinit var painter: PicturePainter
        compose.setContent {
            SabrTheme(Light.FAJR) { painter = rememberPicturePainter() }
        }
        compose.waitForIdle()
        val quran = runBlocking { books.quran() }
        val meaning = runBlocking { books.translation("english_saheeh") }!!
        val folder = File("build/screens/shared").apply { mkdirs() }
        // The verse of the debt, the longest between two pauses, the verse of the throne, and a short one.
        val shown = listOf("2:282", "4:23", "33:35", "2:255", "94:5").map { quran.ayah(it)!! }
        shown.forEach { ayah ->
            val what = Shareable.OfAyah(quran.words(ayah), meaning[ayah].text, quran.reference(ayah), "Saheeh")
            PictureShape.entries.forEach { shape ->
                val pages = painter.pagesOf(what.words(hasMeaning = true), shape)
                assertTrue("$ayah $shape", pages.all { with(painter) { it.height() <= roomIn(shape) } })
                val pictures = runBlocking { painter.paint(what.words(hasMeaning = true), what.look, shape) }
                pictures.forEachIndexed { index, bitmap ->
                    File(folder, "ayah-$ayah-${shape.name}-$index.png").outputStream()
                        .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
        quran.suras.flatMap { it.first..it.last }.forEach { ayah ->
            val words = quran.words(ayah)
            assertEquals(words, ayahInParts(words, 90).joinToString(" "))
        }
    }

    @Test
    fun `another look is never the same drawing`() {
        var look = PictureLook.any()
        repeat(50) {
            val next = look.other()
            assertNotEquals(look.kind, next.kind)
            look = next
        }
    }

    /** Someone who stays for thirty years gets a picture as good as everyone else's. */
    @Test
    fun `the number of days stays in one line`() {
        lateinit var painter: PicturePainter
        compose.setContent {
            SabrTheme(Light.FAJR) { painter = rememberPicturePainter() }
        }
        compose.waitForIdle()
        listOf(7, 412, 1_204, 11_000).forEach { assertEquals(1, painter.numberOf(it).lineCount) }
        val file = File("build/screens/shared").apply { mkdirs() }.resolve("days.png")
        file.outputStream().use {
            runBlocking {
                painter.paintDays(1_204, "days with Sabr", PictureLook(SceneKind.NIGHT, 1), PictureShape.STORY)
            }.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
