package app.sabr

import android.os.Looper
import android.os.SystemClock
import android.util.Log
import org.junit.runner.Description
import org.junit.runner.notification.RunListener

/**
 * Writes down what the main thread is at, twenty times a second, from the start of a test until its process
 * ends. Android closes an app whose main thread is busy for five seconds, and says nothing about what kept it.
 * Runs of chosen tests use it, see scripts/device-tests.sh.
 */
class MainThreadWatch : RunListener() {

    override fun testStarted(description: Description) {
        val main = Looper.getMainLooper().thread
        Thread({
            while (true) {
                val stack = main.stackTrace
                if (stack.isNotEmpty() && stack[0].methodName != WAITING) Log.i(TAG, stack.inShort())
                drawing()?.stackTrace?.takeIf { it.isNotEmpty() && it[0].methodName != "wait" }?.let {
                    Log.i(TAG, "3D " + it.inShort())
                }
                SystemClock.sleep(PERIOD_MILLIS)
            }
        }, TAG).apply { isDaemon = true }.start()
    }

    /** The thread that paints the window in 3D. */
    private fun drawing(): Thread? {
        val all = arrayOfNulls<Thread>(MOST_THREADS)
        Thread.enumerate(all)
        return all.lastOrNull { it?.name?.startsWith("GLThread") == true }
    }

    /** What it does this very moment, and which of Sabr's own functions led there. */
    private fun Array<StackTraceElement>.inShort(): String {
        val own = filter { it.className.startsWith("app.sabr") }
        val roots = takeLast(ROOTS + LOOPER_FRAMES).dropLast(LOOPER_FRAMES)
        return listOf(take(NOW), own.take(OWN), roots).joinToString(" || ") { part ->
            part.joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        }
    }

    private companion object {
        const val TAG = "MainThreadWatch"
        const val WAITING = "nativePollOnce"
        const val MOST_THREADS = 200
        const val PERIOD_MILLIS = 50L
        const val NOW = 7
        const val OWN = 6
        const val ROOTS = 8
        const val LOOPER_FRAMES = 6
    }
}
