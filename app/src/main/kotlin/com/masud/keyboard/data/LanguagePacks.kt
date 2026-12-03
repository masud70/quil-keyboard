package com.masud.keyboard.data

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import com.masud.keyboard.core.language.BundledLanguages
import com.masud.keyboard.core.language.LanguagePack
import com.masud.keyboard.core.language.LanguagePackLoader
import com.masud.keyboard.core.pack.ContentSource
import com.masud.keyboard.core.pack.LayeredContent
import com.masud.keyboard.core.pack.PackEntry
import com.masud.keyboard.core.pack.PackInstaller
import com.masud.keyboard.core.pack.mapFile
import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/** A language the keyboard can type, with where its files come from. */
class Language(
    val pack: LanguagePack,
    /** Its files: a downloaded pack's own first, then the bundled ones. */
    val content: ContentSource,
    /** Set for downloaded packs (FR-12). */
    val download: PackEntry? = null,
    /** The downloaded pack's folder. */
    private val dir: File? = null,
) {
    val id: String get() = pack.id

    /**
     * A cache key for [path]: bundled files are shared by every language, a pack's own files
     * belong to that pack.
     */
    fun cacheKey(path: String): String =
        if (dir != null && File(dir, path).isFile) "pack:$id:$path" else path
}

/**
 * Bundled language packs plus downloaded ones in `files/packs/` (FR-11, FR-12), loaded once per
 * process. Call [invalidate] when packs are installed or removed; the keyboard does that when
 * [com.masud.keyboard.core.settings.Languages.packsRevision] changes.
 */
object LanguagePacks {
    private const val TAG = "LanguagePacks"

    @Volatile
    private var languages: List<Language>? = null
    private val converters = HashMap<String, PhoneticConverter>()

    /**
     * The bundled assets. With [extractDir], [ContentSource.map] works too: binary assets are
     * extracted there once and memory-mapped.
     */
    fun bundled(assets: AssetManager, extractDir: File? = null): ContentSource = AssetContent(assets, extractDir)

    private fun extractDir(context: Context) = File(context.noBackupFilesDir, "assets")

    fun installer(context: Context): PackInstaller =
        PackInstaller(File(context.filesDir, "packs"), bundled(context.assets, extractDir(context)))

    fun all(context: Context): List<Language> =
        languages ?: synchronized(this) {
            languages ?: load(context.applicationContext).also { languages = it }
        }

    fun find(context: Context, id: String): Language? = all(context).firstOrNull { it.id == id }

    @Synchronized
    fun invalidate() {
        languages = null
        converters.keys.removeAll { it.startsWith("pack:") }
    }

    /** The converter for a phonetic language's rules; loaded on first use. */
    @Synchronized
    fun converter(language: Language, rulesId: String): PhoneticConverter {
        val path = "phonetic/$rulesId.json"
        return converters.getOrPut(language.cacheKey(path)) {
            PhoneticConverter(PhoneticRulesLoader.load(requireNotNull(language.content.read(path)) { "Missing $path" }))
        }
    }

    private fun load(context: Context): List<Language> {
        val bundled = bundled(context.assets, extractDir(context))
        val builtIn = BundledLanguages.all.map { id ->
            Language(LanguagePackLoader.load(requireNotNull(bundled.read("languages/$id.json")), id), bundled)
        }
        val installer = installer(context)
        val downloaded = installer.installed().mapNotNull { entry ->
            // A pack that no longer loads (say, after an app update changed a format) is skipped.
            runCatching {
                val dir = installer.dir(entry.id)
                val content = LayeredContent(dir, bundled)
                val pack = LanguagePackLoader.load(requireNotNull(content.read("languages/${entry.id}.json")), entry.id)
                Language(pack, content, entry, dir)
            }.onFailure { Log.w(TAG, "Skipping downloaded pack ${entry.id}", it) }.getOrNull()
        }
        return builtIn + downloaded.filter { d -> builtIn.none { it.id == d.id } }
    }

    private class AssetContent(private val assets: AssetManager, private val extractDir: File?) : ContentSource {
        override fun read(path: String): String? = try {
            assets.open(path).bufferedReader().use { it.readText() }
        } catch (_: FileNotFoundException) {
            null
        }

        /**
         * A compiled binary asset (suggestion data), memory-mapped so its pages belong to a file
         * and not the Java heap. Assets are compressed in the APK, so each is extracted once to
         * [extractDir] and mapped from there; its 12-byte header, which holds a checksum of the
         * contents, tells whether an extracted copy is still current after an app update.
         */
        override fun map(path: String): ByteBuffer? {
            val dir = extractDir ?: return null
            val header = ByteArray(HEADER)
            try {
                assets.open(path).use { input -> if (input.readUpTo(header) < HEADER) return null }
            } catch (_: FileNotFoundException) {
                return null
            }
            val file = File(dir, path)
            val current = file.isFile && file.inputStream().use { input ->
                val existing = ByteArray(HEADER)
                input.readUpTo(existing) == HEADER && existing.contentEquals(header)
            }
            if (!current) {
                file.parentFile?.mkdirs()
                // Both the keyboard and the settings app may get here at once: write a file of
                // our own, then rename it into place in one step.
                val temp = File(file.parentFile, "${file.name}.${android.os.Process.myPid()}.${System.nanoTime()}")
                try {
                    assets.open(path).use { input -> temp.outputStream().use { input.copyTo(it) } }
                    if (!temp.renameTo(file)) throw IOException("Could not extract $path")
                } finally {
                    temp.delete()
                }
            }
            return mapFile(file)
        }

        private fun InputStream.readUpTo(into: ByteArray): Int {
            var n = 0
            while (n < into.size) {
                val r = read(into, n, into.size - n)
                if (r < 0) break
                n += r
            }
            return n
        }

        private companion object {
            const val HEADER = 12
        }
    }
}
