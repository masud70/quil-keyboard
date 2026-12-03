"""Generates the phonetic packs for Indian languages in packs/<id>/ (see docs/phonetic-schemes.md).

Run from the repo root: python3 tools/phonetic/indic.py

Most Indian scripts share one Unicode layout: each letter sits at the same offset in its block
(क U+0915, ক U+0995, క U+0C15 ...). Tables are written once in Devanagari and moved to each
script by that offset; letters a script has on its own are written in that script. Every letter
produced is checked against the Unicode database, so a letter a script lacks fails here.

Three families of rules:
  north   Hindi, Marathi, Gujarati. Two readings, as for Hindi: consonants typed together join
          (namaste -> नमस्ते), and the strip also offers them apart (sakta -> सकता).
  punjabi Gurmukhi hardly joins letters, so consonants stay apart; doubled letters take the
          addak (pakka -> ਪੱਕਾ) and n before a consonant becomes tippi or bindi (panjaab -> ਪੰਜਾਬ).
  south   Telugu, Kannada, Malayalam, Tamil. Words are written as spoken, so a consonant not
          followed by a vowel takes a virama, including at the end of a word (bas -> బస్).
"""
import json
import os
import re
import unicodedata

DEVANAGARI_VIRAMA = "्"
ZWNJ = "‌"

# Languages whose rules turn `.` into the danda (।); their full-stop key shows it.
DANDA = {"hi", "pa", "ne", "or", "sa"}

SCRIPTS = {
    "hi": 0, "mr": 0, "ne": 0, "kok": 0, "sa": 0, "pa": 0x100, "gu": 0x180, "or": 0x200,
    "ta": 0x280, "te": 0x300, "kn": 0x380, "ml": 0x400,
}
SCRIPT_NAMES = {
    0: "DEVANAGARI", 0x100: "GURMUKHI", 0x180: "GUJARATI", 0x200: "ORIYA", 0x280: "TAMIL",
    0x300: "TELUGU", 0x380: "KANNADA", 0x400: "MALAYALAM",
}


def in_script(text, lang):
    """Moves Devanagari letters to [lang]'s script. The danda (। ॥) is shared, so it stays."""
    offset = SCRIPTS[lang]
    out = "".join(
        chr(ord(c) + offset) if 0x0900 <= ord(c) <= 0x097F and c not in "।॥" else c
        for c in text
    )
    # Letters with a nukta are kept decomposed (ਸ + ਼), the form NFC gives and keyboards type.
    out = unicodedata.normalize("NFC", out)
    for c in out:
        name = unicodedata.name(c, None)
        if name is None:
            raise ValueError(f"{lang}: {text!r} gives U+{ord(c):04X}, which is not a letter")
        if 0x0900 <= ord(c) <= 0x0D7F and c not in "।॥" and not name.startswith(SCRIPT_NAMES[offset]):
            raise ValueError(f"{lang}: {text!r} gives {name}, outside the script")
    return out


def m(type_, scope, value=None):
    d = {"type": type_, "scope": scope}
    if value is not None:
        d["value"] = value
    return d


def rule(matches, replace):
    return {"matches": matches, "replace": replace}


# "M" (anusvara) and "H" (visarga) are capital letters, which conditions count as consonants.
AFTER_CONSONANT = [m("prefix", "consonant"), m("prefix", "!exact", "M"), m("prefix", "!exact", "H")]
BEFORE_CONSONANT = [m("suffix", "consonant"), m("suffix", "!exact", "M"), m("suffix", "!exact", "H")]
WORD_START = m("prefix", "punctuation")
NOT_WORD_START = m("prefix", "!punctuation")
WORD_END = m("suffix", "punctuation")


def before_none_of(letters):
    return [m("suffix", "!exact", c) for c in letters]


# ---------------------------------------------------------------------------------------------
# Tables, in Devanagari unless the script has a letter of its own.

HINDI_CONSONANTS = {
    "kh": "ख", "k": "क", "K": "ख़", "gh": "घ", "g": "ग", "G": "ग़",
    "chh": "छ", "cch": "च्छ", "ch": "च", "c": "च", "jh": "झ", "jn": "ज्ञ", "j": "ज", "z": "ज़",
    "Th": "ठ", "T": "ट", "Dh": "ढ", "D": "ड", "N": "ण", "Rh": "ढ़", "R": "ड़",
    "th": "थ", "t": "त", "dh": "ध", "d": "द", "n": "न",
    "ph": "फ", "p": "प", "f": "फ़", "bh": "भ", "b": "ब", "m": "म",
    "y": "य", "r": "र", "l": "ल", "v": "व", "w": "व",
    "ksh": "क्ष", "x": "क्ष", "sh": "श", "Sh": "ष", "S": "ष", "s": "स", "h": "ह", "q": "क़",
}

# Marathi and Gujarati write loanwords without the nukta, have ळ, and type z for झ (zaalaa झाला).
WESTERN_CONSONANTS = {
    **{k: v for k, v in HINDI_CONSONANTS.items() if k not in ("K", "G", "Rh", "R")},
    "z": "झ", "f": "फ", "q": "क", "L": "ळ",
}

# Odia has no nukta loan letters; its y is ୟ, and w and v are ୱ.
ODIA_CONSONANTS = {
    **{k: v for k, v in HINDI_CONSONANTS.items() if k not in ("K", "G", "z", "f", "q", "y", "v", "w")},
    "z": "ज", "f": "फ", "q": "क", "L": "ळ", "y": "ୟ", "v": "ୱ", "w": "ୱ",
}

# (Roman, independent vowel, vowel sign after a consonant)
NORTH_VOWELS = [
    ("aa", "आ", "ा"), ("A", "आ", "ा"), ("ai", "ऐ", "ै"), ("au", "औ", "ौ"), ("ou", "औ", "ौ"),
    ("a", "अ", ""),
    ("ee", "ई", "ी"), ("ii", "ई", "ी"), ("I", "ई", "ी"), ("i", "इ", "ि"),
    ("oo", "ऊ", "ू"), ("uu", "ऊ", "ू"), ("U", "ऊ", "ू"), ("u", "उ", "ु"),
    ("e", "ए", "े"), ("o", "ओ", "ो"),
    ("rri", "ऋ", "ृ"),
]
# The English o of "doctor": ऑ / ॉ (डॉक्टर).
WESTERN_VOWELS = NORTH_VOWELS + [("O", "ऑ", "ॉ")]

# South Indian scripts have a short e and o as well as long ones.
SOUTH_VOWELS = [
    ("aa", "आ", "ा"), ("A", "आ", "ा"), ("ai", "ऐ", "ै"), ("au", "औ", "ौ"), ("ou", "औ", "ौ"),
    ("a", "अ", ""),
    ("ee", "ई", "ी"), ("ii", "ई", "ी"), ("I", "ई", "ी"), ("i", "इ", "ि"),
    ("oo", "ऊ", "ू"), ("uu", "ऊ", "ू"), ("U", "ऊ", "ू"), ("u", "उ", "ु"),
    ("e", "ऎ", "ॆ"), ("E", "ए", "े"), ("o", "ऒ", "ॊ"), ("O", "ओ", "ो"),
    ("rri", "ऋ", "ृ"),
]

SOUTH_CONSONANTS = {
    "kh": "ख", "k": "क", "gh": "घ", "g": "ग",
    "chh": "छ", "ch": "च", "c": "च", "jh": "झ", "jn": "ज्ञ", "j": "ज", "z": "ज",
    "Th": "ठ", "T": "ट", "Dh": "ढ", "D": "ड", "N": "ण",
    "th": "थ", "t": "त", "dh": "ध", "d": "द", "n": "न",
    "ph": "फ", "p": "प", "f": "फ", "bh": "भ", "b": "ब", "m": "म",
    "y": "य", "r": "र", "l": "ल", "L": "ळ", "v": "व", "w": "व",
    "ksh": "क्ष", "x": "क्ष", "sh": "श", "Sh": "ष", "S": "ष", "s": "स", "h": "ह", "q": "क",
}

# Malayalam as Mozhi types it: t is ട and th is ത, nt is ന്റ, and so on.
MALAYALAM_CONSONANTS = {
    **{k: v for k, v in SOUTH_CONSONANTS.items() if k not in ("t", "th", "z")},
    "t": "ട", "thh": "ഥ", "th": "ത", "R": "റ", "zh": "ഴ", "z": "ഴ",
    "nthh": "ന്ഥ", "nth": "ന്ത", "nt": "ന്റ", "TT": "റ്റ",
    "ng": "ങ്ങ", "nk": "ങ്ക", "nch": "ഞ്ച", "nj": "ഞ",
}
MALAYALAM_CHILLU = {"n": "ൻ", "N": "ൺ", "r": "ർ", "l": "ൽ", "L": "ൾ"}

# Tamil has one letter for k, kh, g and gh, and so on. n is ந at the start of a word and ன
# elsewhere (naan -> நான்).
TAMIL_CONSONANTS = {
    "kh": "க", "k": "க", "gh": "க", "g": "க", "q": "க",
    "chh": "ச", "ch": "ச", "c": "ச", "s": "ச", "jh": "ஜ", "j": "ஜ",
    "Th": "ட", "T": "ட", "Dh": "ட", "D": "ட", "t": "ட", "d": "ட", "N": "ண",
    "th": "த", "dh": "த", "n": ("ந", "ன"),
    "ph": "ப", "p": "ப", "f": "ப", "bh": "ப", "b": "ப", "m": "ம",
    "y": "ய", "r": "ர", "R": "ற", "l": "ல", "L": "ள", "zh": "ழ", "z": "ழ", "v": "வ", "w": "வ",
    "sh": "ஷ", "Sh": "ஷ", "S": "ஸ", "h": "ஹ", "ksh": "க்ஷ", "x": "க்ஷ",
    # Letters that go together as spoken: thangam தங்கம், nandri நன்றி, pattu பட்டு.
    "ng": "ங்க", "nj": "ஞ்ச", "nch": "ஞ்ச", "ny": "ஞ", "mb": "ம்ப",
    "nth": "ந்த", "ndh": "ந்த", "nd": "ந்த", "ndr": "ன்ற", "nr": "ன்ற", "tr": "ற்ற", "tth": "த்த",
    "Nd": "ண்ட", "ND": "ண்ட", "NT": "ண்ட", "nT": "ண்ட",
}
TAMIL_VOWELS = [
    ("aa", "ஆ", "ா"), ("A", "ஆ", "ா"), ("ai", "ஐ", "ை"), ("au", "ஔ", "ௌ"), ("ou", "ஔ", "ௌ"),
    ("a", "அ", ""),
    ("ee", "ஈ", "ீ"), ("ii", "ஈ", "ீ"), ("I", "ஈ", "ீ"), ("i", "இ", "ி"),
    ("oo", "ஊ", "ூ"), ("uu", "ஊ", "ூ"), ("U", "ஊ", "ூ"), ("u", "உ", "ு"),
    ("e", "எ", "ெ"), ("E", "ஏ", "ே"), ("o", "ஒ", "ொ"), ("O", "ஓ", "ோ"),
]

PUNJABI_CONSONANTS = {
    "kh": "ख", "k": "क", "K": "ख़", "gh": "घ", "g": "ग", "G": "ग़",
    "chh": "छ", "ch": "च", "c": "च", "jh": "झ", "j": "ज", "z": "ज़",
    "Th": "ठ", "T": "ट", "Dh": "ढ", "D": "ड", "N": "ण", "R": "ੜ",
    "th": "थ", "t": "त", "dh": "ध", "d": "द", "n": "न",
    "ph": "फ", "p": "प", "f": "फ़", "bh": "भ", "b": "ब", "m": "म",
    "y": "य", "r": "र", "l": "ल", "L": "ळ", "v": "व", "w": "व",
    "sh": "श", "Sh": "श", "S": "श", "s": "स", "h": "ह", "q": "क",
}
TIPPI, BINDI, ADDAK = "ੰ", "ਂ", "ੱ"


# ---------------------------------------------------------------------------------------------
# Rules


def long_final_vowels(roman, independent, sign, s, long_finals=("a", "i")):
    """A typed final a or i is long: kya -> क्या, hindi -> हिन्दी, hua -> हुआ.

    Only for the vowels in [long_finals]: Nepali ends many words on the inherent a (chha -> छ),
    and Odia on both a short a and i (paaNi -> ପାଣି)."""
    rules = []
    if roman in long_finals:
        long_sign, long_vowel = ("ा", "आ") if roman == "a" else ("ी", "ई")
        rules.append(rule(AFTER_CONSONANT + [WORD_END], s(long_sign)))
        rules.append(rule(AFTER_CONSONANT, s(sign)))
        rules.append(rule([m("prefix", "vowel"), WORD_END], s(long_vowel)))
    else:
        rules.append(rule(AFTER_CONSONANT, s(sign)))
    return rules


def north(lang, consonants, vowels, join_all, chandrabindu, danda, long_finals=("a", "i")):
    s = lambda t: in_script(t, lang)
    out = []
    for roman, letter in consonants.items():
        if join_all:
            rules = [rule(BEFORE_CONSONANT, s(letter + DEVANAGARI_VIRAMA))]
        else:
            rules = [rule([m("suffix", "exact", c)], s(letter + DEVANAGARI_VIRAMA)) for c in "yrvw"]
        out.append({"find": roman, "replace": s(letter), "rules": rules})
        # The vowel sign ृ is typed "rri", which starts like a consonant, so each consonant
        # gets its own pattern for it (krri -> कृ, not क्ृ).
        out.append({"find": roman + "rri", "replace": s(letter + "ृ")})
    for roman, independent, sign in vowels:
        out.append({"find": roman, "replace": s(independent), "rules": long_final_vowels(roman, independent, sign, s, long_finals)})
    if chandrabindu:
        # Chandrabindu after aa and u sounds (हाँ, हूँ), anusvara elsewhere (में, मैं).
        out.append({"find": "M", "replace": s("ं"), "rules": (
            [rule([m("prefix", "exact", v)], s("ं")) for v in ("au", "ou")] +
            [rule([m("prefix", "exact", v)], s("ँ")) for v in ("aa", "A", "u", "U", "oo")]
        )})
    else:
        out.append({"find": "M", "replace": s("ं")})
    out.append({"find": "H", "replace": s("ः")})
    out.append({"find": ",,", "replace": s(DEVANAGARI_VIRAMA) + ZWNJ})
    if danda:
        out.append({"find": ".", "replace": "।"})
    return out


def nasal(base, letter=""):
    """Tippi after short vowels, bindi after long ones (ਕੰਮ, ਤੁਸੀਂ), then [letter]. Without [base]
    conditions, the pattern's own replacement (tippi) is the last resort."""
    rules = [rule(base + [m("prefix", "exact", "oo")], TIPPI + letter)]
    rules += [rule(base + [m("prefix", "exact", v)], BINDI + letter) for v in ("aa", "A", "ee", "ii", "I", "e", "ai", "au", "ou", "o")]
    if base:
        rules.append(rule(base, TIPPI + letter))
    return rules


def punjabi():
    s = lambda t: in_script(t, "pa")
    virama = s(DEVANAGARI_VIRAMA)
    out = []
    for roman, letter in PUNJABI_CONSONANTS.items():
        rules = []
        if roman == "n":
            # n before a consonant is nasal: panjaab -> ਪੰਜਾਬ, but kanvaar -> ਕਨਵਾਰ.
            rules += nasal(BEFORE_CONSONANT + before_none_of("hyrvwn"))
        elif roman == "m":
            rules += nasal([m("suffix", "exact", "b")]) + nasal([m("suffix", "exact", "p")])
        if roman != "r":
            # r joins below the letter before it: prem -> ਪ੍ਰੇਮ, sri -> ਸ੍ਰੀ.
            rules.append(rule([m("suffix", "exact", "r")], s(letter) + virama))
        out.append({"find": roman, "replace": s(letter), "rules": rules})
        # Doubled letters take the addak: pakka -> ਪੱਕਾ, patthar -> ਪੱਥਰ.
        first = roman[0]
        if first not in "nmNrhvwyRLMS" and roman not in ("sh", "Sh"):
            out.append({"find": first + roman, "replace": ADDAK + s(letter)})
    out.append({"find": "nn", "replace": TIPPI + s("न"), "rules": nasal([], s("न"))})
    out.append({"find": "mm", "replace": TIPPI + s("म"), "rules": nasal([], s("म"))})
    # ਹ joins below n, m, l, r and ੜ: tumhaara -> ਤੁਮ੍ਹਾਰਾ, paRh -> ਪੜ੍ਹ.
    for roman, letter in (("nh", "न"), ("mh", "म"), ("lh", "ल"), ("rh", "र"), ("Rh", "ੜ")):
        out.append({"find": roman, "replace": s(letter) + virama + s("ह")})
    for roman, independent, sign in NORTH_VOWELS:
        if roman == "rri":
            continue
        out.append({"find": roman, "replace": s(independent), "rules": long_final_vowels(roman, independent, sign, s)})
    out.append({"find": "M", "replace": TIPPI, "rules": nasal([])})
    out.append({"find": ".", "replace": "।"})
    return out


def south(lang, consonants, vowels, virama, anusvara, special=None, rri=True):
    """[special] gives extra rules for some consonants, tried before the virama rules."""
    special = special or {}
    out = []
    for roman, letter in consonants.items():
        rules = list(special.get(roman, []))
        if isinstance(letter, tuple):
            start, letter = letter
            rules += [
                rule([WORD_START] + BEFORE_CONSONANT, start + virama),
                rule([WORD_START, WORD_END], start + virama),
                rule([WORD_START], start),
            ]
        # Not followed by a vowel: virama, also at the end of a word (bas -> బస్).
        rules += [rule(BEFORE_CONSONANT, letter + virama), rule([WORD_END], letter + virama)]
        out.append({"find": roman, "replace": letter, "rules": rules})
        if rri:
            out.append({"find": roman + "rri", "replace": letter + in_script("ृ", lang)})
    for roman, independent, sign in vowels:
        if roman == "rri" and not rri:
            continue
        out.append({"find": roman, "replace": independent, "rules": [rule(AFTER_CONSONANT, sign)]})
    if anusvara:
        out.append({"find": "M", "replace": anusvara})
    return out


def south_tables(lang, consonants=SOUTH_CONSONANTS, vowels=SOUTH_VOWELS):
    s = lambda t: in_script(t, lang)
    return {k: s(v) for k, v in consonants.items()}, [(r, s(i), s(g)) for r, i, g in vowels]


def anusvara_before_consonant(anusvara):
    """n or m before most consonants: manchi -> మంచి, bengaLuuru -> ಬೆಂಗಳೂರು; but amma, kanna."""
    return rule(BEFORE_CONSONANT + before_none_of("yrvwnmlL"), anusvara)


def telugu_kannada(lang):
    consonants, vowels = south_tables(lang)
    anusvara = in_script("ं", lang)
    special = {"n": [anusvara_before_consonant(anusvara)], "m": [anusvara_before_consonant(anusvara)]}
    if lang == "te":
        # Telugu words end in ం, not మ్: namaskaaram -> నమస్కారం.
        special["m"].insert(0, rule([NOT_WORD_START, WORD_END], anusvara))
    out = south(lang, consonants, vowels, in_script(DEVANAGARI_VIRAMA, lang), anusvara, special)
    out.append({"find": "H", "replace": in_script("ः", lang)})
    return out


def malayalam():
    consonants, vowels = south_tables("ml", MALAYALAM_CONSONANTS)
    # ൗ is the modern sign for au; ൌ is the older form.
    vowels = [(r, i, "ൗ" if g == "ൌ" else g) for r, i, g in vowels]
    anusvara = in_script("ं", "ml")
    # Chillu letters at the end of a word: avan -> അവൻ, avaL -> അവൾ; r before a consonant too.
    special = {roman: [rule([NOT_WORD_START, WORD_END], chillu)] for roman, chillu in MALAYALAM_CHILLU.items()}
    special["r"].append(rule(BEFORE_CONSONANT + before_none_of("yr"), "ർ"))
    special["m"] = [rule([NOT_WORD_START, WORD_END], anusvara), anusvara_before_consonant(anusvara)]
    out = south("ml", consonants, vowels, in_script(DEVANAGARI_VIRAMA, "ml"), anusvara, special)
    out.append({"find": "H", "replace": in_script("ः", "ml")})
    return out


def tamil():
    out = south("ta", TAMIL_CONSONANTS, TAMIL_VOWELS, "்", anusvara=None, rri=False)
    out.append({"find": "H", "replace": "ஃ"})
    return out


# ---------------------------------------------------------------------------------------------
# Packs

def odia(join_all):
    """Hindi's rules in Odia, with a short final a and i. The ya-phala is the virama and ୟ,
    as Unicode encodes it (dhanya -> ଧନ୍ୟ)."""
    return north("or", ODIA_CONSONANTS, NORTH_VOWELS, join_all, True, True, long_finals=())


def sanskrit():
    """Devanagari with the virama a consonant needs when no vowel follows it, as in the south
    Indian rules (jagat -> जगत्), Hindi's vowels, the visarga, ॐ, and the danda and double danda."""
    consonants = {k: v for k, v in SOUTH_CONSONANTS.items() if k not in ("z", "q", "f")}
    out = south("sa", consonants, NORTH_VOWELS, DEVANAGARI_VIRAMA, "ं")
    out += [
        {"find": "H", "replace": "ः"},
        {"find": "OM", "replace": "ॐ"},
        {"find": "..", "replace": "॥"},
        {"find": ".", "replace": "।"},
    ]
    return out


LANGUAGES = [
    # id, English name, native name
    ("hi", "Hindi", "हिन्दी"),
    ("mr", "Marathi", "मराठी"),
    ("ne", "Nepali", "नेपाली"),
    ("kok", "Konkani", "कोंकणी"),
    ("sa", "Sanskrit", "संस्कृतम्"),
    ("or", "Odia", "ଓଡ଼ିଆ"),
    ("gu", "Gujarati", "ગુજરાતી"),
    ("pa", "Punjabi", "ਪੰਜਾਬੀ"),
    ("te", "Telugu", "తెలుగు"),
    ("kn", "Kannada", "ಕನ್ನಡ"),
    ("ml", "Malayalam", "മലയാളം"),
    ("ta", "Tamil", "தமிழ்"),
]


def rule_sets(lang):
    """[(rules id, description, patterns)]; the first converts, the rest are alternative readings."""
    if lang == "hi":
        return [
            ("hi_phonetic", "Hindi phonetic", north("hi", HINDI_CONSONANTS, NORTH_VOWELS, True, True, True)),
            ("hi_phonetic_open", "Hindi phonetic, consonants apart", north("hi", HINDI_CONSONANTS, NORTH_VOWELS, False, True, True)),
        ]
    if lang == "ne":
        return [
            ("ne_phonetic", "Nepali phonetic", north("ne", HINDI_CONSONANTS, NORTH_VOWELS, True, True, True, long_finals=("i",))),
            ("ne_phonetic_open", "Nepali phonetic, consonants apart", north("ne", HINDI_CONSONANTS, NORTH_VOWELS, False, True, True, long_finals=("i",))),
        ]
    if lang == "sa":
        return [("sa_phonetic", "Sanskrit phonetic", sanskrit())]
    if lang == "or":
        return [
            ("or_phonetic", "Odia phonetic", odia(True)),
            ("or_phonetic_open", "Odia phonetic, consonants apart", odia(False)),
        ]
    if lang in ("mr", "gu", "kok"):
        name = dict((i, n) for i, n, _ in LANGUAGES)[lang]
        return [
            (f"{lang}_phonetic", f"{name} phonetic", north(lang, WESTERN_CONSONANTS, WESTERN_VOWELS, True, False, False)),
            (f"{lang}_phonetic_open", f"{name} phonetic, consonants apart", north(lang, WESTERN_CONSONANTS, WESTERN_VOWELS, False, False, False)),
        ]
    patterns = {"pa": punjabi, "ml": malayalam, "ta": tamil}.get(lang, lambda: telugu_kannada(lang))()
    name = dict((i, n) for i, n, _ in LANGUAGES)[lang]
    return [(f"{lang}_phonetic", f"{name} phonetic", patterns)]


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
        f.write("\n")


def write_rules(lang, rule_id, name, patterns):
    finds = [p["find"] for p in patterns]
    assert len(finds) == len(set(finds)), f"{rule_id}: a pattern is listed twice"
    write_json(f"packs/{lang}/phonetic/{rule_id}.json", {
        "schemaVersion": 1,
        "id": rule_id,
        "name": name,
        "licence": "Apache-2.0",
        "source": "Written for this project; generated by tools/phonetic/indic.py",
        "vowels": "aeiou",
        "consonants": "bcdfghjklmnpqrstvwxyz",
        # A letter keeps its case only where a capital means something (t त, T ट).
        "caseSensitive": "".join(sorted({c.lower() for f in finds for c in f if c.isupper()})),
        # Longest first, so "chh" is tried before "ch" and "c".
        "patterns": sorted(patterns, key=lambda p: -len(p["find"])),
    })


def write_language(lang, name, native, sets):
    fields = {
        "schemaVersion": 1, "id": lang, "name": name, "nativeName": native, "locale": lang,
        "layout": f"{lang}_phonetic", "input": "phonetic", "phoneticRules": sets[0][0],
    }
    if len(sets) > 1:
        fields["alternativeRules"] = [s[0] for s in sets[1:]]
    lines = [f'  "{k}": {json.dumps(v, ensure_ascii=False)}' for k, v in fields.items()]
    path = f"packs/{lang}/languages/{lang}.json"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write("{\n" + ",\n".join(lines) + "\n}\n")


def write_layout(lang, native):
    """The Hindi layout (QWERTY with ₹), renamed. Hindi's own layout is the template."""
    if lang == "hi":
        return
    text = open("packs/hi/layouts/hi_phonetic.json", encoding="utf-8").read()
    for old, new in (('"id": "hi_phonetic"', f'"id": "{lang}_phonetic"'), ('"name": "हिन्दी"', f'"name": "{native}"'), ('"locale": "hi"', f'"locale": "{lang}"')):
        assert text.count(old) == 1, old
        text = text.replace(old, new)
    if lang not in DANDA:
        # The full stop shows । only where the rules type the danda.
        old = '"label": "।",\n'
        assert text.count(old) == 1
        text = re.sub(r"\n[ \t]*" + re.escape(old), "\n", text)
    path = f"packs/{lang}/layouts/{lang}_phonetic.json"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


def write_release(lang):
    """Only for a new pack: after that, raise the version by hand when the pack changes."""
    path = f"packs/{lang}/release.json"
    if not os.path.exists(path):
        with open(path, "w", encoding="utf-8") as f:
            f.write('{\n  "version": 1,\n  "licence": "Apache-2.0"\n}\n')


for lang, name, native in LANGUAGES:
    sets = rule_sets(lang)
    for rule_id, description, patterns in sets:
        write_rules(lang, rule_id, description, patterns)
    write_language(lang, name, native, sets)
    write_layout(lang, native)
    write_release(lang)
