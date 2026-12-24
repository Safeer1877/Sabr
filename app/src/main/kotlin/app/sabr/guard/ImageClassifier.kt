package app.sabr.guard

import android.content.res.AssetManager
import app.sabr.core.guard.ImageScore
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** Looks at every picture and says how likely it is to be explicit. */
interface PictureScorer : AutoCloseable {
    /** [pixels] are the ARGB colours of a square of [ImageClassifier.SIDE], row by row. */
    fun score(pixels: IntArray): ImageScore
}

/** Is asked only about pictures the first look had a doubt about. It is slower and sees more. */
interface SecondLook : AutoCloseable {
    /** How likely it is explicit, from 0 to 1. [pixels] are the ARGB colours of a square of [SecondClassifier.SIDE]. */
    fun explicit(pixels: IntArray): Float
}

/** The first model (docs/IMAGE-SHIELD.md): gore, explicit or safe. Not thread safe: use it from one thread. */
class ImageClassifier(assets: AssetManager) : PictureScorer {

    private val model = PictureModel(assets, "guard/image-shield.tflite", SIDE, answers = 3)

    override fun score(pixels: IntArray): ImageScore {
        val (gore, explicit, safe) = model.run(pixels)
        return ImageScore(gore, explicit, safe)
    }

    override fun close() = model.close()

    companion object {
        const val SIDE = 224
    }
}

/** The second model (docs/IMAGE-SHIELD.md): explicit or not. Not thread safe: use it from one thread. */
class SecondClassifier(assets: AssetManager) : SecondLook {

    private val model = PictureModel(assets, "guard/second-look.tflite", SIDE, answers = 1)

    override fun explicit(pixels: IntArray): Float = model.run(pixels).first()

    override fun close() = model.close()

    companion object {
        const val SIDE = 384
    }
}

/** A model file that takes a square picture with colours from 0 to 255. */
private class PictureModel(assets: AssetManager, path: String, private val side: Int, answers: Int) : AutoCloseable {

    private val interpreter = Interpreter(map(assets, path), Interpreter.Options().setNumThreads(THREADS))
    private val input = ByteBuffer.allocateDirect(
        side * side * CHANNELS * Float.SIZE_BYTES,
    ).order(ByteOrder.nativeOrder())
    private val output = arrayOf(FloatArray(answers))

    fun run(pixels: IntArray): FloatArray {
        require(pixels.size == side * side) { "Expected a $side by $side picture" }
        input.rewind()
        for (pixel in pixels) {
            input.putFloat((pixel ushr RED_SHIFT and BYTE_MASK).toFloat())
            input.putFloat((pixel ushr GREEN_SHIFT and BYTE_MASK).toFloat())
            input.putFloat((pixel and BYTE_MASK).toFloat())
        }
        input.rewind()
        interpreter.run(input, output)
        return output[0]
    }

    override fun close() = interpreter.close()

    private fun map(assets: AssetManager, path: String): ByteBuffer = assets.openFd(path).use { file ->
        FileInputStream(file.fileDescriptor).channel.use {
            it.map(FileChannel.MapMode.READ_ONLY, file.startOffset, file.declaredLength)
        }
    }

    private companion object {
        const val THREADS = 2
        const val CHANNELS = 3
        const val RED_SHIFT = 16
        const val GREEN_SHIFT = 8
        const val BYTE_MASK = 0xFF
    }
}
