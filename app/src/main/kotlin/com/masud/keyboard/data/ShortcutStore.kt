package com.masud.keyboard.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.masud.keyboard.core.suggest.TextShortcuts
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * The user's text shortcuts, in the app's private storage only, like learned words. The
 * settings app edits them and the keyboard sees the changes live.
 */
object ShortcutStore {
    private const val FILE = "datastore/text_shortcuts.json"

    @Volatile
    private var store: DataStore<TextShortcuts>? = null

    fun get(context: Context): DataStore<TextShortcuts> =
        store ?: synchronized(this) {
            store ?: MultiProcessDataStoreFactory.create(
                serializer = TextShortcutsSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { TextShortcuts() },
                produceFile = { File(context.applicationContext.filesDir, FILE) },
            ).also { store = it }
        }
}

private object TextShortcutsSerializer : Serializer<TextShortcuts> {
    override val defaultValue = TextShortcuts()

    override suspend fun readFrom(input: InputStream): TextShortcuts =
        try {
            TextShortcuts.decode(input.readBytes().decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("Unreadable shortcuts", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Unreadable shortcuts", e)
        }

    override suspend fun writeTo(t: TextShortcuts, output: OutputStream) {
        output.write(TextShortcuts.encode(t).encodeToByteArray())
    }
}
