package app.sabr.content

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches a file the user asked for: a translation or a recitation. Sabr uses this for nothing else. The
 * request says nothing about the user or the phone beyond what every download does, only [hosts] are
 * ever asked, and only over an encrypted connection.
 */
object Web {
    val hosts = setOf("quranenc.com", "everyayah.com")
    private const val TIMEOUT_MILLIS = 20_000
    private const val BUFFER = 64 * 1024
    private const val WHOLE = 100

    /** Saves [address] as [target], which appears only once it has arrived in full. [onPart] gets 0 to 100. */
    suspend fun save(address: String, target: File, mostBytes: Long, onPart: (Int) -> Unit = {}) {
        withContext(Dispatchers.IO) {
            target.parentFile?.mkdirs()
            val part = File(target.path + ".part")
            try {
                val length = open(address, mostBytes) { input, expected ->
                    val sum = part.outputStream().use { output ->
                        copy(input, output, mostBytes) { sum -> onPart(sum, expected, onPart) }
                    }
                    needs(expected <= 0 || sum == expected) { "The file broke off" }
                    sum
                }
                needs(length > 0 && part.renameTo(target)) { "The file could not be kept" }
            } finally {
                // When all went well it has its real name by now.
                part.delete()
            }
        }
    }

    private fun onPart(sum: Long, expected: Long, onPart: (Int) -> Unit) {
        if (expected > 0) onPart((sum * WHOLE / expected).toInt())
    }

    private inline fun CoroutineScope.copy(
        input: InputStream,
        output: OutputStream,
        mostBytes: Long,
        onSum: (Long) -> Unit,
    ): Long {
        val buffer = ByteArray(BUFFER)
        var sum = 0L
        while (true) {
            ensureActive()
            val count = input.read(buffer)
            if (count < 0) return sum
            sum += count
            needs(sum <= mostBytes) { TOO_LARGE }
            output.write(buffer, 0, count)
            onSum(sum)
        }
    }

    private inline fun <T> open(address: String, mostBytes: Long, use: (InputStream, Long) -> T): T {
        val url = URL(address)
        needs(url.protocol == "https" && url.host in hosts) { "Sabr does not ask ${url.host}" }
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", "Sabr")
        try {
            val answer = connection.responseCode
            needs(answer == HttpURLConnection.HTTP_OK) { "Answer $answer" }
            needs(connection.contentLengthLong <= mostBytes) { TOO_LARGE }
            return connection.inputStream.use { use(it, connection.contentLengthLong) }
        } finally {
            connection.disconnect()
        }
    }

    private inline fun needs(isSo: Boolean, otherwise: () -> String) {
        if (!isSo) throw IOException(otherwise())
    }

    private const val TOO_LARGE = "The file is larger than it can be"
}
