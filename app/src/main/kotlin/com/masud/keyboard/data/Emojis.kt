package com.masud.keyboard.data

import android.content.Context
import android.graphics.Paint
import androidx.annotation.WorkerThread
import com.masud.keyboard.core.emoji.EmojiCatalog
import com.masud.keyboard.core.emoji.EmojiRecents
import java.io.File

/**
 * Emoji for the panel (FR-04): Unicode's list in `assets/emoji/`, without the emoji this phone's
 * font can't draw, and the recently used ones, kept in the keyboard's private storage only.
 */
object Emojis {
    @Volatile
    private var catalog: EmojiCatalog? = null

    /** Reads the list and checks every emoji against the font: call off the main thread (about 50 ms). */
    @WorkerThread
    fun catalog(context: Context): EmojiCatalog = catalog ?: synchronized(this) {
        catalog ?: run {
            val text = context.assets.open("emoji/emoji.txt").bufferedReader().use { it.readText() }
            val paint = Paint()
            EmojiCatalog.parse(text).filter { paint.hasGlyph(it) }.also { catalog = it }
        }
    }

    /** The list if [catalog] has read it already; never reads anything. */
    fun loaded(): EmojiCatalog? = catalog

    private fun recentsFile(context: Context) = File(context.noBackupFilesDir, "emoji_recent.txt")

    fun readRecents(context: Context): EmojiRecents =
        runCatching { EmojiRecents.decode(recentsFile(context).readText()) }.getOrDefault(EmojiRecents())

    @WorkerThread
    fun saveRecents(context: Context, recents: EmojiRecents) {
        val file = recentsFile(context)
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(recents.encode())
        temp.renameTo(file)
    }
}
