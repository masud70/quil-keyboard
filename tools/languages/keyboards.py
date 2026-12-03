"""Generates the keyboard-layout language packs and their website guides.

Run from the repo root: python3 tools/languages/keyboards.py

Each language below is typed directly: its keys type its own letters, and letters with marks are
on a long press. For each one this writes, in packs/<id>/:
  languages/<id>.json, layouts/<layout>.json, and release.json (version 1, for a new pack only;
  after that, raise the version by hand when the pack changes)
and its guide, website/languages/<id>.md. It also writes website/_data/languages.yml, the list
of every language (bundled, phonetic and these) that the website's Languages page shows.

The symbol sheets and the bottom row come from the English layout. Long-press symbols on the
letter keys are added by the keyboard itself (LongPressSymbols), so they are not listed here.
"""
import json
import os
import unicodedata

ROOT = os.getcwd()
ENGLISH = json.load(open(os.path.join(ROOT, "app/src/main/assets/layouts/en_qwerty.json"), encoding="utf-8"))

QWERTY = ["qwertyuiop", "asdfghjkl", "zxcvbnm"]
QWERTZ = ["qwertzuiop", "asdfghjkl", "yxcvbnm"]
JCUKEN = ["йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю"]

LATIN_DIGITS = "1234567890"
ARABIC_DIGITS = "١٢٣٤٥٦٧٨٩٠"
PERSIAN_DIGITS = "۱۲۳۴۵۶۷۸۹۰"

BASE_PUNCTUATION = ["?", "!", "'", "\"", "-", ":", ";"]


def lang(id, name, native, rows, popups="", layout="qwerty", region="Europe", currency=None,
         quotes="", digits=LATIN_DIGITS, notes="", period=".", comma=",", punctuation=None,
         capitalize=True, about=None, extra_keys=None):
    """[popups]: space-separated groups "key:alternates", e.g. "a:áà e:é". Alternates longer than
    one character are separated by commas ("o:oʻ," or "e:ẹ,é,ẹ́")."""
    groups = {}
    for group in popups.split():
        key, alternates = group.split(":", 1)
        groups[key] = [a for a in alternates.split(",") if a] if "," in alternates else list(alternates)
    return dict(id=id, name=name, native=native, rows=rows, popups=groups, layout=layout, region=region,
                currency=currency, quotes=list(quotes), digits=digits, notes=notes, period=period,
                comma=comma, punctuation=punctuation, capitalize=capitalize, about=about,
                extra_keys=extra_keys or [])


LANGUAGES = [
    # --- Western and northern Europe ---
    lang("pt", "Portuguese", "Português", QWERTY, "a:áàâãä e:éêè i:í o:óôõö u:úü c:ç", currency="€", quotes="«»“”"),
    lang("it", "Italian", "Italiano", QWERTY, "a:àá e:èé i:ìí o:òó u:ùú", currency="€", quotes="«»"),
    lang("nl", "Dutch", "Nederlands", QWERTY, "a:áä e:éëè i:ïí o:óö u:úü", currency="€", quotes="‘’„”"),
    lang("ca", "Catalan", "Català", QWERTY, "a:à e:èé i:íï o:òó u:úü c:ç n:ñ l:l·l,·", currency="€", quotes="«»",
         punctuation=["¿", "¡"]),
    lang("gl", "Galician", "Galego", ["qwertyuiop", "asdfghjklñ", "zxcvbnm"], "a:á e:é i:í o:ó u:úü", currency="€",
         quotes="«»", punctuation=["¿", "¡"]),
    lang("eu", "Basque", "Euskara", ["qwertyuiop", "asdfghjklñ", "zxcvbnm"], "c:ç u:ü", currency="€", quotes="«»"),
    lang("ga", "Irish", "Gaeilge", QWERTY, "a:á e:é i:í o:ó u:ú", currency="€"),
    lang("gd", "Scottish Gaelic", "Gàidhlig", QWERTY, "a:à e:è i:ì o:ò u:ù", currency="£"),
    lang("cy", "Welsh", "Cymraeg", QWERTY, "a:âäáà e:êëéè i:îïíì o:ôöóò u:ûüúù w:ŵẅẃẁ y:ŷÿýỳ", currency="£"),
    lang("lb", "Luxembourgish", "Lëtzebuergesch", QWERTZ, "a:äà e:ëéè o:ö u:ü", layout="qwertz", currency="€", quotes="„“"),
    lang("is", "Icelandic", "Íslenska", ["qwertyuiopð", "asdfghjklæ", "zxcvbnmþ"], "a:á e:é i:í o:óö u:ú y:ý",
         currency="kr", quotes="„“"),
    lang("fo", "Faroese", "Føroyskt", ["qwertyuiopå", "asdfghjklæø", "zxcvbnmð"], "a:á i:í o:óö u:ú y:ý",
         currency="kr", quotes="„“"),
    lang("sv", "Swedish", "Svenska", ["qwertyuiopå", "asdfghjklöä", "zxcvbnm"], "e:é a:à ä:æ ö:ø u:ü",
         currency="kr", quotes="”’"),
    lang("nb", "Norwegian", "Norsk", ["qwertyuiopå", "asdfghjkløæ", "zxcvbnm"], "e:éèê o:óòô a:àá ø:ö æ:ä u:ü",
         currency="kr", quotes="«»"),
    lang("da", "Danish", "Dansk", ["qwertyuiopå", "asdfghjklæø", "zxcvbnm"], "e:é a:á æ:ä ø:ö u:ü",
         currency="kr", quotes="»«„“"),
    lang("fi", "Finnish", "Suomi", ["qwertyuiopå", "asdfghjklöä", "zxcvbnm"], "s:š z:ž a:à e:é u:ü ö:ø ä:æ",
         currency="€", quotes="”’"),
    lang("et", "Estonian", "Eesti", ["qwertyuiopüõ", "asdfghjklöä", "zxcvbnm"], "s:š z:ž", currency="€", quotes="„“"),
    lang("lv", "Latvian", "Latviešu", QWERTY, "a:ā c:č e:ē g:ģ i:ī k:ķ l:ļ n:ņ s:š u:ū z:ž", currency="€", quotes="«»„“"),
    lang("lt", "Lithuanian", "Lietuvių", QWERTY, "a:ą c:č e:ęė i:į s:š u:ųū z:ž", currency="€", quotes="„“"),
    lang("mt", "Maltese", "Malti", QWERTY, "c:ċ g:ġ h:ħ z:ż a:à e:è i:ìî o:ò u:ù", currency="€"),
    # --- Central and eastern Europe ---
    lang("pl", "Polish", "Polski", QWERTY, "a:ą c:ć e:ę l:ł n:ń o:ó s:ś z:żź", currency="zł", quotes="„”«»"),
    lang("cs", "Czech", "Čeština", QWERTZ, "a:á c:č d:ď e:éě i:í n:ň o:ó r:ř s:š t:ť u:úů y:ý z:ž",
         layout="qwertz", currency="Kč", quotes="„“"),
    lang("sk", "Slovak", "Slovenčina", QWERTZ, "a:áä c:č d:ď e:é i:í l:ĺľ n:ň o:óô r:ŕ s:š t:ť u:ú y:ý z:ž",
         layout="qwertz", currency="€", quotes="„“"),
    lang("hu", "Hungarian", "Magyar", QWERTZ, "a:á e:é i:í o:óöő u:úüű", layout="qwertz", currency="Ft", quotes="„”"),
    lang("ro", "Romanian", "Română", QWERTY, "a:ăâ i:î s:ș t:ț", currency="lei", quotes="„”«»"),
    lang("hr", "Croatian", "Hrvatski", QWERTZ, "c:čć d:đ s:š z:ž", layout="qwertz", currency="€", quotes="„“"),
    lang("bs", "Bosnian", "Bosanski", QWERTZ, "c:čć d:đ s:š z:ž", layout="qwertz", currency="KM", quotes="„“"),
    lang("sl", "Slovenian", "Slovenščina", QWERTZ, "c:čć d:đ s:š z:ž", layout="qwertz", currency="€", quotes="„“"),
    lang("sq", "Albanian", "Shqip", QWERTY, "e:ë c:ç", currency="L", quotes="„“«»"),
    lang("uk", "Ukrainian", "Українська", ["йцукенгшщзхї", "фівапролджє", "ячсмитьбю"], "г:ґ ь:'",
         layout="jcuken", currency="₴", quotes="«»„“"),
    lang("be", "Belarusian", "Беларуская", ["йцукенгшўзх'", "фывапролджэ", "ячсмітьбю"], "е:ё г:ґ",
         layout="jcuken", currency="Br", quotes="«»„“"),
    lang("bg", "Bulgarian", "Български", ["явертъуиопшщ", "асдфгхйклю", "зьцжбнмч"], "и:ѝ",
         layout="phonetic", currency="лв", quotes="„“«»",
         about="It uses the **phonetic** Bulgarian layout, where most letters sit on the key of the Latin letter that sounds like them (в on w, ж on v)."),
    lang("sr", "Serbian", "Српски", ["љњертзуиопшђ", "асдфгхјклчћ", "џцвбнмж"], "", layout="standard",
         currency="дин", quotes="„“"),
    lang("mk", "Macedonian", "Македонски", ["љњертѕуиопшѓ", "асдфгхјклчќ", "зџцвбнмж"], "", layout="standard",
         currency="ден", quotes="„“"),
    lang("el", "Greek", "Ελληνικά", [";ςερτυθιοπ", "ασδφγηξκλ", "ζχψωβνμ"], "ε:έ υ:ύϋΰ ι:ίϊΐ ο:ό α:ά η:ή ω:ώ",
         layout="standard", currency="€", quotes="«»"),
    # --- Caucasus and Central Asia ---
    lang("tr", "Turkish", "Türkçe", ["qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç"], "a:â u:û", layout="q",
         region="Western Asia", currency="₺", quotes="“”«»",
         notes="The keyboard has both **ı** (without a dot) and **i**, and shift gives **I** and **İ**, as in Turkish."),
    lang("az", "Azerbaijani", "Azərbaycanca", ["qüertyuiopöğ", "asdfghjklıə", "zxcvbnmçş"], "", layout="standard",
         region="Western Asia", currency="₼", quotes="“”«»"),
    lang("ka", "Georgian", "ქართული", ["ქწერტყუიოპ", "ასდფგჰჯკლ", "ზხცვბნმ"], "წ:ჭ რ:ღ ტ:თ ს:შ ჯ:ჟ ზ:ძ ც:ჩ",
         layout="standard", region="Western Asia", currency="₾", quotes="„“", capitalize=False,
         about="It uses the standard Georgian layout, where most letters sit on the key of the Latin letter that sounds like them."),
    lang("hy", "Armenian", "Հայերեն", ["էթփձջրչճժշխծ", "քոեռտըւիօպ", "ասդֆգհյկլ", "զղցվբնմ"], "ե:և",
         layout="phonetic", region="Western Asia", currency="֏", quotes="«»", period="։",
         punctuation=["՞", "՜", "՛", "."],
         about="It uses the **phonetic** Armenian layout: the three lower rows follow the Latin letters that sound alike (ք on q, ո on w), and the top row has the letters left over."),
    lang("kk", "Kazakh", "Қазақша", JCUKEN, "а:ә и:і н:ң г:ғ у:үұ к:қ о:ө х:һ е:ё", layout="jcuken",
         region="Central Asia", currency="₸", quotes="«»"),
    lang("ky", "Kyrgyz", "Кыргызча", JCUKEN, "н:ң о:ө у:ү е:ё", layout="jcuken", region="Central Asia",
         currency="сом", quotes="«»"),
    lang("tg", "Tajik", "Тоҷикӣ", JCUKEN, "г:ғ и:ӣ к:қ у:ӯ х:ҳ ч:ҷ е:ё", layout="jcuken", region="Central Asia",
         currency="смн", quotes="«»"),
    lang("uz", "Uzbek", "Oʻzbekcha", QWERTY, "o:oʻ, g:gʻ,", region="Central Asia", currency="soʻm", quotes="“”«»",
         punctuation=["ʻ", "ʼ"],
         notes="Hold **o** for **oʻ** and **g** for **gʻ**. The ʻ and ʼ signs are on a long press of the full stop."),
    lang("mn", "Mongolian", "Монгол", ["фцужэнгшүзкъ", "йыбөахролдп", "ячёсмитьвю"], "", layout="standard",
         region="Central Asia", currency="₮", quotes="«»"),
    # --- Middle East ---
    lang("ar", "Arabic", "العربية", ["ضصثقفغعهخحج", "شسيبلاتنمكط", "ذءؤرىةوزظد"],
         "ا:أ,إ,آ,ٱ ي:ئ و:ؤ ه:ة ل:لا, ء:َ,ُ,ِ,ّ,ْ,ً,ٌ,ٍ", layout="standard", region="Middle East", digits=ARABIC_DIGITS,
         comma="،", punctuation=["؟", "؛", "،"], quotes="«»",
         notes="Hold **ء** for the vowel marks (harakat)."),
    lang("fa", "Persian", "فارسی", ["ضصثقفغعهخحجچ", "شسیبلاتنمکگ", "ظطزرذدپو"],
         "ز:ژ ا:آ,أ ی:ئ,ي ه:ۀ,ة ک:ك و:ؤ", layout="standard", region="Middle East", digits=PERSIAN_DIGITS,
         comma="،", punctuation=["؟", "؛", "،"], quotes="«»", currency="﷼",
         extra_keys=[{"type": "char", "value": "\u200c", "label": "نیم\u200cفاصله", "width": 2}],
         notes="The **نیم\u200cفاصله** key types the half-space (zero-width non-joiner), as in می\u200cخواهم."),
    lang("ur", "Urdu", "اردو", ["قوعرتےءیہپ", "اسدفگحجکل", "زشچطبنم"],
         "ر:ڑ ت:ٹ ے:ۓ ء:ئ ہ:ۃ,ھ ا:آ س:ص د:ڈ گ:غ ح:ھ ج:ض ک:خ ز:ذ ش:ژ چ:ث ط:ظ ن:ں",
         layout="phonetic", region="South Asia", digits=PERSIAN_DIGITS, comma="،", period="۔",
         punctuation=[".", "؟", "؛", "،"], quotes="«»", currency="₨",
         about="It uses the **phonetic** Urdu layout: letters sit on the key of the Latin letter that sounds like them (ب on b, ک on k), and the letters a Latin key can't hold are on a long press of a similar one."),
    lang("he", "Hebrew", "עברית", ["קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ"], "", layout="standard",
         region="Middle East", currency="₪", quotes="„”", punctuation=["״", "׳"]),
    lang("ku", "Kurdish (Kurmanji)", "Kurdî", QWERTY, "c:ç e:ê i:î s:ş u:û", region="Middle East", quotes="«»"),
    # --- Africa ---
    lang("sw", "Swahili", "Kiswahili", QWERTY, region="Africa"),
    lang("af", "Afrikaans", "Afrikaans", QWERTY, "a:á e:êéèë i:îïí o:ôöó u:ûüú y:ý", region="Africa", currency="R"),
    lang("zu", "Zulu", "isiZulu", QWERTY, region="Africa", currency="R"),
    lang("xh", "Xhosa", "isiXhosa", QWERTY, region="Africa", currency="R"),
    lang("st", "Sesotho", "Sesotho", QWERTY, "s:š", region="Africa"),
    lang("tn", "Setswana", "Setswana", QWERTY, "e:ê o:ô", region="Africa"),
    lang("so", "Somali", "Soomaali", QWERTY, region="Africa"),
    lang("ha", "Hausa", "Hausa", QWERTY, "b:ɓ d:ɗ k:ƙ y:ƴ", region="Africa", currency="₦"),
    lang("yo", "Yoruba", "Yorùbá", QWERTY, "e:ẹ,é,è,ẹ́,ẹ̀ o:ọ,ó,ò,ọ́,ọ̀ s:ṣ a:á,à i:í,ì u:ú,ù n:ń,ǹ,m̀",
         region="Africa", currency="₦"),
    lang("ig", "Igbo", "Igbo", QWERTY, "i:ị,í,ì o:ọ,ó,ò u:ụ,ú,ù n:ṅ,ń a:á,à e:é,è", region="Africa", currency="₦"),
    lang("rw", "Kinyarwanda", "Ikinyarwanda", QWERTY, region="Africa"),
    lang("mg", "Malagasy", "Malagasy", QWERTY, "o:ô e:éèê a:à n:ñ", region="Africa"),
    lang("ny", "Chichewa", "Chichewa", QWERTY, "w:ŵ", region="Africa"),
    lang("sn", "Shona", "chiShona", QWERTY, region="Africa"),
    lang("om", "Oromo", "Afaan Oromoo", QWERTY, region="Africa"),
    lang("wo", "Wolof", "Wolof", QWERTY, "a:à e:éë o:ó n:ñŋ", region="Africa"),
    lang("lg", "Luganda", "Luganda", QWERTY, "n:ŋ", region="Africa"),
    lang("ln", "Lingala", "Lingála", QWERTY, "e:ɛ,é,è o:ɔ,ó,ò a:á,â i:í u:ú", region="Africa"),
    # --- South-east Asia and the Pacific ---
    lang("id", "Indonesian", "Bahasa Indonesia", QWERTY, "e:é", region="South-east Asia and the Pacific", currency="Rp"),
    lang("ms", "Malay", "Bahasa Melayu", QWERTY, region="South-east Asia and the Pacific", currency="RM"),
    lang("fil", "Filipino", "Filipino", QWERTY, "n:ñ", region="South-east Asia and the Pacific", currency="₱"),
    lang("ceb", "Cebuano", "Cebuano", QWERTY, "n:ñ", region="South-east Asia and the Pacific", currency="₱"),
    lang("jv", "Javanese", "Basa Jawa", QWERTY, "e:éè", region="South-east Asia and the Pacific", currency="Rp"),
    lang("su", "Sundanese", "Basa Sunda", QWERTY, "e:é", region="South-east Asia and the Pacific", currency="Rp"),
    lang("mi", "Māori", "Te Reo Māori", QWERTY, "a:ā e:ē i:ī o:ō u:ū", region="South-east Asia and the Pacific", currency="$"),
    # --- The Americas ---
    lang("qu", "Quechua", "Runasimi", QWERTY, "n:ñ", region="The Americas", punctuation=["¿", "¡"]),
    lang("gn", "Guarani", "Avañeʼẽ", QWERTY, "a:ã e:ẽ i:ĩ o:õ u:ũ y:ỹ g:g̃, n:ñ", region="The Americas",
         punctuation=["ʼ", "¿", "¡"], notes="The puso (ʼ) is on a long press of the full stop."),
    lang("ht", "Haitian Creole", "Kreyòl ayisyen", QWERTY, "e:è o:ò a:à", region="The Americas"),
    # --- Constructed and classical ---
    lang("eo", "Esperanto", "Esperanto", QWERTY, "c:ĉ g:ĝ h:ĥ j:ĵ s:ŝ u:ŭ", region="Constructed and classical"),
    lang("la", "Latin", "Latina", QWERTY, "a:ā e:ē i:ī o:ō u:ū y:ȳ", region="Constructed and classical"),
]

LAYOUT_NAMES = {
    "qwerty": "the **QWERTY** layout, like English",
    "qwertz": "the **QWERTZ** layout, where **z** and **y** are swapped compared with English",
    "jcuken": "the standard **ЙЦУКЕН** layout",
    "q": "the Turkish **Q** layout",
    "standard": "the standard layout",
    "phonetic": "the phonetic layout",
}

# The languages written by hand (bundled, phonetic and the first keyboard packs), for the list.
OTHERS = {
    "en": ("Keyboard (QWERTY)", "Global"),
    "bn": ("Phonetic, with English letters (Avro)", "South Asia"),
    "hi": ("Phonetic, with English letters", "South Asia"),
    "mr": ("Phonetic, with English letters", "South Asia"),
    "gu": ("Phonetic, with English letters", "South Asia"),
    "pa": ("Phonetic, with English letters", "South Asia"),
    "ne": ("Phonetic, with English letters", "South Asia"),
    "kok": ("Phonetic, with English letters", "South Asia"),
    "or": ("Phonetic, with English letters", "South Asia"),
    "te": ("Phonetic, with English letters", "South Asia"),
    "kn": ("Phonetic, with English letters", "South Asia"),
    "ml": ("Phonetic, with English letters (Mozhi)", "South Asia"),
    "ta": ("Phonetic, with English letters", "South Asia"),
    "ru": ("Latin letters, turned into Cyrillic", "Europe"),
    "fr": ("Keyboard (AZERTY)", "Europe"),
    "de": ("Keyboard (QWERTZ)", "Europe"),
    "es": ("Keyboard (QWERTY with ñ)", "Europe"),
    # Written by tools/phonetic/translit.py.
    "sr_phonetic": ("Phonetic, with English letters", "Europe"),
    "mk_phonetic": ("Phonetic, with English letters", "Europe"),
    "bg_phonetic": ("Phonetic, with English letters", "Europe"),
    "uk_phonetic": ("Phonetic, with English letters", "Europe"),
    "be_phonetic": ("Phonetic, with English letters", "Europe"),
    "kk_phonetic": ("Phonetic, with English letters", "Central Asia"),
    "ky_phonetic": ("Phonetic, with English letters", "Central Asia"),
    "tg_phonetic": ("Phonetic, with English letters", "Central Asia"),
    "mn_phonetic": ("Phonetic, with English letters", "Central Asia"),
    "ka_phonetic": ("Phonetic, with English letters", "Western Asia"),
    # Written by tools/phonetic/ethiopic.py, indic.py and assamese.py.
    "am": ("Phonetic, with English letters", "Africa"),
    "ti": ("Phonetic, with English letters", "Africa"),
    "sa": ("Phonetic, with English letters", "South Asia"),
    "as": ("Phonetic, with English letters (Avro)", "South Asia"),
}
BUNDLED = {"en"}
REGIONS = ["Global", "South Asia", "Europe", "Western Asia", "Central Asia", "Middle East", "Africa",
           "South-east Asia and the Pacific", "The Americas", "Constructed and classical"]


def has_case(text):
    return text.upper() != text.lower()


def char_key(value, popup=None):
    key = {"type": "char", "value": value}
    if popup:
        key["popup"] = popup
    return key


def letter_rows(spec):
    rows = []
    # Georgian letters have capitals (Mtavruli) though everyday text doesn't use them, so it
    # keeps shift but turns automatic capitals off.
    cased = any(has_case(c) for row in spec["rows"] for c in row)
    for r, letters in enumerate(spec["rows"]):
        keys = []
        for i, letter in enumerate(letters):
            popup = []
            # The top row offers digits on a long press, as in English.
            if r == 0 and i < 10 and len(spec["rows"]) == 3:
                popup.append(spec["digits"][i])
            if r == 1 and i < 10 and len(spec["rows"]) == 4:
                popup.append(spec["digits"][i])
            popup += [p for p in spec["popups"].get(letter, []) if p not in popup]
            keys.append(char_key(letter, popup))
        rows.append(keys)
    last = rows[-1]
    rows[-1] = ([{"type": "shift", "width": 1.5}] if cased else []) + last + spec["extra_keys"] + [{"type": "backspace", "width": 1.5}]
    # Short rows are padded with spacers, so a touch beside them reaches the nearest key.
    widths = [sum(k.get("width", 1) for k in row) for row in rows]
    widest = max(widths)
    for row, width in zip(rows, widths):
        pad = (widest - width) / 2
        if pad > 0:
            row.insert(0, {"type": "spacer", "width": pad})
            row.append({"type": "spacer", "width": pad})
    used = {c for row in spec["rows"] for c in row}
    missing = [k for k in spec["popups"] if k not in used]
    assert not missing, f"{spec['id']}: long press on keys that don't exist: {missing}"
    return rows, cased


def bottom_row(spec):
    row = json.loads(json.dumps(ENGLISH["sheets"]["letters"]["rows"][-1]))
    comma = next(k for k in row if k.get("value") == ",")
    period = next(k for k in row if k.get("value") == ".")
    if spec["comma"] != ",":
        comma["value"] = spec["comma"]
        comma["popup"] = [","]
    punctuation = (spec["punctuation"] or []) + [p for p in BASE_PUNCTUATION if p not in (spec["punctuation"] or [])]
    punctuation += [q for q in spec["quotes"] if q not in punctuation]
    if spec["period"] != ".":
        period["value"] = spec["period"]
        punctuation = [p for p in punctuation if p != spec["period"]]
        if "." not in punctuation:
            punctuation.insert(0, ".")
    period["popup"] = punctuation
    return row


def symbol_sheets(spec):
    sheets = json.loads(json.dumps({k: v for k, v in ENGLISH["sheets"].items() if k != "letters"}))
    currency = spec["currency"]
    if currency:
        for row in sheets["symbols"]["rows"]:
            for key in row:
                if isinstance(key, dict) and key.get("value") == "$":
                    rest = [c for c in key["popup"] if c != currency]
                    key["popup"] = [currency] + rest
    if spec["digits"] != LATIN_DIGITS:
        # The symbols page types the language's own digits, with the Latin ones on a long press.
        sheets["symbols"]["rows"][0] = [char_key(d, [l]) for d, l in zip(spec["digits"], LATIN_DIGITS)]
    return sheets


def layout_id(spec):
    return f"{spec['id']}_{spec['layout']}"


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


def write_pack(spec):
    rows, cased = letter_rows(spec)
    lid = layout_id(spec)
    layout = {
        "schemaVersion": 1,
        "id": lid,
        "name": spec["native"],
        "locale": spec["id"],
        "kind": "text",
        "numberRow": list(spec["digits"]),
        "sheets": {"letters": {"rows": rows + [bottom_row(spec)]}, **symbol_sheets(spec)},
    }
    write_json(f"packs/{spec['id']}/layouts/{lid}.json", layout)
    language = {
        "schemaVersion": 1, "id": spec["id"], "name": spec["name"], "nativeName": spec["native"],
        "locale": spec["id"], "layout": lid,
    }
    if not spec["capitalize"]:
        language["autoCapitalize"] = False
    write_json(f"packs/{spec['id']}/languages/{spec['id']}.json", language)
    release = f"packs/{spec['id']}/release.json"
    if not os.path.exists(release):
        with open(release, "w", encoding="utf-8") as f:
            f.write('{\n  "version": 1,\n  "licence": "Apache-2.0"\n}\n')
    return cased


def is_rtl(spec):
    return any(unicodedata.bidirectional(c) in ("R", "AL") for c in spec["rows"][0])


def guide(spec, cased):
    name, native = spec["name"], spec["native"]
    title = name if name == native else f"{name} ({native})"
    out = [
        "---",
        "layout: default",
        f"title: {title}",
        f"description: How to type {name} with Quil Keyboard.",
        "---",
        "",
        "<!-- Written by tools/languages/keyboards.py; edit the table there, not this file. -->",
        "",
        f"# {title}",
        "",
        f"{name} is a free download: in the app, go to **Languages → More languages → Find languages**. "
        + (spec["about"] or f"It uses {LAYOUT_NAMES[spec['layout']]}."),
        "",
        "## The keys",
        "",
        '<table class="keys">',
    ]
    for r, letters in enumerate(spec["rows"]):
        cells = "".join(f"<td>{c}</td>" for c in letters)
        out.append(f"<tr>{cells}</tr>")
    out += ["</table>", ""]
    if is_rtl(spec):
        out += ["The keys are shown left to right, as they are on the keyboard. Text is written right to left.", ""]
    accents = {k: v for k, v in spec["popups"].items()}
    if accents:
        out += [
            "## More letters",
            "",
            "Hold a key to see more letters, then slide to one and release.",
            "",
            "| Key | Hold it for |",
            "|---|---|",
        ]
        for key, alternates in accents.items():
            shown = [a if a.strip() and unicodedata.category(a[0]) not in ("Mn", "Cf") else ("◌" + a if a.strip() and unicodedata.category(a[0]) == "Mn" else "ZWNJ") for a in alternates]
            out.append(f"| {key} | {' '.join(shown)} |")
        out.append("")
    out += ["## Punctuation and numbers", ""]
    extras = list(spec["punctuation"] or []) + [q for q in spec["quotes"] if q not in (spec["punctuation"] or [])]
    extras = [e for e in extras if e.strip() and e != "‌"]
    stop = "full-stop key" if spec["period"] == "." else f"full-stop key, which types **{spec['period']}**,"
    if extras:
        out.append(f"Hold the {stop} for more punctuation, including {' '.join(extras)}.")
    else:
        out.append(f"Hold the {stop} for more punctuation.")
    if spec["comma"] != ",":
        out.append(f"The comma key types **{spec['comma']}**.")
    if spec["digits"] != LATIN_DIGITS:
        out.append(f"The number row and the symbols page type {name} digits ({spec['digits'][:3]} …); hold one for the Latin digit.")
    out.append("Every letter key also has a symbol on a long press, shown in its corner.")
    out.append("")
    if spec["notes"]:
        out += [spec["notes"], ""]
    if not cased:
        out += [f"{name} has no capital letters, so the keyboard has no shift key.", ""]
    if os.path.exists(f"packs/{spec['id']}_phonetic"):
        out += [f"To type {name} with English letters instead, there is also [Abc <span class='arrow'>→</span> {name}]({spec['id']}_phonetic.html), a separate download. You can have both.", ""]
    out += [f"Word suggestions are not available for {name} yet.", ""]
    path = f"website/languages/{spec['id']}.md"
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(out))


def language_list(generated):
    entries = []
    bundled = {}
    for lid in sorted(BUNDLED):
        bundled[lid] = json.load(open(f"app/src/main/assets/languages/{lid}.json", encoding="utf-8"))
    packs = {}
    for lid in sorted(os.listdir("packs")):
        path = f"packs/{lid}/languages/{lid}.json"
        if os.path.exists(path):
            packs[lid] = json.load(open(path, encoding="utf-8"))
    for lid, pack in {**bundled, **packs}.items():
        if lid in generated:
            spec = generated[lid]
            typing = {
                "qwerty": "Keyboard (QWERTY)", "qwertz": "Keyboard (QWERTZ)", "jcuken": "Keyboard (ЙЦУКЕН)",
                "q": "Keyboard (Turkish Q)", "standard": "Keyboard", "phonetic": "Keyboard (phonetic layout)",
            }[spec["layout"]]
            region = spec["region"]
        else:
            assert lid in OTHERS, f"{lid}: add it to OTHERS"
            typing, region = OTHERS[lid]
        entries.append({
            "id": lid, "name": pack["name"], "native": pack["nativeName"], "typing": typing,
            "region": region, "builtin": lid in BUNDLED, "phonetic": pack.get("input") == "phonetic",
        })
    assert all(e["region"] in REGIONS for e in entries)
    entries.sort(key=lambda e: (REGIONS.index(e["region"]), e["name"], e["phonetic"]))
    lines = ["# Written by tools/languages/keyboards.py from the language packs. Don't edit by hand.", ""]
    for e in entries:
        lines.append(f"- id: {e['id']}")
        for k in ("name", "native", "typing", "region"):
            lines.append(f"  {k}: {json.dumps(e[k], ensure_ascii=False)}")
        lines.append(f"  builtin: {'true' if e['builtin'] else 'false'}")
        lines.append(f"  phonetic: {'true' if e['phonetic'] else 'false'}")
    os.makedirs("website/_data", exist_ok=True)
    with open("website/_data/languages.yml", "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    with open("website/_data/regions.yml", "w", encoding="utf-8") as f:
        f.write("# The order of the regions on the Languages page.\n" + "".join(f"- {json.dumps(r)}\n" for r in REGIONS))
    return entries


def main():
    ids = [s["id"] for s in LANGUAGES]
    assert len(ids) == len(set(ids)), "a language is listed twice"
    clash = [i for i in ids if i in OTHERS]
    assert not clash, f"already written by hand: {clash}"
    generated = {}
    for spec in LANGUAGES:
        cased = write_pack(spec)
        guide(spec, cased)
        generated[spec["id"]] = spec
    entries = language_list(generated)
    print(f"Wrote {len(LANGUAGES)} keyboard packs; {len(entries)} packs in the list, {len({e['name'] for e in entries})} languages")


main()
