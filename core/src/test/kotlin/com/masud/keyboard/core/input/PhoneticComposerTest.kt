package com.masud.keyboard.core.input

import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhoneticComposerTest {
    private val rules = PhoneticRulesLoader.load(
        File(System.getProperty("banglaPackDir"), "phonetic/avro.json").readText(),
    )
    private val composer = PhoneticComposer(PhoneticConverter(rules))

    @Test
    fun `the whole word is converted again on every letter`() {
        composer.type("k")
        assertEquals("ক", composer.converted)
        composer.type("h")
        assertEquals("খ", composer.converted) // not ক + হ
        composer.type("a")
        assertEquals("খা", composer.converted)
        assertEquals("kha", composer.romanText)
    }

    @Test
    fun `backspace removes one Roman letter`() {
        "ami".forEach { composer.type(it.toString()) }
        assertEquals("আমি", composer.converted)
        assertTrue(composer.backspace())
        assertEquals("আম", composer.converted)
        composer.backspace(); composer.backspace()
        assertFalse(composer.isComposing)
        assertFalse(composer.backspace())
        assertEquals("", composer.converted)
    }

    @Test
    fun `candidates replace the classic conversion only while the word is unchanged`() {
        "bhalo".forEach { composer.type(it.toString()) }
        assertEquals(listOf("ভাল", "bhalo"), composer.stripChoices())
        assertFalse(composer.offerCandidates("bhal", listOf("ভাল")), "stale result")
        assertTrue(composer.offerCandidates("bhalo", listOf("ভাল", "ভালো", "ভালে")))
        assertEquals("ভাল", composer.text)
        assertEquals(listOf("ভাল", "ভালো", "bhalo"), composer.stripChoices())
        composer.type("r")
        assertEquals(emptyList(), composer.candidates, "typing clears old candidates")
        assertEquals(composer.converted, composer.text)
    }

    @Test
    fun `the classic conversion stays in the strip when the dictionary prefers other words`() {
        "account".forEach { composer.type(it.toString()) }
        composer.offerCandidates("account", listOf("অ্যাকাউন্ট", "অ্যাকাউন্টস", composer.converted))
        assertEquals(listOf("অ্যাকাউন্ট", composer.converted, "account"), composer.stripChoices())
    }

    @Test
    fun `without replacing, the word stays as converted and the best candidate is offered first`() {
        val keeping = PhoneticComposer(PhoneticConverter(rules), replacesWithBest = false)
        "account".forEach { keeping.type(it.toString()) }
        val exact = keeping.converted
        keeping.offerCandidates("account", listOf("অ্যাকাউন্ট", "অ্যাকাউন্টস", exact))
        assertEquals(exact, keeping.text, "the field keeps the conversion")
        assertEquals(listOf("অ্যাকাউন্ট", exact, "account"), keeping.stripChoices())
    }
}
