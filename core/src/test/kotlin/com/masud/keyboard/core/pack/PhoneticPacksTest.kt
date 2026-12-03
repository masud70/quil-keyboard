package com.masud.keyboard.core.pack

import com.masud.keyboard.core.input.PhoneticComposer
import com.masud.keyboard.core.language.LanguagePackLoader
import com.masud.keyboard.core.phonetic.PhoneticConverter
import com.masud.keyboard.core.phonetic.PhoneticRulesLoader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** The phonetic schemes in the downloadable packs (docs/phonetic-schemes.md). */
class PhoneticPacksTest {
    private val sources = File(requireNotNull(System.getProperty("packSourcesDir")))
    private fun rules(pack: String, id: String) =
        PhoneticConverter(PhoneticRulesLoader.load(File(sources, "$pack/phonetic/$id.json").readText()))

    private fun check(converter: PhoneticConverter, cases: Map<String, String>) {
        val failures = cases.mapNotNull { (roman, expected) ->
            converter.convert(roman).takeIf { it != expected }?.let { "'$roman': expected '$expected', got '$it'" }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test
    fun `Hindi joins consonants typed together`() = check(
        rules("hi", "hi_phonetic"),
        mapOf(
            "namaste" to "नमस्ते", "kya" to "क्या", "hai" to "है", "aap" to "आप", "kaise" to "कैसे",
            "hindi" to "हिन्दी", "bhaarat" to "भारत", "dhanyavaad" to "धन्यवाद", "hua" to "हुआ",
            "accha" to "अच्छा", "kuchh" to "कुछ", "pyaar" to "प्यार", "duniya" to "दुनिया",
            "dharm" to "धर्म", "vidyaalay" to "विद्यालय", "jnaan" to "ज्ञान", "krriShN" to "कृष्ण",
            "tumhaara" to "तुम्हारा", "swaagat" to "स्वागत", "shree" to "श्री", "duHkh" to "दुःख",
            "maiM" to "मैं", "meM" to "में", "nahiiM" to "नहीं", "haaM" to "हाँ", "huuM" to "हूँ",
            "laRkii" to "लड़्की", "kShetr" to "क्षेत्र", "xetr" to "क्षेत्र", "kal" to "कल", "krripaa" to "कृपा",
            "kya." to "क्या।", "k,," to "क्‌", "aai" to "आई", "ham" to "हम",
        ),
    )

    @Test
    fun `Hindi open rules keep consonants apart except before y, r, v, w`() = check(
        rules("hi", "hi_phonetic_open"),
        mapOf(
            "sakta" to "सकता", "karna" to "करना", "laRkii" to "लड़की", "samajhna" to "समझना",
            "kya" to "क्या", "pyaar" to "प्यार", "kram" to "क्रम", "swaagat" to "स्वागत",
            "jnaan" to "ज्ञान", "accha" to "अच्छा",
        ),
    )

    @Test
    fun `the strip offers both Hindi readings`() {
        val composer = PhoneticComposer(rules("hi", "hi_phonetic"), listOf(rules("hi", "hi_phonetic_open")))
        "sakta".forEach { composer.type(it.toString()) }
        assertEquals(listOf("सक्ता", "सकता", "sakta"), composer.stripChoices())
        composer.clear()
        "namaste".forEach { composer.type(it.toString()) }
        assertEquals(listOf("नमस्ते", "नमसते", "namaste"), composer.stripChoices())
        composer.clear()
        "kya".forEach { composer.type(it.toString()) }
        assertEquals(listOf("क्या", "kya"), composer.stripChoices(), "same in both: offered once")
    }

    @Test
    fun `Marathi and Gujarati type like Hindi, with their own letters`() {
        check(
            rules("mr", "mr_phonetic"),
            mapOf(
                "namaskaar" to "नमस्कार", "mi" to "मी", "aahe" to "आहे", "maraaThii" to "मराठी",
                "paaNii" to "पाणी", "shaaLaa" to "शाळा", "zaalaa" to "झाला", "Ophis" to "ऑफिस",
                "kShetr" to "क्षेत्र", "meM" to "में",
            ),
        )
        check(rules("mr", "mr_phonetic_open"), mapOf("karto" to "करतो", "aamhaalaa" to "आमहाला"))
        check(
            rules("gu", "gu_phonetic"),
            mapOf(
                "kem chho" to "કેમ છો", "gujaraatii" to "ગુજરાતી", "namaste" to "નમસ્તે", "majaa" to "મજા",
                "shaaLaa" to "શાળા", "aabhaar" to "આભાર", "DokTar" to "ડોક્ટર", "DOkTar" to "ડૉક્ટર",
            ),
        )
        check(rules("gu", "gu_phonetic_open"), mapOf("karavuM" to "કરવું", "javuM" to "જવું", "sakto" to "સકતો"))
    }

    @Test
    fun `Punjabi joins only r and h, doubles with the addak, and nasalises with tippi or bindi`() = check(
        rules("pa", "pa_phonetic"),
        mapOf(
            "sri" to "ਸ੍ਰੀ", "akaal" to "ਅਕਾਲ", "panjaab" to "ਪੰਜਾਬ", "pakka" to "ਪੱਕਾ", "kamm" to "ਕੰਮ",
            "tusiiM" to "ਤੁਸੀਂ", "prem" to "ਪ੍ਰੇਮ", "gurmukhii" to "ਗੁਰਮੁਖੀ", "ajj" to "ਅੱਜ",
            "patthar" to "ਪੱਥਰ", "tumhaaraa" to "ਤੁਮ੍ਹਾਰਾ", "paRh" to "ਪੜ੍ਹ", "kaanD" to "ਕਾਂਡ",
            "pinD" to "ਪਿੰਡ", "sat" to "ਸਤ", "shabad" to "ਸ਼ਬਦ", "zindagii" to "ਜ਼ਿੰਦਗੀ", "haaM." to "ਹਾਂ।",
            "ambar" to "ਅੰਬਰ", "gall" to "ਗੱਲ",
        ),
    )

    @Test
    fun `Telugu and Kannada write a virama where no vowel follows`() {
        check(
            rules("te", "te_phonetic"),
            mapOf(
                "telugu" to "తెలుగు", "namaskaaram" to "నమస్కారం", "amma" to "అమ్మ", "manchi" to "మంచి",
                "andaru" to "అందరు", "neeru" to "నీరు", "elaa" to "ఎలా", "haidaraabaad" to "హైదరాబాద్",
                "bas" to "బస్", "vacchu" to "వచ్చు", "kannu" to "కన్ను", "pEru" to "పేరు", "kOTa" to "కోట",
                "krriShNa" to "కృష్ణ", "simham" to "సింహం", "anya" to "అన్య",
                "duHkham" to "దుఃఖం",
            ),
        )
        check(
            rules("kn", "kn_phonetic"),
            mapOf(
                "kannaDa" to "ಕನ್ನಡ", "bengaLuuru" to "ಬೆಂಗಳೂರು", "namaskaara" to "ನಮಸ್ಕಾರ", "hEge" to "ಹೇಗೆ",
                "chennaagide" to "ಚೆನ್ನಾಗಿದೆ", "bas" to "ಬಸ್", "ondu" to "ಒಂದು",
            ),
        )
    }

    @Test
    fun `Malayalam types as in Mozhi, with chillu letters`() = check(
        rules("ml", "ml_phonetic"),
        mapOf(
            "malayaaLam" to "മലയാളം", "ente" to "എന്റെ", "avan" to "അവൻ", "avaL" to "അവൾ",
            "nandi" to "നന്ദി", "thiruvananthapuram" to "തിരുവനന്തപുരം", "njaan" to "ഞാൻ",
            "ningaL" to "നിങ്ങൾ", "kuTTi" to "കുറ്റി", "pattu" to "പട്ടു", "paal" to "പാൽ", "kaaryam" to "കാര്യം",
            "karmam" to "കർമം", "mazha" to "മഴ", "pouran" to "പൗരൻ", "sambhavam" to "സംഭവം", "amma" to "അമ്മ",
        ),
    )

    @Test
    fun `Tamil has one letter for each sound family and joins as spoken`() = check(
        rules("ta", "ta_phonetic"),
        mapOf(
            "vaNakkam" to "வணக்கம்", "naan" to "நான்", "thamizh" to "தமிழ்", "nandri" to "நன்றி",
            "ammaa" to "அம்மா", "anbu" to "அன்பு", "thangam" to "தங்கம்", "thambi" to "தம்பி",
            "vanthu" to "வந்து", "pattu" to "பட்டு", "manjaL" to "மஞ்சள்", "neengaL" to "நீங்கள்",
            "enna" to "என்ன", "saappaadu" to "சாப்பாடு", "paththu" to "பத்து", "patthu" to "பத்து",
            "kutram" to "குற்றம்", "vaNdi" to "வண்டி", "eHku" to "எஃகு", "Odu" to "ஓடு",
        ),
    )

    @Test
    fun `Russian transliteration keeps capitals`() = check(
        rules("ru", "ru_translit"),
        mapOf(
            "Privet" to "Привет", "kak dela" to "как дела", "spasibo" to "спасибо", "chto" to "что",
            "khorosho" to "хорошо", "Shkola" to "Школа", "SHKOLA" to "ШКОЛА", "yabloko" to "яблоко",
            "Yolka" to "Ёлка", "moj" to "мой", "vy" to "вы", "zhizn" to "жизн", "sxema" to "схема",
            "shhuka" to "щука", "Moskva" to "Москва", "cvet" to "цвет",
        ),
    )

    @Test
    fun `Russian capitalises sentences and Hindi does not`() {
        val ru = LanguagePackLoader.load(File(sources, "ru/languages/ru.json").readText(), "ru")
        val hi = LanguagePackLoader.load(File(sources, "hi/languages/hi.json").readText(), "hi")
        assertTrue(ru.capitalizes)
        assertTrue(!hi.capitalizes)
        assertEquals(listOf("hi_phonetic_open"), hi.alternativeRules)
    }
}
