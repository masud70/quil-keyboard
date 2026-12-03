package com.masud.keyboard.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.masud.keyboard.core.suggest.LearnedWords
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * The user's learned words (FR-33), in the app's private storage only (NFR-10). Multi-process:
 * the keyboard adds words and the settings app lists and deletes them, each seeing the other's
 * changes live. A file of its own, so typed words never mix with settings; the app has no
 * cloud backup (allowBackup is off).
 */
object LearnedStore {
    private const val FILE = "datastore/learned_words.json"

    @Volatile
    private var store: DataStore<LearnedWords>? = null

    fun get(context: Context): DataStore<LearnedWords> =
        store ?: synchronized(this) {
            store ?: MultiProcessDataStoreFactory.create(
                serializer = LearnedWordsSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { LearnedWords() },
                produceFile = { File(context.applicationContext.filesDir, FILE) },
            ).also { store = it }
        }
}

private object LearnedWordsSerializer : Serializer<LearnedWords> {
    override val defaultValue = LearnedWords()

    override suspend fun readFrom(input: InputStream): LearnedWords =
        try {
            LearnedWords.decode(input.readBytes().decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("Unreadable learned words", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Unreadable learned words", e)
        }

    override suspend fun writeTo(t: LearnedWords, output: OutputStream) {
        output.write(LearnedWords.encode(t).encodeToByteArray())
    }
}
