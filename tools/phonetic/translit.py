"""Generates phonetic (Latin-letter) packs for Cyrillic languages and Georgian, and their guides.

Run from the repo root: python3 tools/phonetic/translit.py

Each language is a separate pack, `<code>_phonetic` ("Abc → Serbian" in the app), next to its keyboard pack (`<code>`), so
both can be installed: one types with the Cyrillic layout, this one with English letters that
turn into Cyrillic as you type, like the Russian pack (russian.py).

Every Latin spelling stands for one Cyrillic letter, following the language's usual
romanisation (sh -> ш, lj -> љ, q -> қ). Capitals follow the first letter typed (Sh, SH -> Ш).
A few letters depend on the one before: after a vowel, i and y are й in Mongolian, Kazakh and
Kyrgyz (sain -> сайн). Letters with no easy spelling are on a long press, as Cyrillic letters.

Writes packs/<id>/ (language, layout, rules; release.json for a new pack only: raise the
version by hand when a pack changes) and website/languages/<id>.md.
"""
import json
import os

ENGLISH = json.load(open("app/src/main/assets/layouts/en_qwerty.json", encoding="utf-8"))
DIGITS = "1234567890"

# Spellings shared by most of the languages; each language takes what it uses.
SH = {"sh": "ш", "ch": "ч", "zh": "ж", "kh": "х", "ts": "ц", "yu": "ю", "ya": "я", "yo": "ё"}
ABC = {
    "a": "а", "b": "б", "v": "в", "w": "в", "g": "г", "d": "д", "e": "е", "z": "з", "i": "и",
    "k": "к", "l": "л", "m": "м", "n": "н", "o": "о", "p": "п", "r": "р", "s": "с", "t": "т",
    "u": "у", "f": "ф", "h": "х", "x": "х", "c": "ц",
}


def lang(id, name, native, letters, after_vowel=None, popups="", examples=(), notes=(), strict=None,
         region="Europe", script="Cyrillic", cased=True):
    """[letters]: Latin spelling -> Cyrillic. [after_vowel]: spelling -> Cyrillic used after a
    vowel instead. [popups]: "key:letters" groups for the long press. [strict]: spellings
    left out of a second reading the strip also offers."""
    groups = {}
    for group in popups.split():
        key, letters_ = group.split(":", 1)
        groups[key] = list(letters_)
    # [cased]: capitals type capital letters (Sh, SH -> Ш). Without (Georgian), every spelling is
    # exact: a capital is a letter of its own (T -> ტ), and sentences don't start with a capital.
    return dict(id=id, name=name, native=native, letters=letters, after_vowel=after_vowel or {},
                popups=groups, examples=list(examples), notes=list(notes), strict=strict, region=region,
                script=script, cased=cased)


LANGUAGES = [
    lang("sr", "Serbian", "Српски", {
        **{k: v for k, v in ABC.items() if k not in ("x",)},
        "j": "ј", "lj": "љ", "nj": "њ", "dj": "ђ", "dzh": "џ", "ch": "ч", "cj": "ћ", "sh": "ш", "zh": "ж",
    }, popups="c:чћ s:ш z:ж d:ђџ l:љ n:њ", strict=("dj", "ch", "sh", "zh", "dzh", "cj"), examples=[
        ("zdravo", "здраво"), ("hvala", "хвала"), ("dobar dan", "добар дан"), ("ljubav", "љубав"),
        ("njegov", "његов"), ("chasha", "чаша"), ("shuma", "шума"), ("zhena", "жена"), ("djak", "ђак"),
        ("dzhep", "џеп"), ("kucja", "кућа"), ("Beograd", "Београд"), ("Srbija", "Србија"),
    ], notes=[
        "Serbian Latin's own digraphs work: `lj` is љ and `nj` is њ, and `j` is ј.",
        "For the letters with marks, type `ch` for ч, `cj` for ћ, `sh` for ш, `zh` for ж, `dj` for ђ and `dzh` for џ, or hold c, s, z, d, l or n for the Cyrillic letter.",
        "Where two letters only look like one of these (`odjednom` is одједном), the suggestion bar also offers the word with the letters apart. Tap it, or type the word with the long press.",
    ]),
    lang("mk", "Macedonian", "Македонски", {
        **{k: v for k, v in ABC.items() if k not in ("x",)},
        "j": "ј", "gj": "ѓ", "kj": "ќ", "dz": "ѕ", "dzh": "џ", "lj": "љ", "nj": "њ",
        "ch": "ч", "sh": "ш", "zh": "ж",
    }, popups="g:ѓ k:ќ z:ѕж d:џ c:ч s:ш l:љ n:њ", examples=[
        ("zdravo", "здраво"), ("blagodaram", "благодарам"), ("Makedonija", "Македонија"),
        ("kjerka", "ќерка"), ("gjavol", "ѓавол"), ("dzvezda", "ѕвезда"), ("dzhamija", "џамија"),
        ("shto", "што"), ("zhena", "жена"), ("chovek", "човек"), ("ljubov", "љубов"),
    ], notes=[
        "The spellings follow Macedonian's official romanisation: `gj` ѓ, `kj` ќ, `dz` ѕ, `dzh` џ, `lj` љ, `nj` њ, `j` ј.",
    ]),
    lang("bg", "Bulgarian", "Български", {
        **ABC, **{k: v for k, v in SH.items() if k != "yo"},
        "y": "й", "j": "й", "sht": "щ", "q": "я", "yo": "ьо",
    }, popups="a:ъ u:ъ y:ь e:ѝ", examples=[
        ("zdraveyte", "здравейте"), ("blagodarya", "благодаря"), ("dobro utro", "добро утро"),
        ("Sofiya", "София"), ("shte", "ще"), ("tsvete", "цвете"), ("chovek", "човек"),
        ("zhena", "жена"), ("yunak", "юнак"), ("shofyor", "шофьор"),
    ], notes=[
        "The spellings follow Bulgaria's official romanisation: `zh` ж, `ts` ц, `ch` ч, `sh` ш, `sht` щ, `yu` ю, `ya` я, `y` й.",
        "**ъ** is on a long press of **a** and **u**, and **ь** on **y**. `yo` gives ьо, as in шофьор.",
    ]),
    lang("uk", "Ukrainian", "Українська", {
        **{k: v for k, v in ABC.items() if k not in ("h", "g", "i", "x")},
        "h": "г", "g": "ґ", "i": "і", "y": "и", "j": "й", "x": "х",
        "kh": "х", "zh": "ж", "ts": "ц", "ch": "ч", "sh": "ш", "shch": "щ",
        "ye": "є", "yi": "ї", "yu": "ю", "ya": "я", "yo": "йо",
    }, popups="m:ь i:ї e:є", examples=[
        ("pryvit", "привіт"), ("dyakuyu", "дякую"), ("Kyyiv", "Київ"), ("Ukrayina", "Україна"),
        ("khlib", "хліб"), ("shchastya", "щастя"), ("Yevropa", "Європа"), ("hora", "гора"),
        ("gudzyk", "ґудзик"),
    ], notes=[
        "The spellings follow Ukraine's official romanisation: `h` is г and `g` is ґ, `y` is и and `i` is і, `yi` ї, `ye` є, `kh` х, `shch` щ.",
        "**ь** is on a long press of **m**. The apostrophe stays as it is, as in м'ясо.",
    ]),
    lang("be", "Belarusian", "Беларуская", {
        **{k: v for k, v in ABC.items() if k not in ("h", "i", "w")},
        "h": "г", "i": "і", "y": "ы", "j": "й", "w": "ў",
        **SH,
    }, popups="e:эё m:ь u:ў", examples=[
        ("pryvitanne", "прывітанне"), ("dzyakuj", "дзякуй"), ("Minsk", "Мінск"), ("daw", "даў"),
        ("kniha", "кніга"), ("dobra", "добра"),
    ], notes=[
        "`h` is г, `i` is і, `y` is ы, `j` is й, and `w` is ў.",
        "**э** and **ё** are on a long press of **e**, and **ь** on **m**.",
    ]),
    lang("kk", "Kazakh", "Қазақша", {
        **{k: v for k, v in ABC.items() if k not in ("i", "w")},
        "i": "і", "y": "ы", "j": "ж", "q": "қ", "gh": "ғ", "ng": "ң", "ae": "ә", "oe": "ө", "ue": "ү",
        **{k: v for k, v in SH.items()},
    }, after_vowel={"i": "й", "y": "й"}, popups="a:ә o:ө u:ұү i:и h:һ e:э m:ьъ", region="Central Asia", examples=[
        ("Qazaqstan", "Қазақстан"), ("rakhmet", "рахмет"), ("saelem", "сәлем"), ("jaqsy", "жақсы"),
        ("kitap", "кітап"), ("Almaty", "Алматы"), ("aitu", "айту"), ("bala", "бала"),
    ], notes=[
        "Kazakh letters: `q` қ, `gh` ғ, `ng` ң, `ae` ә, `oe` ө, `ue` ү, and `j` ж.",
        "`i` is і and `y` is ы, but after a vowel both are й: `aitu` gives айту.",
        "**ұ** is on a long press of **u**, **и** on **i**, and **һ** on **h**.",
    ]),
    lang("ky", "Kyrgyz", "Кыргызча", {
        **{k: v for k, v in ABC.items() if k not in ("w",)},
        "y": "ы", "j": "ж", "ng": "ң", "oe": "ө", "ue": "ү",
        **{k: v for k, v in SH.items()},
    }, after_vowel={"i": "й", "y": "й"}, popups="o:ө u:ү n:ң e:э m:ьъ", region="Central Asia", examples=[
        ("salam", "салам"), ("rakhmat", "рахмат"), ("Kyrgyzstan", "Кыргызстан"), ("jakshy", "жакшы"),
        ("Bishkek", "Бишкек"), ("kuen", "күн"), ("ai", "ай"), ("ming", "миң"),
    ], notes=[
        "Kyrgyz letters: `ng` ң, `oe` ө, `ue` ү, and `j` ж.",
        "`y` is ы, but after a vowel `i` and `y` are й: `ai` gives ай.",
    ]),
    lang("tg", "Tajik", "Тоҷикӣ", {
        **{k: v for k, v in ABC.items() if k not in ("h", "w", "c")},
        "h": "ҳ", "kh": "х", "x": "х", "j": "ҷ", "zh": "ж", "y": "й", "q": "қ", "gh": "ғ",
        "ii": "ӣ", "uu": "ӯ", "ch": "ч", "sh": "ш", "yu": "ю", "ya": "я", "yo": "ё",
    }, popups="i:ӣ u:ӯ e:э m:ъ", region="Central Asia", examples=[
        ("salom", "салом"), ("rahmat", "раҳмат"), ("Tojikiston", "Тоҷикистон"), ("Dushanbe", "Душанбе"),
        ("xush", "хуш"), ("qalam", "қалам"), ("ghizo", "ғизо"), ("kitob", "китоб"),
    ], notes=[
        "Tajik letters: `j` ҷ, `q` қ, `gh` ғ, `h` ҳ, `kh` or `x` х, `ii` ӣ and `uu` ӯ.",
        "**ъ** is on a long press of **m**, as in маълум.",
    ]),
    lang("mn", "Mongolian", "Монгол", {
        **{k: v for k, v in ABC.items() if k not in ("e", "w")},
        "e": "э", "ye": "е", "y": "ы", "ii": "ий", "j": "ж", "oe": "ө", "ue": "ү",
        **{k: v for k, v in SH.items()},
    }, after_vowel={"i": "й", "y": "й"}, popups="o:ө u:ү e:е m:ьъ", region="Central Asia", examples=[
        ("Mongol", "Монгол"), ("Ulaanbaatar", "Улаанбаатар"), ("bayarlalaa", "баярлалаа"),
        ("sain baina uu", "сайн байна уу"), ("nom", "ном"), ("khuen", "хүн"), ("ger", "гэр"), ("ene", "энэ"),
    ], notes=[
        "Mongolian letters: `oe` ө, `ue` ү, `e` э (and `ye` е), `j` ж, `ii` ий.",
        "After a vowel, `i` and `y` are й: `sain` gives сайн.",
    ]),
    lang("ka", "Georgian", "ქართული", {
        "a": "ა", "b": "ბ", "g": "გ", "d": "დ", "e": "ე", "v": "ვ", "w": "ვ", "z": "ზ", "i": "ი", "l": "ლ",
        "m": "მ", "n": "ნ", "o": "ო", "r": "რ", "s": "ს", "u": "უ", "f": "ფ", "j": "ჯ", "h": "ჰ", "q": "ყ",
        "t": "თ", "T": "ტ", "k": "ქ", "K": "კ", "p": "ფ", "P": "პ",
        "ts": "ც", "TS": "წ", "Ts": "წ", "ch": "ჩ", "CH": "ჭ", "Ch": "ჭ",
        "kh": "ხ", "x": "ხ", "gh": "ღ", "sh": "შ", "zh": "ჟ", "dz": "ძ",
    }, popups="t:თტ k:ქკ p:ფპ c:ცწჩჭ g:ღ x:ხ s:შ z:ჟძ", region="Western Asia", script="Georgian", cased=False, examples=[
        ("gamarjoba", "გამარჯობა"), ("madloba", "მადლობა"), ("sakartvelo", "საქართველო"),
        ("tbilisi", "თბილისი"), ("Kargi", "კარგი"), ("TSqali", "წყალი"), ("shen", "შენ"),
        ("chven", "ჩვენ"), ("ghvino", "ღვინო"), ("khaCHaPuri", "ხაჭაპური"),
    ], notes=[
        "Lower case types the plain consonants, as in Georgia's official romanisation: `t` თ, `k` ქ, `p` ფ, `ts` ც, `ch` ჩ.",
        "**Capitals type the ejective ones**: `T` ტ, `K` კ, `P` პ, `TS` წ, `CH` ჭ. Georgian has no capital letters, so sentences don't start with a capital by themselves.",
        "`q` is ყ, `gh` ღ, `kh` or `x` ხ, `sh` შ, `zh` ჟ, `dz` ძ, `j` ჯ.",
    ]),
]


def m(type_, scope, value=None):
    d = {"type": type_, "scope": scope}
    if value is not None:
        d["value"] = value
    return d


def cased(roman, letter, case=True):
    """The spelling as typed in lower case, Capitalised and CAPITALS, with the letter to match."""
    out = {roman: letter}
    if case and roman[0].isalpha():
        out[roman[0].upper() + roman[1:]] = letter[0].upper() + letter[1:]
        out[roman.upper()] = letter.upper()
    return out


def patterns(spec, leave_out=()):
    letters = {k: v for k, v in spec["letters"].items() if k not in leave_out}
    found = {}
    for roman, letter in letters.items():
        for f, r in cased(roman, letter, spec["cased"]).items():
            # An exact spelling given in the table wins over a capitalised form of another.
            if f not in found or f == roman:
                found[f] = {"find": f, "replace": r}
    for roman, letter in spec["after_vowel"].items():
        for f, r in cased(roman, letter, spec["cased"]).items():
            if f in found:
                found[f]["rules"] = [{"matches": [m("prefix", "vowel")], "replace": r}]
    return sorted(found.values(), key=lambda p: (-len(p["find"]), p["find"]))


def rules_file(spec, rule_id, name, pats):
    return {
        "schemaVersion": 1,
        "id": rule_id,
        "name": name,
        "licence": "Apache-2.0",
        "source": "Written for this project; generated by tools/phonetic/translit.py",
        "vowels": "aeiouyAEIOUY",
        "consonants": "bcdfghjklmnpqrstvwxzBCDFGHJKLMNPQRSTVWXZ",
        "caseSensitive": "abcdefghijklmnopqrstuvwxyz",
        "patterns": pats,
    }


def layout(spec, lid):
    rows = [list("qwertyuiop"), list("asdfghjkl"), list("zxcvbnm")]
    letters = []
    for r, row in enumerate(rows):
        keys = []
        for i, c in enumerate(row):
            popup = ([DIGITS[i]] if r == 0 else []) + spec["popups"].get(c, [])
            keys.append({"type": "char", "value": c, "popup": popup} if popup else c)
        letters.append(keys)
    letters[1] = [{"type": "spacer", "width": 0.5}] + letters[1] + [{"type": "spacer", "width": 0.5}]
    letters[2] = [{"type": "shift", "width": 1.5}] + letters[2] + [{"type": "backspace", "width": 1.5}]
    unknown = [k for k in spec["popups"] if not any(k in row for row in rows)]
    assert not unknown, f"{spec['id']}: long press on keys that don't exist: {unknown}"
    sheets = json.loads(json.dumps(ENGLISH["sheets"]))
    sheets["letters"]["rows"] = letters + [sheets["letters"]["rows"][-1]]
    return {
        "schemaVersion": 1, "id": lid, "name": f"{spec['native']} (abc)", "locale": spec["id"],
        "kind": "text", "numberRow": list(DIGITS), "sheets": sheets,
    }


def write_json(path, data, indent=1):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=indent)
        f.write("\n")


def guide(spec, pack_id):
    name, native = spec["name"], spec["native"]
    lines = [
        "---",
        "layout: default",
        f"title: Abc → {name} ({native})",
        f"description: How to type {name} with English letters in Quil Keyboard.",
        "---",
        "",
        "<!-- Written by tools/phonetic/translit.py; edit the table there, not this file. -->",
        "",
        f"# Abc <span class='arrow'>→</span> {name} ({native})",
        "",
        f"Abc <span class='arrow'>→</span> {name} is a free download: in the app, go to **Languages → More languages → Find languages**. "
        f"You type **with English letters**, and they turn into {spec['script']} as you type. The space bar shows **Abc <span class='arrow'>→</span> {native}**.",
        "",
        f"It is separate from [{name}]({spec['id']}.html), which has the {spec['script']} keys. You can have both and switch between them on the space bar.",
        "",
        "## Everyday typing",
        "",
        "| You type | You get |",
        "|---|---|",
    ]
    lines += [f"| `{t}` | {g} |" for t, g in spec["examples"]]
    lines += ["", "Capitals follow what you type: `Sh` and `SH` both give Ш." if spec["cased"] else "Capital letters type letters of their own, shown below.", "", "## Letters", ""]
    special = [(k, v) for k, v in spec["letters"].items() if len(k) > 1 or k in ("j", "y", "q", "w", "x", "h", "g", "i", "e", "'")]
    special = [(k, v) for k, v in special if ABC.get(k) != v]
    lines += ["| Keys | Letter | Keys | Letter | Keys | Letter |", "|---|---|---|---|---|---|"]
    for i in range(0, len(special), 3):
        row = special[i:i + 3]
        cells = [f"`{k}` | {v}" for k, v in row] + [" | "] * (3 - len(row))
        lines.append("| " + " | ".join(cells) + " |")
    lines.append("")
    if spec["after_vowel"]:
        shown = ", ".join(f"`{k}`" for k in spec["after_vowel"])
        lines += [f"After a vowel, {shown} give{'s' if len(spec['after_vowel']) == 1 else ''} {next(iter(spec['after_vowel'].values()))}.", ""]
    lines += spec["notes"] and [f"- {n}" for n in spec["notes"]] + [""] or []
    lines += ["Hold the full stop for more punctuation. The other letters are typed as they sound, as in the table above.", "",
              f"Word suggestions are not available for {name} yet.", ""]
    with open(f"website/languages/{pack_id}.md", "w", encoding="utf-8") as f:
        f.write("\n".join(lines))


def main():
    for spec in LANGUAGES:
        code = spec["id"]
        pack_id = f"{code}_phonetic"
        lid = f"{code}_translit"
        write_json(f"packs/{pack_id}/phonetic/{lid}.json", rules_file(spec, lid, f"{spec['name']} transliteration", patterns(spec)))
        language = {
            "schemaVersion": 1, "id": pack_id, "name": spec["name"], "nativeName": spec["native"], "locale": code,
            "layout": lid, "input": "phonetic", "phoneticRules": lid,
        }
        if spec["strict"]:
            strict_id = f"{lid}_strict"
            write_json(f"packs/{pack_id}/phonetic/{strict_id}.json",
                       rules_file(spec, strict_id, f"{spec['name']} transliteration, letters apart", patterns(spec, spec["strict"])))
            language["alternativeRules"] = [strict_id]
        language["autoCapitalize"] = spec["cased"]
        write_json(f"packs/{pack_id}/languages/{pack_id}.json", language, indent=2)
        write_json(f"packs/{pack_id}/layouts/{lid}.json", layout(spec, lid), indent=2)
        release = f"packs/{pack_id}/release.json"
        if not os.path.exists(release):
            with open(release, "w", encoding="utf-8") as f:
                f.write('{\n  "version": 1,\n  "licence": "Apache-2.0"\n}\n')
        guide(spec, pack_id)
    print(f"Wrote {len(LANGUAGES)} transliteration packs")


main()
