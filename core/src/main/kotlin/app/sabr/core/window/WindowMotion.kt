package app.sabr.core.window

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Moves the window from what it shows now to what the [Scene] asks for, one frame at a time. It knows
 * nothing about graphics chips, so it can be tested, and the iPhone app follows the same numbers.
 */
@Suppress("MagicNumber") // Every number here is a place, a size or a feel that was tuned by eye.
class WindowMotion(shapes: Map<String, Shape>) {
    private val arrangement = Arrangement(shapes)
    private var palette: Palette? = null
    private var time = 0f
    private var shown: Subject? = null
    private var seenSpins = 0
    private var seenNudges = 0
    private val presence = Spring(0f, 60f, 15f)
    private val lift = Spring(0f, 34f, 5.4f)
    private val power = Spring(0f, 20f, 9f)
    private val glow = Spring(1f, 24f, 9.5f)
    private val tiltX = Spring(0f, 70f, 9f)
    private val tiltY = Spring(0f, 70f, 9f)
    private val spin = Spring(0f, 26f, 7.5f)
    private val nudge = Spring(0f, 150f, 9f)
    private val look = Spring(0f, 60f, 15f)
    private val string = Spring(0f, 90f, 13f)
    private val beadsLit = Spring(0f, 40f, 12f)
    private val stars = Spring(0f, 9f, 6f)
    private val read = Spring(0f, 22f, 8f)
    private val layers = List(LAYERS) { Spring(0f, 60f, 9f) }
    private val day = Wheels()
    private val number = Wheels()
    private val beads = Wheels()
    private val springs = listOf(presence, lift, power, glow, spin, nudge, look, string, beadsLit, stars, read) + layers

    /** A hand is never quite still, so only a real lean asks for every frame. */
    private val isLeaning: Boolean get() = listOf(tiltX, tiltY).any { abs(it.target - it.value) > 0.03f }

    /** False when nothing would look different in the next frame, so none needs to be drawn. */
    var isMoving = true
        private set

    internal fun step(scene: Scene, width: Float, height: Float, seconds: Float, nowNanos: Long): Pose {
        val colours = palette ?: Palette(scene.light).also { palette = it }
        colours.goTo(scene.light)
        aim(scene)
        stepSprings(scene.moves, seconds)
        val wheels = listOf(day, number, beads)
        wheels.forEach { it.step(seconds) }
        colours.step(seconds, atOnce = !scene.moves)
        if (scene.moves && scene.drifts) time += seconds
        val isBreathing = scene.subject is Subject.Breath && scene.moves
        val isResting = colours.isResting && springs.all { it.isResting } && wheels.all { it.isResting } && !isLeaning
        isMoving = !isResting || isBreathing || shown != scene.subject || scene.hasRings(nowNanos)
        return pose(scene, colours, Room(width, height), nowNanos)
    }

    private fun stepSprings(moves: Boolean, seconds: Float) =
        (springs + tiltX + tiltY).forEach { if (moves) it.step(seconds) else it.settle() }

    private fun Scene.hasRings(nowNanos: Long): Boolean = moves && Water.alive(drops, nowNanos).isNotEmpty()

    /** Where every spring should come to rest. */
    private fun aim(scene: Scene) {
        aimLight(scene)
        // An object leaves before the next one comes. A number that only counts on stays where it is.
        val isSame = shown?.let { it::class == scene.subject::class } ?: false
        if (isSame || presence.value < 0.02f || !scene.moves) shown = scene.subject
        val isThere = shown?.let { it::class == scene.subject::class } == true && shown.hasObject
        presence.target = if (isThere) 1f else 0f
        look.target = if (scene.isLookOpen) 1f else 0f
        spin.target = scene.spins * TURN
        string.target = scene.beadSteps * TURN / Arrangement.BEADS
        beadsLit.target = scene.beadsLit.toFloat()
        stars.target = scene.stars.toFloat()
        read.target = scene.read.coerceIn(0f, 1f)
        layers.forEachIndexed { index, spring -> spring.target = scene.layerAt(index) }
        if (scene.moves) {
            val taps = (scene.nudges - seenNudges).coerceIn(0, 2) + (scene.spins - seenSpins).coerceIn(0, 1)
            nudge.push(taps * 3f)
        }
        seenNudges = scene.nudges
        seenSpins = scene.spins
        day.show(scene.day, scene.moves)
        beads.show(scene.beads, scene.moves)
        (shown as? Subject.Number)?.let { number.show(it.text, scene.moves) }
    }

    private fun aimLight(scene: Scene) {
        lift.target = if (scene.isOn) 1f - scene.held * 0.8f else 0f
        power.target = if (scene.isOn) 1f - scene.held * 0.55f else 0f
        glow.target = if (scene.subject is Subject.Nothing) READING_GLOW else 1f
        tiltX.target = if (scene.moves) scene.tiltX else 0f
        tiltY.target = if (scene.moves) scene.tiltY else 0f
    }

    /** 1 for a layer that works, 0 for one that is off, and -1 for one this phone does not have. */
    private fun Scene.layerAt(index: Int): Float = when (layers.getOrNull(index)) {
        true -> 1f
        false -> 0f
        null -> -1f
    }

    private class Room(val width: Float, val height: Float)

    @Suppress("LongMethod") // One flat list of where everything is in this moment.
    private fun pose(scene: Scene, colours: Palette, room: Room, nowNanos: Long): Pose {
        val width = room.width
        val height = room.height
        val place = scene.place
        val scrolled = smooth(place.scroll / (place.stage * 0.62f))
        val sway = if (scene.moves) 1f else 0f
        val isNumberTall = shown is Subject.Places || shown is Subject.Number
        val free = place.stage - place.top
        val size = minOf(height * 0.235f, width * 0.56f, free * 0.5f) * mix(1f, 0.68f, look.value) * if (isNumberTall) 1f else 0.94f
        val centre = mix(place.middle - place.scroll * 0.55f, height * 0.155f, look.value)
        val breath = breath(nowNanos)
        val page = place.page
        val nearHome = if (shown is Subject.Places) 1f - min(1f, abs(page)) else 1f
        val between = if (shown is Subject.Places) abs(page - page.roundToInt()) * 2f else 0f
        val floorWidth = mix(width * 0.34f, floorFor(scene, width), nearHome)
        val drop = (1f - lift.value) * size * 0.27f
        val hold = presence.value * (1f - scrolled)
        val moment = Arrangement.Moment(
            subject = shown ?: scene.subject,
            scene = scene,
            size = size,
            width = width,
            centre = centre + sin(time * 1.15f) * 5f * lift.value * sway + drop - nudge.value * 6f,
            alpha = hold,
            scale = mix(0.72f, 1f, presence.value) * (1f + nudge.value * 0.05f),
            yaw = tiltX.value * 0.62f + 0.09f * sin(time * 0.47f) * sway,
            pitch = -tiltY.value * 0.5f + 0.05f * sin(time * 0.61f + 1f) * sway,
            spin = spin.value,
            string = string.value,
            beadsLit = beadsLit.value,
            read = read.value.coerceIn(0f, 1f),
            layers = layers.map { it.value },
            direction = if (place.isRightToLeft) -1f else 1f,
            day = day.all,
            number = number.all,
            beads = beads.all,
            time = time,
        )
        return Pose(
            width = width,
            height = height,
            time = time + START_TIME,
            palette = colours,
            corner = scene.corner,
            power = power.value.coerceAtLeast(0f) * (1f - scrolled * 0.75f),
            glow = glow.value * breath,
            lampX = width / 2,
            lampY = if (shown is Subject.Breath) height * 0.43f else centre - 6f,
            tiltX = tiltX.value + 0.12f * sin(time * 0.31f) * sway,
            tiltY = tiltY.value + 0.1f * cos(time * 0.27f) * sway,
            floorPool = floatArrayOf(
                width / 2,
                centre + size * 0.8f,
                (floorWidth * hold * mix(1f, 0.4f, between)).coerceAtLeast(1f),
                size * 0.085f * (1f - scrolled) + 0.01f,
            ),
            dawn = dawn(place, room),
            lift = lift.value.coerceIn(0f, 1f),
            stars = stars.value,
            starStrength = mix(0.25f, 1f, nearHome) * (1f - scrolled) * if (shown is Subject.Nothing) 0.35f else 1f,
            starSlide = if (shown is Subject.Places) page * moment.direction else 0f,
            solids = if (hold <= 0.02f) emptyList() else arrangement.of(moment),
            water = Water.numbers(if (scene.moves) scene.drops else emptyList(), nowNanos),
        )
    }

    private fun floorFor(scene: Scene, width: Float): Float = width * when ((shown as? Subject.Number)?.text ?: scene.day) {
        in SINGLE -> 0.3f
        else -> if (scene.day.length > 2 || shown is Subject.Number) 0.56f else 0.42f
    }

    private fun dawn(place: ScenePlace, room: Room): FloatArray {
        val horizon = place.horizon ?: return floatArrayOf(0f, room.height * 2, 0f)
        val x = dawnAt(place, room.width)
        return floatArrayOf(x, horizon + Horizon.lineAt(x, room.width), mix(0.12f, 1f, power.value.coerceIn(0f, 1f)))
    }

    private fun dawnAt(place: ScenePlace, width: Float): Float {
        val x = (place.page + 0.5f) * width / PLACES
        return if (place.isRightToLeft) width - x else x
    }

    /** How strongly the light shines at this moment of the breath. */
    private fun breath(nowNanos: Long): Float {
        val breathing = shown as? Subject.Breath
        val idle = 1f + 0.05f * sin(time * 0.8f)
        return if (breathing == null) idle else mix(0.42f, 1.75f, Breathing.fullness(nowNanos - breathing.sinceNanos))
    }

    private val Subject?.hasObject: Boolean get() = this != null && this !is Subject.Nothing && this !is Subject.Breath

    internal companion object {
        const val LAYERS = 6
        const val START_TIME = 40f
        const val READING_GLOW = 0.16f
        val SINGLE = ('0'..'9').map { it.toString() }.toSet()
    }
}

/** Breathe in for four seconds, hold for one, and out for six: a longer breath out calms the heart. */
@Suppress("MagicNumber")
object Breathing {
    enum class Step { IN, HOLD, OUT }

    private const val SECOND = 1_000_000_000f
    private const val ROUND = 11f

    fun step(sinceNanos: Long): Step = when (seconds(sinceNanos)) {
        in 0f..4f -> Step.IN
        in 4f..5f -> Step.HOLD
        else -> Step.OUT
    }

    internal fun fullness(sinceNanos: Long): Float {
        val at = seconds(sinceNanos)
        return when (step(sinceNanos)) {
            Step.IN -> smooth(at / 4f)
            Step.HOLD -> 1f
            Step.OUT -> 1f - smooth((at - 5f) / 6f)
        }
    }

    private fun seconds(sinceNanos: Long): Float = (sinceNanos.coerceAtLeast(0) / SECOND) % ROUND
}

/** The curve the places stand on: a wide hill whose middle is the highest point. */
object Horizon {
    const val TOP = 32f
    const val SAG = 15f

    fun lineAt(x: Float, width: Float): Float {
        val side = (x - width / 2) / (width / 2)
        return TOP + SAG * side * side
    }
}

/** Puts the solids of a subject in their places. */
@Suppress("MagicNumber")
internal class Arrangement(private val shapes: Map<String, Shape>) {

    @Suppress("LongParameterList") // Plain values, always given by name.
    class Moment(
        val subject: Subject,
        val scene: Scene,
        val size: Float,
        val width: Float,
        val centre: Float,
        val alpha: Float,
        val scale: Float,
        val yaw: Float,
        val pitch: Float,
        val spin: Float,
        val string: Float,
        val beadsLit: Float,
        val read: Float,
        val layers: List<Float>,
        val direction: Float,
        val day: List<Wheels.Wheel>,
        val number: List<Wheels.Wheel>,
        val beads: List<Wheels.Wheel>,
        val time: Float,
    ) {
        val material = scene.material ?: scene.light.material

        /** The middle of the object. [aside] is how many pages away it is. */
        fun base(aside: Float = 0f, turn: Float = 0f): FloatArray = Matrix.chain(
            Matrix.move(width / 2 + aside * width * 0.78f, centre, -abs(aside) * 420f),
            Matrix.turnY(yaw + aside * 1.25f + turn),
            Matrix.turnX(pitch),
            Matrix.scale(1f, -1f, 1f),
            Matrix.scale(mix(1f, 0.6f, abs(aside)) * scale),
        )
    }

    fun of(now: Moment): List<Placed> = when (val subject = now.subject) {
        is Subject.Places -> places(now)
        is Subject.Number -> line(
            now,
            now.base(turn = now.spin),
            now.number,
            now.size * 0.8f,
            now.width * 0.8f,
            now.alpha,
        )
        is Subject.Word -> listOfNotNull(whole(now, "sabr", now.width * 0.74f, now.spin))
        is Subject.Moon -> listOfNotNull(whole(now, "moon", now.size * 0.92f, now.spin))
        is Subject.Arches -> arches(now, now.base(), now.alpha, now.layers)
        is Subject.Doorway -> arches(
            now,
            now.base(),
            now.alpha,
            List(WindowMotion.LAYERS) { if (it % 2 == 0) 1f else -1f },
        )
        is Subject.Needle -> listOfNotNull(needle(now, subject))
        else -> emptyList()
    }

    private fun places(now: Moment): List<Placed> = (0 until PLACES).flatMap { index ->
        val aside = (index - now.scene.place.page) * now.direction
        val alpha = now.alpha * smooth((1f - abs(aside)) * 1.7f)
        if (abs(aside) > 0.98f || alpha < 0.01f) return@flatMap emptyList()
        when (index) {
            0 -> line(now, now.base(aside, now.spin), now.day, now.size, now.width * 0.85f, alpha)
            1 -> now.scene.sun?.let { sun(now, now.base(aside), alpha, it) } ?: moonAside(now, aside, alpha)
            2 -> book(now, now.base(aside), alpha)
            3 -> lamp(now, now.base(aside), alpha)
            else -> string(now, now.base(aside), alpha)
        }
    }

    private fun moonAside(now: Moment, aside: Float, alpha: Float): List<Placed> =
        listOfNotNull(fitted(now, "moon", now.base(aside), now.size * 0.92f, alpha))

    /** Digits side by side. Each rolls about its own axle. */
    @Suppress("LongParameterList")
    private fun line(
        now: Moment,
        base: FloatArray,
        wheels: List<Wheels.Wheel>,
        size: Float,
        widest: Float,
        alpha: Float,
    ): List<Placed> {
        if (wheels.isEmpty()) return emptyList()
        val widths = wheels.map { wheel ->
            val width = digit(wheel.shown).width
            wheel.before?.let { mix(digit(it).width, width, smooth(wheel.progress)) } ?: width
        }
        val whole = widths.sum() + GAP * (wheels.size - 1)
        val scale = min(size / LETTER, widest / whole)
        var x = -whole / 2
        return wheels.flatMapIndexed { index, wheel ->
            val middle = x + widths[index] / 2
            x += widths[index] + GAP
            val faces = if (wheel.before == null || wheel.progress >= 1f) {
                listOf(wheel.shown to 0f)
            } else {
                listOf(wheel.before!! to wheel.turn, wheel.shown to wheel.turn - 1f)
            }
            faces.filter { abs(it.second) <= 0.52f }.map { (character, turn) ->
                val shape = digit(character)
                val model = Matrix.chain(
                    base,
                    Matrix.scale(scale),
                    Matrix.move(middle, 0f, -AXLE),
                    Matrix.turnX(turn * PI.toFloat()),
                    Matrix.move(-(shape.left + shape.right) / 2, -LETTER / 2, AXLE),
                )
                Placed(character.toString(), model, alpha, LETTER, now.material)
            }
        }
    }

    private fun digit(character: Char): Shape = shapes[character.toString()] ?: shapes.getValue("0")

    /** One arch for each layer of protection. A layer that is off stands there unlit; below zero it is not there. */
    private fun arches(now: Moment, base: FloatArray, alpha: Float, layers: List<Float>): List<Placed> =
        layers.mapIndexedNotNull { index, on ->
            if (on < -0.5f) return@mapIndexedNotNull null
            val model = Matrix.chain(
                base,
                Matrix.turnX(0.06f),
                Matrix.move(0f, (1f - on) * -5f, (index - 1) * -34f),
                Matrix.scale(now.size * 1.18f / 700f),
                Matrix.move(0f, -350f),
            )
            Placed("arch$index", model, alpha, LETTER, now.material, lit = on.coerceIn(0f, 1f))
        }

    /** The next prayer's time under the path of the sun, with a bead for every time of the day. */
    private fun sun(now: Moment, base: FloatArray, alpha: Float, path: SunPath): List<Placed> {
        val wheels = path.time.map { Wheels.Wheel(it, null, 1f, 0f) }
        val time =
            line(
                now,
                Matrix.chain(base, Matrix.move(0f, -now.size * 0.2f)),
                wheels,
                now.size * 0.46f,
                now.width * 0.56f,
                alpha,
            )
        val radius = now.width * 0.345f
        return time + path.places.mapIndexed { index, place ->
            // The sun rises on the right for those who read from the right.
            val angle = PI.toFloat() * (if (now.direction > 0) 1f - place else place)
            val isNext = index == path.next
            val model = Matrix.chain(
                base,
                Matrix.move(cos(angle) * radius, sin(angle) * radius * 0.8f + now.size * 0.02f, -20f * sin(angle)),
                Matrix.scale(now.width * 0.0225f * if (isNext) 1.9f else 1f),
            )
            val lit = if (index <= path.next) 1f else 0f
            Placed(BEAD, model, alpha, 1f, Material.PORCELAIN, lit, warmth = if (isNext) 1f else 0f)
        }
    }

    /**
     * An open book on its stand. As the Qur'an is read its leaves go over from the left to the right, so
     * that the book itself shows how far the reader has come. There is always one leaf on either side.
     */
    private fun book(now: Moment, base: FloatArray, alpha: Float): List<Placed> {
        val stand = Matrix.chain(
            base,
            Matrix.move(0f, now.size * -0.06f),
            Matrix.turnX(-0.56f),
            Matrix.scale(now.width * 0.33f / 330f),
        )
        val turned = 1f + now.read * (LEAVES - 2)
        val leaves = (0 until LEAVES).map { index ->
            val over = smooth(turned - index)
            // The leaves that were turned last lie on top of their side, as in a real book.
            val right = REST + (index + 1f) * FAN
            val left = PI.toFloat() - REST - (LEAVES - index) * FAN
            val isTop = index == turned.toInt() || index == turned.toInt() - 1
            val height = mix(-(LEAVES - index) * PAPER, (index + 1) * PAPER, over)
            leaf(
                "leaf",
                Matrix.chain(stand, Matrix.turnY(-mix(left, right, over))),
                height,
                alpha,
                now,
                if (isTop) TOP else UNDER,
            )
        }
        val covers = listOf(
            REST,
            PI.toFloat() - REST,
        ).map { leaf("cover", Matrix.chain(stand, Matrix.turnY(-it)), 0f, alpha, now, COVER) }
        return covers + leaves
    }

    /** One leaf of the book, lifted by [height] so that it lies on those beneath it. */
    @Suppress("LongParameterList")
    private fun leaf(name: String, side: FloatArray, height: Float, alpha: Float, now: Moment, lit: Float) =
        Placed(name, Matrix.chain(side, Matrix.move(0f, 0f, height)), alpha, 220f, now.material, lit)

    /**
     * A lamp with six sides, each with a star in its window, and the flame in the middle. It hangs from its
     * ring and turns slowly, so that light and lattice pass over each other.
     */
    private fun lamp(now: Moment, base: FloatArray, alpha: Float): List<Placed> {
        val hung = Matrix.chain(
            base,
            Matrix.turnY(now.time * 0.16f),
            Matrix.scale(now.size * 1.12f / LAMP),
            Matrix.move(0f, -LAMP * 0.47f),
        )
        fun side(index: Int, name: String, low: Float, out: Float, lean: Float, lit: Float): Placed {
            val model = Matrix.chain(
                hung,
                Matrix.turnY(index * TURN / SIDES),
                Matrix.move(0f, low, out),
                Matrix.turnX(lean),
            )
            return Placed(name, model, alpha, PANE, now.material, lit)
        }
        val sides = (0 until SIDES).flatMap { index ->
            listOf(
                side(index, "foot", FOOT_LOW, 130f, 0.8f, lit = 0.6f),
                side(index, "pane", PANE_LOW, 165f, 0.08f, lit = 0.86f),
                side(index, "roof", PANE_LOW + PANE - 2f, 224f, -0.93f, lit = 0.72f),
            )
        }
        val ring = Placed("ring", Matrix.chain(hung, Matrix.move(0f, LAMP - 62f)), alpha, 60f, now.material, lit = 0.8f)
        val knob =
            Placed(BEAD, Matrix.chain(hung, Matrix.move(0f, LAMP - 138f), Matrix.scale(33f)), alpha, 1f, now.material)
        // The flame is never quite still, and it is all light.
        val flicker = 1f + 0.05f * sin(now.time * 7.3f) + 0.04f * sin(now.time * 11.9f + 1f)
        val flame = Matrix.chain(
            hung,
            Matrix.move(0f, PANE_LOW + 142f),
            Matrix.turnY(now.time * -0.16f),
            Matrix.turnZ(0.05f * sin(now.time * 2.1f)),
            Matrix.scale(1.15f, 1.15f * flicker, 1.15f),
        )
        return sides + Placed("flame", flame, alpha, FLAME, Material.PORCELAIN, lit = 1f, warmth = 1f) + ring + knob
    }

    /** A string of 33 beads round the count. The bead at the top has just been counted. */
    private fun string(now: Moment, base: FloatArray, alpha: Float): List<Placed> {
        // As wide as the screen allows, but never higher than the room that the page leaves for it.
        val radius = minOf(now.width * 0.262f, now.size * 0.86f)
        val leaning = Matrix.chain(base, Matrix.turnX(-0.5f))
        // The more of the round is said, the warmer every counted bead becomes.
        val warmth = mix(0.12f, 0.75f, (now.beadsLit / BEADS).coerceIn(0f, 1f))
        val beads = (0 until BEADS).map { index ->
            val along = index * TURN / BEADS - now.string
            val fromTop = ((along + PI.toFloat()).mod(TURN)) - PI.toFloat()
            val near = exp(-fromTop * fromTop * 60f)
            val angle = PI.toFloat() / 2 + along
            val model = Matrix.chain(
                leaning,
                Matrix.move(cos(angle) * radius, sin(angle) * radius + near * 4f, near * 16f),
                Matrix.scale(radius * 0.0885f * (1f + near * 0.28f)),
            )
            // The bead at the top was counted last, and those before it lie behind it along the string.
            val behind = (now.string * BEADS / TURN - index).mod(BEADS.toFloat())
            val lit = (now.beadsLit - behind).coerceIn(0f, 1f)
            Placed(BEAD, model, alpha, 1f, now.material, lit = mix(UNCOUNTED, 1f, lit), warmth = warmth * lit)
        }
        val count = Matrix.chain(base, Matrix.turnX(-0.1f), Matrix.move(0f, 0f, 26f))
        return beads + line(now, count, now.beads, now.size * 0.34f, radius * 1.3f, alpha)
    }

    private fun needle(now: Moment, needle: Subject.Needle): Placed? {
        val shape = shapes["needle"] ?: return null
        val model = Matrix.chain(
            now.base(),
            Matrix.turnX(-0.72f),
            Matrix.turnZ(-needle.turn * PI.toFloat() / 180f),
            Matrix.scale(now.size * 1.15f / shape.width),
        )
        return Placed("needle", model, now.alpha, LETTER, now.material, lit = if (needle.isFacing) 1f else 0.45f)
    }

    private fun whole(now: Moment, name: String, width: Float, turn: Float): Placed? =
        fitted(now, name, now.base(turn = turn), width, now.alpha)

    private fun fitted(now: Moment, name: String, base: FloatArray, width: Float, alpha: Float): Placed? {
        val shape = shapes[name] ?: return null
        val model = Matrix.chain(
            base,
            Matrix.scale(width / shape.width),
            Matrix.move(-(shape.left + shape.right) / 2, -(shape.bottom + shape.top) / 2),
        )
        return Placed(name, model, alpha, shape.top, now.material)
    }

    companion object {
        const val BEADS = 33
        const val BEAD = "bead"

        /** How strongly a bead shines that has not been counted yet. */
        private const val UNCOUNTED = 0.12f

        /** The leaves of the book, how far apart they stand, and how steeply they rise from the spine. */
        private const val LEAVES = 9
        private const val FAN = 0.022f
        private const val PAPER = 10f
        private const val TOP = 0.8f
        private const val REST = 0.16f
        private const val UNDER = 0.62f
        private const val COVER = 0.35f

        /** The lamp: its height with the ring, its sides, and where its windows begin. */
        private const val LAMP = 640f
        private const val SIDES = 6
        private const val PANE = 330f
        private const val FOOT_LOW = 0f
        private const val FLAME = 96f
        private const val PANE_LOW = 44f
        private const val GAP = 58f
        private const val LETTER = 720f
        private const val AXLE = 300f
    }
}
