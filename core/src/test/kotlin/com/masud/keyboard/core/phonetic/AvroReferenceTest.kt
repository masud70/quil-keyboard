package com.masud.keyboard.core.phonetic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Phase 3 validation (NFR-61): the bundled Avro rules give the same output as the reference
 * Avro implementation for every case in its test suite (`src/test/resources/avro/`, MPL-1.1).
 */
class AvroReferenceTest {

    private val assetsDir = File(requireNotNull(System.getProperty("bundledAssetsDir")))
    private val converter = PhoneticConverter(PhoneticRulesLoader.load(File(assetsDir, "phonetic/avro.json").readText()))

    @Test
    fun `bundled Avro rules match the reference test suite`() {
        val text = requireNotNull(javaClass.getResource("/avro/reference.json")).readText()
        val cases = Json.parseToJsonElement(text).jsonObject.getValue("cases").jsonArray.map { pair ->
            pair.jsonArray.let { it[0].jsonPrimitive.content to it[1].jsonPrimitive.content }
        }
        assertTrue(cases.size >= 400, "reference suite looks truncated: ${cases.size} cases")
        val failures = cases.mapNotNull { (input, expected) ->
            val actual = converter.convert(input)
            if (actual == expected) null else "'$input': expected '$expected', got '$actual'"
        }
        if (failures.isNotEmpty()) fail("${failures.size} of ${cases.size} cases differ:\n" + failures.joinToString("\n"))
    }

    @Test
    fun `conjuncts use hasant and ZWNJ where Avro puts them`() {
        // FR-22: ক্ষ is ক + hasant + ষ; ",," gives a visible hasant followed by ZWNJ.
        assertEquals("ক্ষ", converter.convert("kkh"))
        assertEquals("্‌", converter.convert(",,"))
        assertEquals("ক্ত", converter.convert("kt"))
        assertEquals("বাংলা", converter.convert("bangla"))
    }

    @Test
    fun `digits and punctuation become Bangla (FR-24)`() {
        assertEquals("০১২৩৪৫৬৭৮৯", converter.convert("0123456789"))
        assertEquals("।", converter.convert("."))
        assertEquals("৳", converter.convert("$"))
        assertEquals("আমি ১০ টাকা দিলাম।", converter.convert("ami 10 Taka dilam."))
    }

    @Test
    fun `text that matches no pattern passes through`() {
        assertEquals("!@#", converter.convert("!@#"))
        assertEquals("", converter.convert(""))
    }
}
