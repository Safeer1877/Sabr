package app.sabr.blocklist

import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration

data class PinnedSource(val category: String, val sha256: String, val url: String) {
    companion object {
        private const val FIELD_COUNT = 3

        fun parseAll(text: String): List<PinnedSource> = text.lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val fields = line.split(Regex("\\s+"))
                require(fields.size == FIELD_COUNT) { "Expected category, sha256 and url in: $line" }
                PinnedSource(fields[0], fields[1].lowercase(), fields[2])
            }
            .toList()
    }
}

class IntegrityException(message: String) : Exception(message)

fun interface SourceFetcher {
    fun fetch(source: PinnedSource): String
}

class PinnedSourceFetcher(private val cacheDirectory: File) : SourceFetcher {

    private val client: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
        .build()

    override fun fetch(source: PinnedSource): String {
        val cached = File(cacheDirectory.apply { mkdirs() }, "${source.sha256}.txt")
        if (cached.exists() && sha256(cached.readBytes()) == source.sha256) return cached.readText()
        val bytes = download(source.url)
        val actual = sha256(bytes)
        if (actual != source.sha256) {
            throw IntegrityException("${source.url} has SHA-256 $actual but ${source.sha256} is pinned")
        }
        cached.writeBytes(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun download(url: String): ByteArray {
        val request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(TIMEOUT_SECONDS)).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
        if (response.statusCode() != HTTP_OK) throw IntegrityException("$url answered HTTP ${response.statusCode()}")
        return response.body()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TIMEOUT_SECONDS = 120L
        const val HTTP_OK = 200
    }
}
