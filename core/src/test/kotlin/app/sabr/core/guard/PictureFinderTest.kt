package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Test

class PictureFinderTest {

    private val argb = IntArray(WIDTH * HEIGHT) { WHITE }

    private fun find() = PictureFinder(ScreenPixels(argb, WIDTH, HEIGHT, scale = 2), minimumSide = 100).find()

    private fun fill(area: ScreenRegion, color: (Int, Int) -> Int) {
        for (y in area.top until area.bottom) for (x in area.left until area.right) argb[y * WIDTH + x] = color(x, y)
    }

    /** Like a photo: no two neighbours are quite the same. */
    private fun photo(area: ScreenRegion) = fill(area) { x, y -> (x * 31 + y * 17) xor (x * y) or OPAQUE }

    private fun ScreenRegion.onScreen() = ScreenRegion(left * 2, top * 2, right * 2, bottom * 2)

    @Test
    fun `finds each picture of a grid by the thin lines between them`() {
        val pictures = listOf(
            0,
            122,
        ).flatMap { x -> listOf(100, 222).map { y -> ScreenRegion(x, y, x + 120, y + 120) } }
        pictures.forEach(::photo)
        assertEquals(pictures.map { it.onScreen() }.toSet(), find().toSet())
    }

    @Test
    fun `a picture that fills the screen is one picture`() {
        val all = ScreenRegion(0, 0, WIDTH, HEIGHT)
        photo(all)
        assertEquals(listOf(all.onScreen()), find())
    }

    @Test
    fun `lines of text, small icons and plain buttons are no pictures`() {
        for (line in 0 until 12) fill(
            ScreenRegion(10, 20 + line * 20, 230, 30 + line * 20),
        ) { x, y -> if ((x * y) % 3 == 0) INK else WHITE }
        photo(ScreenRegion(20, 280, 50, 310))
        fill(ScreenRegion(20, 330, 200, 390)) { _, _ -> INK }
        assertEquals(emptyList<ScreenRegion>(), find())
    }

    @Test
    fun `a picture inside a coloured bubble is found with its own edges`() {
        fill(ScreenRegion(20, 60, 220, 300)) { _, _ -> INK }
        val picture = ScreenRegion(26, 66, 214, 250)
        photo(picture)
        assertEquals(listOf(picture.onScreen()), find())
    }

    private companion object {
        const val WIDTH = 242
        const val HEIGHT = 500
        const val OPAQUE = 0xFF shl 24
        const val WHITE = -1
        const val INK = 0x204060 or OPAQUE
    }
}
