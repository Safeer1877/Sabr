package app.sabr.recitation

import android.content.Context
import app.sabr.content.Web
import app.sabr.core.quran.Quran
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Recited ayahs. Each is fetched once and then stays on the phone, so it can be heard again without internet. */
class RecitationStore(context: Context) {
    private val folder = File(context.filesDir, "recitation")
    private val one = Mutex()

    /** The file of one ayah, fetched first if it has never been heard. Throws IOException without internet. */
    suspend fun file(reciter: Reciter, quran: Quran, ayah: Int): File {
        val name = name(quran, ayah)
        val file = File(File(folder, reciter.name), name)
        one.withLock {
            if (!file.exists()) Web.save("https://everyayah.com/data/${reciter.folder}/$name", file, MOST_BYTES)
        }
        return file
    }

    fun isHere(reciter: Reciter, quran: Quran, ayah: Int): Boolean =
        File(File(folder, reciter.name), name(quran, ayah)).exists()

    suspend fun megabytes(): Int = withContext(Dispatchers.IO) {
        (folder.walkBottomUp().filter(File::isFile).sumOf(File::length) / MEGABYTE).toInt()
    }

    suspend fun clear() = withContext(Dispatchers.IO) { folder.deleteRecursively() }

    private fun name(quran: Quran, ayah: Int) =
        "%03d%03d.mp3".format(Locale.ROOT, quran.sura(ayah).number, quran.inSura(ayah))

    private companion object {
        const val MOST_BYTES = 24L * 1024 * 1024
        const val MEGABYTE = 1024L * 1024
    }
}
