package com.masud.keyboard.core.pack

import com.masud.keyboard.core.language.LanguagePack
import com.masud.keyboard.core.language.LanguagePackLoader
import com.masud.keyboard.core.layout.LayoutKind
import com.masud.keyboard.core.layout.LayoutLoader
import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import com.masud.keyboard.core.suggest.KeyProximity
import com.masud.keyboard.core.suggest.PhoneticWordSuggesterLoader
import com.masud.keyboard.core.suggest.WordSuggesterLoader
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/** Reads a content file such as `layouts/en_qwerty.json`, or returns null if there is none. */
fun interface ContentSource {
    fun read(path: String): String?

    /** A binary file, memory-mapped where possible (compiled suggestion data), or null if missing. */
    fun map(path: String): ByteBuffer? = null
}

/** A pack's own files first, then the bundled ones it may build on (such as a bundled layout). */
class LayeredContent(private val dir: File, private val bundled: ContentSource) : ContentSource {
    override fun read(path: String): String? =
        File(dir, path).takeIf { it.isFile }?.readText() ?: bundled.read(path)

    override fun map(path: String): ByteBuffer? =
        File(dir, path).takeIf { it.isFile }?.let(::mapFile) ?: bundled.map(path)
}

/** Maps [file] read-only; the mapping stays valid after the file is closed. */
fun mapFile(file: File): ByteBuffer = FileInputStream(file).use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length()) }

/**
 * Installs downloaded language packs (FR-12) into `<packsDir>/<id>/`. An archive is a zip with
 * the same folders as the bundled assets (`languages/`, `layouts/`, `phonetic/`, `suggest/`).
 *
 * Nothing is trusted: the archive must match the index's size and SHA-256, only known file paths
 * are unpacked (no `..`, no absolute paths, size and count limits), every file must load and
 * validate, a pack may not replace bundled files, and the new pack replaces the old one in a
 * single rename, so a failed install leaves the previous version working.
 */
class PackInstaller(private val packsDir: File, private val bundled: ContentSource) {

    /** Checks a downloaded archive against its index entry. */
    fun verify(archive: File, entry: PackEntry) {
        val size = archive.length()
        if (size != entry.size) throw PackException("The download is $size bytes; the index says ${entry.size}")
        val hash = sha256(archive)
        if (hash != entry.sha256) throw PackException("The download's SHA-256 does not match the index")
    }

    /** Verifies, unpacks, validates and installs [archive]; returns the pack's folder. */
    fun install(entry: PackEntry, archive: File): File {
        verify(archive, entry)
        packsDir.mkdirs()
        val staging = File(packsDir, ".tmp-${entry.id}-${System.nanoTime()}")
        try {
            unpack(archive, staging, entry.id)
            validate(entry.id, staging)
            File(staging, METADATA).writeText(json.encodeToString(PackEntry.serializer(), entry))
            return swapIn(entry.id, staging)
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    fun uninstall(id: String) {
        val dir = File(packsDir, id)
        if (!dir.exists()) return
        // Rename first so a half-deleted pack is never seen as installed.
        val trash = File(packsDir, ".old-$id-${System.nanoTime()}")
        if (!dir.renameTo(trash)) throw PackException("Could not remove the $id pack")
        trash.deleteRecursively()
    }

    /** Installed packs, as recorded when each was installed. */
    fun installed(): List<PackEntry> =
        packsDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }.orEmpty()
            .sortedBy { it.name }
            .mapNotNull { dir ->
                runCatching { json.decodeFromString(PackEntry.serializer(), File(dir, METADATA).readText()) }
                    .getOrNull()?.takeIf { it.id == dir.name }
            }

    fun dir(id: String): File = File(packsDir, id)

    /** Removes staging and trash folders left by an install or removal that was interrupted. */
    fun cleanUp() {
        packsDir.listFiles { f -> f.name.startsWith(".tmp-") || f.name.startsWith(".old-") }.orEmpty()
            .forEach { it.deleteRecursively() }
    }

    private fun unpack(archive: File, into: File, id: String) {
        into.mkdirs()
        val allowed = allowedPaths(id)
        var files = 0
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        try {
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = e.name
                    if (allowed.none { it.matches(name) }) throw PackException("The pack contains an unexpected file: $name")
                    if (++files > MAX_FILES) throw PackException("The pack has too many files")
                    val out = File(into, name)
                    // The patterns above already rule out "..", but check the real path too.
                    if (!out.canonicalPath.startsWith(into.canonicalPath + File.separator)) {
                        throw PackException("The pack contains an unsafe path: $name")
                    }
                    if (out.exists()) throw PackException("The pack lists $name twice")
                    out.parentFile.mkdirs()
                    out.outputStream().buffered().use { sink ->
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > MAX_UNPACKED) throw PackException("The pack is too large when unpacked")
                            sink.write(buffer, 0, n)
                        }
                    }
                }
            }
        } catch (e: ZipException) {
            throw PackException("The pack is not a valid zip file", e)
        } catch (e: IOException) {
            throw PackException("Could not unpack the pack: ${e.message}", e)
        }
    }

    /** Loads everything in the pack, and everything it points to, with the normal loaders. */
    private fun validate(id: String, dir: File) {
        val content = LayeredContent(dir, bundled)
        fun require(path: String): String = content.read(path) ?: throw PackException("The pack needs $path, which is missing")
        fun <T> check(what: String, block: () -> T): T = try {
            block()
        } catch (e: PackException) {
            throw e
        } catch (e: Exception) {
            throw PackException("$what: ${e.message}", e)
        }

        // A pack adds files; it never replaces bundled ones (which would change other languages).
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            val path = file.relativeTo(dir).invariantSeparatorsPath
            if (!path.endsWith(".txt") && bundled.read(path) != null) throw PackException("The pack would replace the bundled $path")
        }
        File(dir, "suggest").listFiles().orEmpty().forEach { d ->
            if (bundled.read("suggest/${d.name}/${WordSuggesterLoader.WORDS}") != null) throw PackException("The pack would replace the bundled suggestions ${d.name}")
        }

        val languageText = File(dir, "languages/$id.json").takeIf { it.isFile }?.readText()
            ?: throw PackException("The pack has no languages/$id.json")
        val language: LanguagePack = check("languages/$id.json") { LanguagePackLoader.load(languageText, id) }

        File(dir, "layouts").listFiles().orEmpty().forEach { f ->
            check("layouts/${f.name}") { LayoutLoader.load(f.readText(), f.nameWithoutExtension) }
        }
        check("layout ${language.layout}") {
            val layout = LayoutLoader.load(require("layouts/${language.layout}.json"), language.layout)
            if (layout.kind != LayoutKind.TEXT) throw PackException("Layout ${language.layout} is not a text layout")
        }

        File(dir, "phonetic").listFiles { f -> f.extension == "json" }.orEmpty().forEach { f ->
            check("phonetic/${f.name}") { PhoneticRulesLoader.load(f.readText()) }
        }
        (listOfNotNull(language.phoneticRules) + language.alternativeRules).forEach { rules ->
            check("phonetic rules $rules") { PhoneticRulesLoader.load(require("phonetic/$rules.json")) }
        }

        val suggestionSets = (File(dir, "suggest").listFiles().orEmpty().map { it.name } + listOfNotNull(language.suggestions)).toSet()
        suggestionSets.forEach { s ->
            check("suggestions $s") {
                val read = { file: String -> content.read("suggest/$s/$file") }
                val map = { file: String -> content.map("suggest/$s/$file") }
                val rules = language.phoneticRules
                if (rules != null) {
                    val converter = PhoneticConverter(PhoneticRulesLoader.load(require("phonetic/$rules.json")))
                    PhoneticWordSuggesterLoader.load(read, KeyProximity.QWERTY, converter::convert, map = map)
                } else {
                    WordSuggesterLoader.load(read, KeyProximity.QWERTY, map = map)
                }
            }
        }
    }

    private fun swapIn(id: String, staging: File): File {
        val target = File(packsDir, id)
        val old = File(packsDir, ".old-$id-${System.nanoTime()}")
        if (target.exists() && !target.renameTo(old)) throw PackException("Could not replace the installed $id pack")
        if (!staging.renameTo(target)) {
            old.renameTo(target) // Put the previous version back.
            throw PackException("Could not install the $id pack")
        }
        old.deleteRecursively()
        return target
    }

    companion object {
        const val METADATA = "pack.json"
        const val MAX_FILES = 4096
        const val MAX_UNPACKED: Long = 256L * 1024 * 1024

        private val json = Json { ignoreUnknownKeys = true }
        private const val NAME = "[a-z][a-z0-9_]*"

        /** Every path a pack for language [id] may contain. */
        fun allowedPaths(id: String): List<Regex> = listOf(
            Regex("languages/${Regex.escape(id)}\\.json"),
            Regex("layouts/$NAME\\.json"),
            Regex("phonetic/$NAME\\.json"),
            Regex("suggest/$NAME/(?:words|next|corrections|autocorrect|NOTICE)\\.txt"),
            Regex("suggest/$NAME/keys\\.json"),
            Regex("suggest/$NAME/(?:words|next)\\.bin"),
            Regex("(?:(?:languages|layouts|phonetic|suggest/$NAME)/)?LICEN[CS]E[A-Za-z0-9._-]*\\.txt"),
        )

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
