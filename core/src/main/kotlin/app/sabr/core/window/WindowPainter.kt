package app.sabr.core.window

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.random.Random

/** The few things the window asks of a graphics chip. */
@Suppress("TooManyFunctions") // One for each thing asked; splitting them would only scatter it.
interface Graphics {
    fun program(vertex: String, fragment: String): Int

    fun place(program: Int, name: String): Int

    /** Sets a uniform. The number of values says what it is: 1 to 4 numbers, or a 3 by 3 or 4 by 4 matrix. */
    fun set(place: Int, values: FloatArray)

    fun use(program: Int)

    fun corners(values: FloatArray): Int

    fun triangles(values: ShortArray): Int

    /** Reads [corners] into the inputs of [program], as many numbers for each as [inputs] says. */
    fun read(program: Int, corners: Int, inputs: Map<String, Int>)

    fun drawTriangles(triangles: Int, count: Int)

    fun drawFull()

    fun drawPoints(count: Int)

    /** Everything drawn until [paste] goes to a small picture of this size. */
    fun beginPicture(width: Int, height: Int)

    /** From now on everything goes to the screen, and the small picture can be read. */
    fun endPicture(width: Int, height: Int)

    fun solids(isOn: Boolean)
}

/** The programs the graphics chip runs, by name. They are plain files beside the shapes. */
class Programs(private val read: (String) -> String) {
    private val water by lazy { read("water.glsl") }

    private fun load(name: String): String = read(name).replace("#water", water)

    val fullscreen get() = load("fullscreen.vert")
    val sky get() = load("sky.frag")
    val paste get() = load("paste.frag")
    val solidCorner get() = load("solid.vert")
    val solidColour get() = load("solid.frag")
    val starCorner get() = load("star.vert")
    val starColour get() = load("star.frag")
}

/** Paints a [Pose]. Made anew whenever the graphics chip has forgotten everything. */
class WindowPainter(private val graphics: Graphics, programs: Programs, private val shapes: Map<String, Shape>) {

    private inner class Program(vertex: String, fragment: String) {
        val id = graphics.program(vertex, fragment)
        private val places = HashMap<String, Int>()

        operator fun set(name: String, value: Float) = graphics.set(place(name), floatArrayOf(value))

        operator fun set(name: String, values: FloatArray) = graphics.set(place(name), values)

        fun bend(water: FloatArray) = DROPS.forEachIndexed { index, name ->
            set(name, water.copyOfRange(index * DROP, (index + 1) * DROP))
        }

        private fun place(name: String) = places.getOrPut(name) { graphics.place(id, name) }
    }

    private class Buffers(val corners: Int, val triangles: Int, val count: Int)

    private val sky = Program(programs.fullscreen, programs.sky)
    private val paste = Program(programs.fullscreen, programs.paste)
    private val solid = Program(programs.solidCorner, programs.solidColour)
    private val star = Program(programs.starCorner, programs.starColour)
    private val full = graphics.corners(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f))
    private val starField = graphics.corners(starField())
    private val buffers = HashMap<String, Buffers>()

    /** Works out the next moment and paints it. The surface is [pixelWidth] by [pixelHeight]. */
    fun paint(motion: WindowMotion, scene: Scene, frame: Frame) {
        val pose = motion.step(
            scene,
            frame.pixelWidth / frame.density,
            frame.pixelHeight / frame.density,
            frame.seconds,
            frame.nanos,
        )
        paintSky(pose, frame)
        if (pose.stars > 0f && pose.starStrength > 0f) paintStars(pose, frame)
        if (pose.solids.isNotEmpty()) paintSolids(pose)
    }

    private fun paintSky(pose: Pose, frame: Frame) {
        val width = ceil(frame.pixelWidth * frame.skyScale).toInt()
        val height = ceil(frame.pixelHeight * frame.skyScale).toInt()
        graphics.beginPicture(width, height)
        graphics.use(sky.id)
        with(pose) {
            sky["size"] = floatArrayOf(this.width, this.height)
            sky["pixels"] = frame.density * frame.skyScale
            sky["time"] = time
            sky["power"] = power
            sky["glow"] = glow
            sky["dark"] = palette.dark
            sky["corner"] = corner
            sky["lamp"] = floatArrayOf(lampX, lampY)
            sky["tilt"] = floatArrayOf(tiltX, tiltY)
            sky["floorPool"] = floorPool
            sky["dawn"] = dawn
            sky["lift"] = lift
            sky.bend(water)
        }
        with(pose.palette) {
            sky["skyTop"] = skyTop
            sky["skyMiddle"] = skyMiddle
            sky["skyBottom"] = skyBottom
            sky["cloudOne"] = cloudOne
            sky["cloudTwo"] = cloudTwo
            sky["light"] = light
            sky["rimOne"] = rimOne
            sky["rimTwo"] = rimTwo
            sky["ground"] = ground
        }
        graphics.read(sky.id, full, FULL_INPUTS)
        graphics.drawFull()
        graphics.endPicture(frame.pixelWidth, frame.pixelHeight)
        graphics.use(paste.id)
        paste["target"] = floatArrayOf(frame.pixelWidth.toFloat(), frame.pixelHeight.toFloat())
        graphics.read(paste.id, full, FULL_INPUTS)
        graphics.drawFull()
    }

    private fun paintStars(pose: Pose, frame: Frame) {
        graphics.use(star.id)
        star["size"] = floatArrayOf(pose.width, pose.height)
        star["tilt"] = floatArrayOf(pose.tiltX, pose.tiltY)
        star["pixels"] = frame.density
        star["time"] = pose.time
        star["days"] = pose.stars
        star["slide"] = pose.starSlide
        star["colour"] = pose.palette.star
        star["strength"] = pose.starStrength
        star.bend(pose.water)
        graphics.read(star.id, starField, mapOf("star" to STAR))
        graphics.drawPoints(ceil(pose.stars).toInt().coerceAtMost(STARS))
    }

    private fun paintSolids(pose: Pose) {
        graphics.solids(true)
        graphics.use(solid.id)
        val palette = pose.palette
        solid["light"] = palette.light
        solid["rimOne"] = palette.rimOne
        solid["rimTwo"] = palette.rimTwo
        solid["skyTop"] = palette.skyTop
        solid["lens"] = lens(pose)
        solid["lamp"] = floatArrayOf(0f, pose.height / 2 - pose.lampY, -EYE - LAMP_BEHIND)
        solid["power"] = pose.power
        solid["dark"] = palette.dark
        solid["size"] = floatArrayOf(pose.width, pose.height)
        solid.bend(pose.water)
        var read: Buffers? = null
        for (placed in pose.solids) {
            val shape = buffers.getOrPut(placed.shape) { upload(placed.shape) }
            if (shape !== read) graphics.read(solid.id, shape.corners, SOLID_INPUTS)
            read = shape
            val model = Matrix.times(toRoom(pose), placed.model)
            val scale = sqrt(model[0] * model[0] + model[1] * model[1] + model[2] * model[2])
            solid["colour"] = towards(palette.solid, towards(palette.light, WHITE, SUN_PALE), placed.warmth)
            solid["deep"] =
                towards(palette.solidDeep, towards(palette.light, palette.rimTwo, SUN_WARM), placed.warmth)
            solid["model"] = model
            solid["turn"] = FloatArray(TURN_CELLS) { model[it / SIDE * (SIDE + 1) + it % SIDE] / scale }
            solid["height"] = placed.height
            solid["alpha"] = placed.alpha
            solid["lit"] = placed.lit
            solid["material"] = placed.material.ordinal.toFloat()
            graphics.drawTriangles(shape.triangles, shape.count)
        }
        graphics.solids(false)
    }

    private fun upload(name: String): Buffers {
        val mesh = if (name == Arrangement.BEAD) Shapes.bead() else shapes.getValue(name).solid().fine(LONGEST_EDGE)
        return Buffers(graphics.corners(mesh.corners), graphics.triangles(mesh.triangles), mesh.triangles.size)
    }

    /** From places on the screen, in dp from its top left corner, to the room in front of the eye. */
    private fun toRoom(pose: Pose) =
        Matrix.times(Matrix.move(-pose.width / 2, pose.height / 2, -EYE), Matrix.scale(1f, -1f, 1f))

    @Suppress("MagicNumber") // The usual matrix of a lens.
    private fun lens(pose: Pose): FloatArray {
        val deep = FAR - NEAR
        return floatArrayOf(
            2 * EYE / pose.width, 0f, 0f, 0f,
            0f, 2 * EYE / pose.height, 0f, 0f,
            0f, 0f, -(FAR + NEAR) / deep, -1f,
            0f, 0f, -2 * FAR * NEAR / deep, 0f,
        )
    }

    private fun towards(from: FloatArray, to: FloatArray, amount: Float) =
        FloatArray(from.size) { mix(from[it], to[it], amount) }

    /** The size of the surface, and the time since the last picture. */
    class Frame(
        val pixelWidth: Int,
        val pixelHeight: Int,
        val density: Float,
        val seconds: Float,
        val nanos: Long,
        /** The air is soft, so it can be painted small and laid over the window. */
        val skyScale: Float,
    )

    private companion object {
        /** The eye is this many dp in front of the glass. */
        const val EYE = 1_500f
        const val NEAR = 200f
        const val FAR = 4_000f
        const val LAMP_BEHIND = 190f
        const val SIDE = 3
        const val TURN_CELLS = 9
        const val STAR = 4
        const val STARS = 1_000
        const val DROP = 4

        /** Of a shape, in its own units. Short enough for the rings on the glass to bend it. */
        const val LONGEST_EDGE = 70f
        val DROPS = List(Water.MOST) { "drops[$it]" }
        const val SUN_PALE = 0.3f
        const val SUN_WARM = 0.45f
        val WHITE = floatArrayOf(1f, 1f, 1f)
        val FULL_INPUTS = mapOf("spot" to 2)
        val SOLID_INPUTS = mapOf("place" to SIDE, "outward" to SIDE)

        private const val SEED = 7
        private const val TRIES = 30
        private const val EARLY = 60

        /** Always the same sky, so that a star keeps its place. The first stars leave room for the number. */
        @Suppress("MagicNumber")
        fun starField(): FloatArray {
            val random = Random(SEED)
            return FloatArray(STARS * STAR).also { field ->
                for (day in 0 until STARS) {
                    var x: Float
                    var y: Float
                    var tries = 0
                    do {
                        x = 0.05f + random.nextFloat() * 0.9f
                        y = 0.085f + random.nextFloat() * 0.43f
                    } while (++tries < TRIES && hypot(x - 0.5f, (y - 0.36f) * 1.9f) < 0.27f + if (day < EARLY) 0.12f else 0f)
                    val near = random.nextFloat()
                    floatArrayOf(x, y, near * sqrt(near * sqrt(near)), day.toFloat()).copyInto(field, day * STAR)
                }
            }
        }
    }
}
