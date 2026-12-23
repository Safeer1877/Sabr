package app.sabr.guard

import android.content.res.AssetManager
import app.sabr.core.guard.ImageScore
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** Says how likely a 224 by 224 picture is to be explicit. */
interface PictureScorer : AutoCloseable {
    /** [pixels] are ARGB, row by row. */
    fun score(pixels: IntArray): ImageScore
}

/**
 * The on-device picture model (docs/IMAGE-SHIELD.md). It takes a 224 by 224 picture and answers how
 * likely it is to be gore, explicit or safe. Not thread safe: use it from one thread.
 */
class ImageClassifier(assets: AssetManager) : PictureScorer {

    private val interpreter = Interpreter(model(assets), Interpreter.Options().setNumThreads(THREADS))
    private val input = ByteBuffer.allocateDirect(
        SIDE * SIDE * CHANNELS * Float.SIZE_BYTES,
    ).order(ByteOrder.nativeOrder())
    private val output = arrayOf(FloatArray(CLASSES))

    override fun score(pixels: IntArray): ImageScore {
        require(pixels.size == SIDE * SIDE) { "Expected a $SIDE by $SIDE picture" }
        input.rewind()
        for (pixel in pixels) {
            input.putFloat((pixel ushr RED_SHIFT and BYTE_MASK).toFloat())
            input.putFloat((pixel ushr GREEN_SHIFT and BYTE_MASK).toFloat())
            input.putFloat((pixel and BYTE_MASK).toFloat())
        }
        input.rewind()
        interpreter.run(input, output)
        val (gore, explicit, safe) = output[0]
        return ImageScore(gore, explicit, safe)
    }

    override fun close() = interpreter.close()

    private fun model(assets: AssetManager): ByteBuffer = assets.openFd(MODEL_PATH).use { file ->
        FileInputStream(file.fileDescriptor).channel.use {
            it.map(FileChannel.MapMode.READ_ONLY, file.startOffset, file.declaredLength)
        }
    }

    companion object {
        const val SIDE = 224
        private const val MODEL_PATH = "guard/image-shield.tflite"
        private const val THREADS = 2
        private const val CHANNELS = 3
        private const val CLASSES = 3
        private const val RED_SHIFT = 16
        private const val GREEN_SHIFT = 8
        private const val BYTE_MASK = 0xFF
    }
}
