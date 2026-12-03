package com.masud.keyboard.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.masud.keyboard.core.settings.KeyboardSettings
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * The single settings store. Multi-process, because the settings app runs in its own process
 * (`:settings`) and the keyboard must see every change live (e.g. the theme editor).
 */
object SettingsStore {
    private const val FILE = "datastore/keyboard_settings.json"

    @Volatile
    private var store: DataStore<KeyboardSettings>? = null

    fun get(context: Context): DataStore<KeyboardSettings> =
        store ?: synchronized(this) {
            store ?: MultiProcessDataStoreFactory.create(
                serializer = KeyboardSettingsSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { KeyboardSettings() },
                produceFile = { File(context.applicationContext.filesDir, FILE) },
            ).also { store = it }
        }

    /**
     * Reads the settings file directly, without DataStore. Only for the keyboard's first frame,
     * which can't wait for DataStore to start and must not block the main thread on it.
     * DataStore replaces files atomically, so this sees either the old or the new settings.
     */
    fun readSnapshot(context: Context): KeyboardSettings {
        val file = File(context.applicationContext.filesDir, FILE)
        return runCatching { KeyboardSettings.decode(file.readText()) }.getOrDefault(KeyboardSettings())
    }
}

private object KeyboardSettingsSerializer : Serializer<KeyboardSettings> {
    override val defaultValue = KeyboardSettings()

    override suspend fun readFrom(input: InputStream): KeyboardSettings =
        try {
            KeyboardSettings.decode(input.readBytes().decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("Unreadable keyboard settings", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Unreadable keyboard settings", e)
        }

    override suspend fun writeTo(t: KeyboardSettings, output: OutputStream) {
        output.write(KeyboardSettings.encode(t).encodeToByteArray())
    }
}
