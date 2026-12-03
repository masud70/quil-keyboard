package com.masud.keyboard.core.language

import com.masud.keyboard.core.pack.PackIndexLoader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Phonetic languages are marked, so a keyboard and its phonetic twin can't be confused. */
class PhoneticMarkTest {
    private val packs = File(requireNotNull(System.getProperty("packSourcesDir")))
    private fun pack(id: String) = LanguagePackLoader.load(File(packs, "$id/languages/$id.json").readText(), id)

    @Test
    fun `the space bar marks phonetic languages`() {
        assertEquals("Српски", pack("sr").spaceBarName)
        assertEquals("Abc → Српски", pack("sr_phonetic").spaceBarName)
        assertEquals("Abc → বাংলা", pack("bn").spaceBarName)
    }

    @Test
    fun `every phonetic Cyrillic pack has a keyboard twin of the same name`() {
        for (code in listOf("sr", "mk", "bg", "uk", "be", "kk", "ky", "tg", "mn")) {
            val keyboard = pack(code)
            val phonetic = pack("${code}_phonetic")
            assertEquals(keyboard.name, phonetic.name, code)
            assertEquals(InputMethod.PHONETIC, phonetic.input, code)
            assertEquals(InputMethod.DIRECT, keyboard.input, code)
        }
    }

    @Test
    fun `the pack index says how each pack is typed`() {
        val entry = { input: String -> """{"id":"x","name":"X","nativeName":"X","version":1,"url":"x-1.zip","size":1,"sha256":"${"0".repeat(64)}","licence":"Apache-2.0"$input}""" }
        val index = """{"schemaVersion":1,"packs":[${entry(",\"input\":\"phonetic\"")}, ${entry("").replace("\"x\"", "\"y\"")}]}"""
        val packs = PackIndexLoader.load(index, "https://example.org/index.json").packs
        assertTrue(packs.first { it.id == "x" }.isPhonetic)
        assertFalse(packs.first { it.id == "y" }.isPhonetic, "older indexes have no input: direct")
    }
}
