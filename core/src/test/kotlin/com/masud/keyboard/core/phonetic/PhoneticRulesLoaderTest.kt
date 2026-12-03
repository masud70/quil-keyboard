package com.masud.keyboard.core.phonetic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PhoneticRulesLoaderTest {

    private fun file(patterns: String) = """
        {"schemaVersion":1,"id":"t","name":"T","licence":"MPL-2.0","source":"test",
         "vowels":"aeiou","consonants":"bcdfghjklmnpqrstvwxyz","caseSensitive":"",
         "patterns":[$patterns]}
    """.trimIndent()

    @Test
    fun `a small rule file loads and converts`() {
        val rules = PhoneticRulesLoader.load(file("""{"find":"kh","replace":"খ"},{"find":"k","replace":"ক"}"""))
        assertEquals("খক", PhoneticConverter(rules).convert("khk"))
    }

    @Test
    fun `conditional rules look at the text around the pattern`() {
        // "a" at the start of a word is অ-kar free আ; after a consonant it is the vowel sign া.
        val rules = PhoneticRulesLoader.load(
            file(
                """
                {"find":"a","replace":"া","rules":[{"matches":[{"type":"prefix","scope":"!consonant"}],"replace":"আ"}]},
                {"find":"m","replace":"ম"}
                """,
            ),
        )
        assertEquals("আম", PhoneticConverter(rules).convert("am"))
        assertEquals("মা", PhoneticConverter(rules).convert("ma"))
    }

    @Test
    fun `unknown properties and scopes are rejected`() {
        assertFailsWith<PhoneticRulesException> { PhoneticRulesLoader.load(file("""{"find":"k","replace":"ক","colour":"red"}""")) }
        val e = assertFailsWith<PhoneticRulesException> {
            PhoneticRulesLoader.load(file("""{"find":"k","replace":"ক","rules":[{"matches":[{"type":"prefix","scope":"vowl"}],"replace":"x"}]}"""))
        }
        assertTrue("vowl" in e.message!!)
    }

    @Test
    fun `a pattern hidden by an earlier shorter one is reported`() {
        val e = assertFailsWith<PhoneticRulesException> {
            PhoneticRulesLoader.load(file("""{"find":"k","replace":"ক"},{"find":"kh","replace":"খ"}"""))
        }
        assertTrue("hidden" in e.message!!)
    }
}
