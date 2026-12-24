package app.sabr.core.window

/** The colours of the moment, on their way from one light to the next. Red, green and blue from 0 to 1. */
internal class Palette(light: Light) {
    var dark = if (light.isDark) 1f else 0f
        private set
    private val now = light.colors.all().map(::rgb)
    private var from = now.map { it.copyOf() }
    private var fromDark = dark
    private var goal = light
    private var progress = 1f

    val skyTop get() = now[0]
    val skyMiddle get() = now[1]
    val skyBottom get() = now[2]
    val cloudOne get() = now[3]
    val cloudTwo get() = now[4]
    val light get() = now[5]
    val rimOne get() = now[6]
    val rimTwo get() = now[7]
    val solid get() = now[8]
    val solidDeep get() = now[9]
    val ground get() = now[10]
    val star get() = now[11]

    val isResting: Boolean get() = progress >= 1f

    fun goTo(light: Light) {
        if (light == goal) return
        goal = light
        from = now.map { it.copyOf() }
        fromDark = dark
        progress = 0f
    }

    fun step(seconds: Float, atOnce: Boolean) {
        if (isResting) return
        progress = if (atOnce) 1f else (progress + seconds / FADE_SECONDS).coerceAtMost(1f)
        val amount = smooth(progress)
        goal.colors.all().forEachIndexed { index, colour ->
            rgb(
                colour,
            ).forEachIndexed { channel, value -> now[index][channel] = mix(from[index][channel], value, amount) }
        }
        dark = mix(fromDark, if (goal.isDark) 1f else 0f, amount)
    }

    private fun LightColors.all() = listOf(
        skyTop, skyMiddle, skyBottom, cloudOne, cloudTwo, light, rimOne, rimTwo, solid, solidDeep, ground, star,
    )

    private fun rgb(colour: Int) = FloatArray(CHANNELS) { ((colour shr (RED - it * BITS)) and MASK) / MASK.toFloat() }

    private companion object {
        const val FADE_SECONDS = 1.1f
        const val CHANNELS = 3
        const val RED = 16
        const val BITS = 8
        const val MASK = 0xFF
    }
}

/** One solid, where it is and how it is lit. */
internal class Placed(
    val shape: String,
    val model: FloatArray,
    val alpha: Float,
    val height: Float,
    val material: Material,
    val lit: Float = 1f,
    /** How much of its colour comes from the light. The sun among the beads is all light. */
    val warmth: Float = 0f,
)

/** One moment of the window, worked out and ready to paint. Lengths are in dp. */
@Suppress("LongParameterList") // Plain values, always given by name.
internal class Pose(
    val width: Float,
    val height: Float,
    val time: Float,
    val palette: Palette,
    val corner: Float,
    val power: Float,
    val glow: Float,
    val lampX: Float,
    val lampY: Float,
    val tiltX: Float,
    val tiltY: Float,
    val floorPool: FloatArray,
    val dawn: FloatArray,
    val lift: Float,
    val stars: Float,
    val starStrength: Float,
    val starSlide: Float,
    val solids: List<Placed>,
    /** The rings on the glass, as the shaders read them. */
    val water: FloatArray,
)
