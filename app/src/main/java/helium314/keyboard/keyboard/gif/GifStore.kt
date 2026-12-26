// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.gif

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import helium314.keyboard.latin.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Frost: the GIF library. GIFs the owner picked are copied into the app's own storage,
 * so the keyboard needs no media permission and nothing leaves the phone until it is sent.
 * They are served to apps through the clipboard file provider (path "gifs/").
 */
object GifStore {
    const val DIR = "gifs"
    const val MAX_BYTES = 20L * 1024 * 1024
    const val MIME = "image/gif"

    enum class Result { ADDED, NOT_A_GIF, TOO_BIG, FAILED }

    private val counter = AtomicInteger()

    fun dir(context: Context) = File(context.filesDir, DIR)

    /** Newest first. A GIF moves to the front when it is sent. */
    fun list(context: Context): List<File> =
        sortNewestFirst(dir(context).listFiles()?.filter { it.isFile && it.name.endsWith(".gif") }.orEmpty())

    fun sortNewestFirst(files: List<File>): List<File> =
        files.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })

    /** GIF files start with "GIF87a" or "GIF89a". */
    fun isGif(head: ByteArray, size: Int = head.size): Boolean {
        if (size < 6 || head.size < 6) return false
        fun at(i: Int, c: Char) = head[i] == c.code.toByte()
        return at(0, 'G') && at(1, 'I') && at(2, 'F') && at(3, '8') && (at(4, '7') || at(4, '9')) && at(5, 'a')
    }

    /** Copies one GIF into the library. */
    fun add(context: Context, input: InputStream): Result {
        val d = dir(context)
        d.mkdirs()
        val target = File(d, "gif-${System.currentTimeMillis()}-${counter.incrementAndGet()}.gif")
        val result = try {
            input.use { copyGif(it, target, MAX_BYTES) }
        } catch (e: IOException) {
            Result.FAILED
        }
        if (result != Result.ADDED) target.delete()
        return result
    }

    /** Checks the header, then copies at most [maxBytes]. On any result but ADDED the caller deletes [target]. */
    fun copyGif(input: InputStream, target: File, maxBytes: Long): Result {
        val head = ByteArray(6)
        var n = 0
        while (n < head.size) {
            val r = input.read(head, n, head.size - n)
            if (r < 0) break
            n += r
        }
        if (!isGif(head, n)) return Result.NOT_A_GIF
        var total = n.toLong()
        FileOutputStream(target).use { out ->
            out.write(head, 0, n)
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val r = input.read(buffer)
                if (r < 0) break
                total += r
                if (total > maxBytes) return Result.TOO_BIG
                out.write(buffer, 0, r)
            }
        }
        return Result.ADDED
    }

    // After the photo picker closes, the keyboard comes back for the same app. It opens the GIF panel again,
    // as long as that happens within RETURN_WINDOW_MS. Another app's text field does not use up the return.
    const val RETURN_WINDOW_MS = 5 * 60 * 1000L
    private var returnTo: String? = null
    private var returnBy = 0L

    fun expectReturn(packageName: String?, now: Long) {
        returnTo = packageName
        returnBy = now + RETURN_WINDOW_MS
    }

    fun takeReturn(packageName: String?, now: Long): Boolean {
        val expected = returnTo ?: return false
        if (now > returnBy) {
            returnTo = null
            return false
        }
        if (packageName != expected) return false
        returnTo = null
        return true
    }

    fun remove(file: File) = file.delete()

    fun markUsed(file: File) {
        file.setLastModified(System.currentTimeMillis())
    }

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.getString(R.string.clipboard_provider_authority), file)
}
