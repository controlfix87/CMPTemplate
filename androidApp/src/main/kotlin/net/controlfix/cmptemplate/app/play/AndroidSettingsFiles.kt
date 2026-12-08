package net.controlfix.cmptemplate.app.play

import android.content.Context
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.controlfix.cmptemplate.feature.about.domain.SettingsFiles

/**
 * The system's file picker (Storage Access Framework): no storage permission. The visible activity attaches its two
 * launchers; a result delivered to a recreated activity still completes the waiting call.
 */
class AndroidSettingsFiles(private val context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) : SettingsFiles {
    override val supported = true

    private var create: ActivityResultLauncher<String>? = null
    private var pick: ActivityResultLauncher<Array<String>>? = null
    private var pending: CompletableDeferred<Uri?>? = null

    fun attach(create: ActivityResultLauncher<String>, pick: ActivityResultLauncher<Array<String>>) {
        this.create = create
        this.pick = pick
    }

    fun detach(create: ActivityResultLauncher<String>) {
        if (this.create !== create) return
        this.create = null
        this.pick = null
    }

    fun onResult(uri: Uri?) {
        pending?.complete(uri)
    }

    private suspend fun ask(launch: () -> Unit): Uri? {
        pending?.complete(null)
        val result = CompletableDeferred<Uri?>().also { pending = it }
        launch()
        return result.await()
    }

    override suspend fun save(suggestedName: String, content: String): Boolean? {
        val launcher = create ?: return false
        val uri = ask { launcher.launch(suggestedName) } ?: return null
        return withContext(io) {
            runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(content.toByteArray()) } }.isSuccess
        }
    }

    override suspend fun open(maxChars: Int): Result<String>? {
        val launcher = pick ?: return Result.failure(IllegalStateException("no screen"))
        val uri = ask { launcher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } ?: return null
        return withContext(io) {
            runCatching {
                // One character more than allowed, so an oversized file is seen as such and not cut to size.
                context.contentResolver.openInputStream(uri)!!.reader().use { reader ->
                    val buffer = CharArray(maxChars + 1)
                    var length = 0
                    while (length < buffer.size) {
                        val read = reader.read(buffer, length, buffer.size - length)
                        if (read < 0) break
                        length += read
                    }
                    String(buffer, 0, length)
                }
            }
        }
    }
}
