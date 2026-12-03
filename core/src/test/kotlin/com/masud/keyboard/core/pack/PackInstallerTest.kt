package com.masud.keyboard.core.pack

import com.masud.keyboard.core.language.LanguagePackLoader
import com.masud.keyboard.core.layout.LayoutLoader
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** FR-12: downloaded packs are checked before they are installed, and never half-installed. */
class PackInstallerTest {
    private val assetsDir = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val sourcesDir = File(requireNotNull(System.getProperty("packSourcesDir")))
    private val bundled = ContentSource { path -> File(assetsDir, path).takeIf { it.isFile }?.readText() }
    private val work = Files.createTempDirectory("packs").toFile()
    private val installer = PackInstaller(File(work, "packs"), bundled)

    @AfterTest
    fun cleanUp() {
        work.deleteRecursively()
    }

    private fun zip(files: Map<String, String>): File {
        val file = File.createTempFile("pack", ".zip", work)
        ZipOutputStream(file.outputStream()).use { out ->
            files.forEach { (name, text) ->
                out.putNextEntry(ZipEntry(name))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        return file
    }

    private fun entry(archive: File, id: String, version: Int = 1) = PackEntry(
        id = id, name = id, nativeName = id, version = version, url = "https://example.org/$id.zip",
        size = archive.length(), sha256 = PackInstaller.sha256(archive), licence = "Apache-2.0",
    )

    private fun source(id: String): Map<String, String> =
        File(sourcesDir, id).walkTopDown().filter { it.isFile && it.name != "release.json" }
            .associate { it.relativeTo(File(sourcesDir, id)).invariantSeparatorsPath to it.readText() }

    private fun install(files: Map<String, String>, id: String, version: Int = 1): File {
        val archive = zip(files)
        return installer.install(entry(archive, id, version), archive)
    }

    @Test
    fun `every pack in packs installs and loads`() {
        val ids = sourcesDir.listFiles { f -> f.isDirectory }.orEmpty().map { it.name }.sorted()
        assertTrue(ids.containsAll(listOf("de", "es", "fr")), "$ids")
        for (id in ids) {
            assertTrue(File(sourcesDir, "$id/release.json").readText().contains("\"version\""), "$id: release.json")
            val dir = install(source(id), id)
            val content = LayeredContent(dir, bundled)
            val pack = LanguagePackLoader.load(content.read("languages/$id.json")!!, id)
            LayoutLoader.load(content.read("layouts/${pack.layout}.json")!!, pack.layout)
        }
        assertEquals(ids, installer.installed().map { it.id })
    }

    @Test
    fun `a pack can use a bundled layout`() {
        val lang = """{"schemaVersion":1,"id":"en_gb","name":"English (UK)","nativeName":"English (UK)","locale":"en-GB","layout":"en_qwerty"}"""
        val dir = install(mapOf("languages/en_gb.json" to lang), "en_gb")
        assertTrue(LayeredContent(dir, bundled).read("layouts/en_qwerty.json") != null)
    }

    @Test
    fun `downloads that do not match the index are rejected`() {
        val archive = zip(source("fr"))
        val good = entry(archive, "fr")
        assertFailsWith<PackException> { installer.install(good.copy(sha256 = "0".repeat(64)), archive) }
        assertFailsWith<PackException> { installer.install(good.copy(size = good.size + 1), archive) }
        assertTrue(installer.installed().isEmpty())
    }

    @Test
    fun `unsafe or unexpected files are rejected`() {
        val fr = source("fr")
        for (bad in listOf("../evil.json", "/abs/layouts/x.json", "layouts/../../x.json", "languages/de.json", "classes.dex", "layouts/X.json")) {
            val e = assertFailsWith<PackException>(bad) { install(fr + (bad to "{}"), "fr") }
            assertTrue("unexpected" in e.message!! || "unsafe" in e.message!!, "$bad: ${e.message}")
        }
        assertFalse(File(work, "evil.json").exists())
        assertTrue(installer.installed().isEmpty())
    }

    @Test
    fun `a pack may not replace bundled files`() {
        val e = assertFailsWith<PackException> { install(source("fr") + ("layouts/en_qwerty.json" to "{}"), "fr") }
        assertTrue("bundled" in e.message!!, e.message)
        val bn = File(assetsDir, "languages/bn.json").readText()
        assertFailsWith<PackException> { install(mapOf("languages/bn.json" to bn), "bn") }
    }

    @Test
    fun `broken content is rejected with the file named`() {
        val fr = source("fr")
        val e = assertFailsWith<PackException> { install(fr + ("layouts/fr_azerty.json" to "{\"schemaVersion\":1}"), "fr") }
        assertTrue("fr_azerty" in e.message!!, e.message)
        assertFailsWith<PackException> { install(fr - "layouts/fr_azerty.json", "fr") }
        assertFailsWith<PackException> { install(mapOf("layouts/fr_azerty.json" to fr.getValue("layouts/fr_azerty.json")), "fr") }
        val notZip = File(work, "x.zip").apply { writeText("not a zip") }
        assertFailsWith<PackException> { installer.install(entry(notZip, "fr"), notZip) }
    }

    @Test
    fun `a failed update keeps the installed version, and removal deletes it`() {
        install(source("fr"), "fr", version = 1)
        assertFailsWith<PackException> { install(source("fr") - "layouts/fr_azerty.json", "fr", version = 2) }
        assertEquals(listOf(1), installer.installed().map { it.version })
        install(source("fr"), "fr", version = 2)
        assertEquals(listOf(2), installer.installed().map { it.version })
        assertTrue(File(work, "packs").listFiles()!!.none { it.name.startsWith(".") }, "no staging folders left")
        installer.uninstall("fr")
        assertTrue(installer.installed().isEmpty())
        assertFalse(installer.dir("fr").exists())
    }

    @Test
    fun `the index resolves relative URLs and drops bad entries`() {
        val sha = "a".repeat(64)
        val text = """{"schemaVersion":1,"future":true,"packs":[
            {"id":"fr","name":"French","nativeName":"Français","version":1,"url":"fr-1.zip","size":10,"sha256":"$sha","licence":"Apache-2.0"},
            {"id":"de","name":"German","nativeName":"Deutsch","version":1,"url":"http://example.org/de.zip","size":10,"sha256":"$sha","licence":"Apache-2.0"},
            {"id":"es","name":"Spanish","nativeName":"Español","version":1,"url":"es.zip","size":10,"sha256":"BAD","licence":"Apache-2.0"},
            {"id":"fr","name":"French","nativeName":"Français","version":2,"url":"fr-2.zip","size":10,"sha256":"$sha","licence":"Apache-2.0"}
        ]}"""
        val result = PackIndexLoader.load(text, "https://github.com/o/r/releases/download/language-packs/index.json")
        assertEquals(listOf("https://github.com/o/r/releases/download/language-packs/fr-1.zip"), result.packs.map { it.url })
        assertEquals(3, result.problems.size, "${result.problems}")
        // A local test server may use http when the caller allows it.
        val local = PackIndexLoader.load(text, "http://127.0.0.1:8765/index.json") { it.host == "127.0.0.1" }
        assertEquals("http://127.0.0.1:8765/fr-1.zip", local.packs.first().url)
        assertFailsWith<PackException> { PackIndexLoader.load("""{"schemaVersion":2,"packs":[]}""", "https://x.org/i.json") }
        assertFalse(PackIndexLoader.isAllowed(URI("file:///sdcard/x.zip")))
    }
}
