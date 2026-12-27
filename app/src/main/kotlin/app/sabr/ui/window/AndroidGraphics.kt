package app.sabr.ui.window

import android.opengl.GLES20
import app.sabr.core.window.Graphics
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The window's few wishes, in OpenGL ES 2, which every phone Sabr runs on understands. */
internal class AndroidGraphics : Graphics {
    private var enabled = IntArray(0)

    /** Where each program reads its inputs. To ask the chip makes it finish everything first, so it is asked once. */
    private val inputPlaces = HashMap<Int, IntArray>()
    private var picture = 0
    private var pictureFrame = 0
    private var pictureWidth = 0
    private var pictureHeight = 0

    override fun program(vertex: String, fragment: String): Int {
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, vertex))
        GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
        GLES20.glLinkProgram(program)
        val result = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, result, 0)
        check(result[0] != 0) { "Not linked: ${GLES20.glGetProgramInfoLog(program)}" }
        return program
    }

    private fun compile(kind: Int, source: String): Int {
        val shader = GLES20.glCreateShader(kind)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val result = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, result, 0)
        check(result[0] != 0) { "Not compiled: ${GLES20.glGetShaderInfoLog(shader)}" }
        return shader
    }

    override fun place(program: Int, name: String): Int = GLES20.glGetUniformLocation(program, name)

    override fun set(place: Int, values: FloatArray) = when (values.size) {
        1 -> GLES20.glUniform1f(place, values[0])
        2 -> GLES20.glUniform2fv(place, 1, values, 0)
        THREE -> GLES20.glUniform3fv(place, 1, values, 0)
        FOUR -> GLES20.glUniform4fv(place, 1, values, 0)
        THREE * THREE -> GLES20.glUniformMatrix3fv(place, 1, false, values, 0)
        else -> GLES20.glUniformMatrix4fv(place, 1, false, values, 0)
    }

    override fun use(program: Int) = GLES20.glUseProgram(program)

    override fun corners(values: FloatArray): Int {
        val bytes = room(values.size * Float.SIZE_BYTES).apply { asFloatBuffer().put(values) }
        return upload(GLES20.GL_ARRAY_BUFFER, bytes)
    }

    override fun triangles(values: ShortArray): Int {
        val bytes = room(values.size * Short.SIZE_BYTES).apply { asShortBuffer().put(values) }
        return upload(GLES20.GL_ELEMENT_ARRAY_BUFFER, bytes)
    }

    private fun room(size: Int): ByteBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())

    private fun upload(target: Int, bytes: ByteBuffer): Int {
        val name = IntArray(1)
        GLES20.glGenBuffers(1, name, 0)
        GLES20.glBindBuffer(target, name[0])
        GLES20.glBufferData(target, bytes.capacity(), bytes, GLES20.GL_STATIC_DRAW)
        return name[0]
    }

    override fun read(program: Int, corners: Int, inputs: Map<String, Int>) {
        enabled.forEach(GLES20::glDisableVertexAttribArray)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, corners)
        val stride = inputs.values.sum() * Float.SIZE_BYTES
        var offset = 0
        enabled = inputPlaces.getOrPut(program) {
            inputs.keys.map { GLES20.glGetAttribLocation(program, it) }.toIntArray()
        }
        inputs.values.forEachIndexed { index, size ->
            val place = enabled[index]
            GLES20.glEnableVertexAttribArray(place)
            GLES20.glVertexAttribPointer(place, size, GLES20.GL_FLOAT, false, stride, offset)
            offset += size * Float.SIZE_BYTES
        }
    }

    override fun drawTriangles(triangles: Int, count: Int) {
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, triangles)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    override fun drawFull() = GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, THREE)

    override fun drawPoints(count: Int) {
        blend(true)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count)
        blend(false)
    }

    override fun beginPicture(width: Int, height: Int) {
        if (picture == 0) makePicture()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, picture)
        if (width != pictureWidth || height != pictureHeight) {
            pictureWidth = width
            pictureHeight = height
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
            )
        }
        // The program that paints the picture never reads it, but some chips refuse even the possibility.
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, pictureFrame)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            picture,
            0,
        )
        GLES20.glViewport(0, 0, width, height)
    }

    private fun makePicture() {
        val name = IntArray(1)
        GLES20.glGenTextures(1, name, 0)
        picture = name[0]
        GLES20.glGenFramebuffers(1, name, 0)
        pictureFrame = name[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, picture)
        mapOf(
            GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR,
            GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR,
            GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE,
            GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE,
        ).forEach { (setting, value) -> GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, setting, value) }
    }

    override fun endPicture(width: Int, height: Int) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, picture)
    }

    override fun solids(isOn: Boolean) {
        if (isOn) GLES20.glEnable(GLES20.GL_DEPTH_TEST) else GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        blend(isOn)
    }

    private fun blend(isOn: Boolean) {
        if (isOn) GLES20.glEnable(GLES20.GL_BLEND) else GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }

    private companion object {
        const val THREE = 3
        const val FOUR = 4
    }
}
