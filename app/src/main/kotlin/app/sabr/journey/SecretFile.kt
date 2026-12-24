package app.sabr.journey

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/** How something is written as text, and what it is before anything was written. */
class SecretFormat<T : Any>(val empty: T, val encode: (T) -> String, val decode: (String) -> T?)

/**
 * Something private that belongs to the user alone. It is sealed with a key that never leaves the
 * phone's secure hardware, and is kept out of backups. The app sees every change at once; the file
 * follows on the [writer]'s thread, and changes in quick succession are written together.
 *
 * On some phones the secure hardware stumbles for a moment. A file that could not be read is therefore
 * never taken for an empty one: the changes are remembered, and made to what it holds once it can be read.
 */
open class SecretFile<T : Any>(
    context: Context,
    private val name: String,
    private val format: SecretFormat<T>,
    private val writer: Executor,
    private val onFailed: (Throwable) -> Unit,
    private val seal: Seal = KeystoreSeal("sabr.$name"),
) {
    private val file = File(context.noBackupFilesDir, name)
    private val aside = File(file.path + ".unread")
    private val isWaiting = AtomicBoolean()

    /** The changes made before the file could be read. Null once it was. */
    private var unread: MutableList<(T) -> T>? = null
    private val mutableValue = MutableStateFlow(load())
    val value: StateFlow<T> = mutableValue.asStateFlow()

    @Synchronized
    fun update(change: (T) -> T) {
        mutableValue.value = change(mutableValue.value)
        unread?.add(change)
        if (isWaiting.getAndSet(true)) return
        writer.execute {
            isWaiting.set(false)
            runCatching {
                readAgain()
                save(mutableValue.value)
            }.onFailure(onFailed)
        }
    }

    /** Removes the file and its key, so no copy of it can ever be read again. */
    @Synchronized
    fun erase() {
        mutableValue.value = format.empty
        unread = null
        writer.execute {
            runCatching {
                file.delete()
                aside.delete()
                seal.forget()
            }.onFailure(onFailed)
        }
    }

    private fun load(): T {
        if (!file.exists()) return format.empty
        return runCatching { read() }.onFailure {
            unread = mutableListOf()
            onFailed(it)
        }.getOrDefault(format.empty)
    }

    private fun read(): T = checkNotNull(format.decode(String(seal.open(file.readBytes())))) {
        "The file $name is not what Sabr wrote"
    }

    /** Before anything is written over a file that could not be read. If it still cannot be, it is put aside. */
    private fun readAgain() {
        if (synchronized(this) { unread } == null) return
        val kept = (1..TRIES).firstNotNullOfOrNull { attempt ->
            if (attempt > 1) Thread.sleep(PAUSE_MILLIS)
            runCatching { read() }.getOrNull()
        }
        synchronized(this) {
            val changes = unread ?: return
            if (kept != null) {
                mutableValue.value = changes.fold(kept) { value, change -> change(value) }
            } else {
                file.renameTo(
                    aside,
                )
            }
            unread = null
        }
    }

    private fun save(value: T) {
        val next = File(file.path + ".new")
        next.writeBytes(seal.close(format.encode(value).toByteArray()))
        check(next.renameTo(file)) { "Could not replace the file $name" }
    }

    private companion object {
        const val TRIES = 3
        const val PAUSE_MILLIS = 300L
    }
}
