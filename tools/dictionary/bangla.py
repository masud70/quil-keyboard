"""Builds the Bangla suggestion data in app/src/main/suggest/bn/ (Phase 4, FR-23, FR-30 to FR-32).

    python3 tools/dictionary/bangla.py <large_bn.msgpack.gz> <bn_full.txt> <wikitext-dir> [<eval-sample-out>]

Inputs (all CC BY-SA 4.0, the sources chosen in docs/decisions.md):
  large_bn.msgpack.gz  wordfreq's Bangla word frequencies (https://github.com/rspeer/wordfreq)
  bn_full.txt          OpenSubtitles 2018 word counts (https://github.com/hermitdave/FrequencyWords)
  <wikitext-dir>       Bangla Wikipedia sentences from wikitext.py: train.txt and heldout.txt

Writes:
  words.txt        key<TAB>word<TAB>cost, sorted by key; cost = -10 log10 P(word); the key comes
                   from keys.json (the keyboard computes the same keys, and a test checks it)
  next.txt         previous<TAB>next cost<TAB>...; <s> = sentence start
  autocorrect.txt  English spellings and Avro's spelling of them (from Avro's autocorrect.js, MPL-2.0)
  [eval sample]    held-out sentences for the evaluation in :core tests
"""
import collections
import gzip
import json
import math
import os
import re
import struct
import sys
import unicodedata

OUT = "app/src/main/suggest/bn"
MAX_WORDS = 120_000
MAX_PREVIOUS = 12_000
MAX_FOLLOWERS = 12
MIN_PAIR_COUNT = 3
MIN_PREVIOUS_COUNT = 30
WEIGHTS = {"wordfreq": 0.4, "subtitles": 0.35, "wikipedia": 0.25}
SENTENCE_START = "<s>"

# Bangla letters and signs, without digits, currency and other symbols (U+09E6 onwards).
TOKEN = re.compile(r"[ঁ-ৣ‌‍]+")
SENTENCE_SPLIT = re.compile(r"[।!?॥]")
# Citation lines ("সংগ্রহের তারিখ ৩ মে ২০২০", "মূল থেকে আর্কাইভকৃত") aren't sentences anyone types.
CITATION = re.compile(r"আর্কাইভ|সংগ্রহের তারিখ|মূল থেকে|আইএসবিএন|ISBN|https?:|www\.|[A-Za-z]{3,}")
TEMPLATE_DIGITS = re.compile(r"[০-৯0-9]+")
MAX_PER_TEMPLATE = 3


def normalise(word):
    """The same as PhoneticKeys.normalise in Kotlin."""
    w = unicodedata.normalize("NFC", word)
    w = w.replace("ড়", "ড়").replace("ঢ়", "ঢ়").replace("য়", "য়")
    w = w.replace("ত্‍", "ৎ").replace("‍", "").replace("‌", "")
    return w


class Keys:
    """The same as PhoneticKeys.ofWord in Kotlin."""

    def __init__(self, path):
        table = json.load(open(path, encoding="utf-8"))
        self.letters = {normalise(k): v for k, v in table["letters"].items()}
        self.longest = max(map(len, self.letters))

    def of_word(self, word):
        out = []
        i = 0
        while i < len(word):
            for n in range(min(self.longest, len(word) - i), 0, -1):
                key = self.letters.get(word[i:i + n])
                if key is not None:
                    out.append(key)
                    i += n
                    break
            else:
                return None
        return "".join(out)


def read_msgpack(data):
    """Just enough MessagePack for wordfreq's files: arrays, maps, strings, integers."""
    pos = 0

    def read():
        nonlocal pos
        b = data[pos]
        pos += 1
        if b <= 0x7f:
            return b
        if 0x80 <= b <= 0x8f:
            return {read(): read() for _ in range(b & 0x0f)}
        if 0x90 <= b <= 0x9f:
            return [read() for _ in range(b & 0x0f)]
        if 0xa0 <= b <= 0xbf:
            n = b & 0x1f
        elif b in (0xd9, 0xda, 0xdb):
            size = {0xd9: 1, 0xda: 2, 0xdb: 4}[b]
            n = int.from_bytes(data[pos:pos + size], "big")
            pos += size
        elif b in (0xdc, 0xdd):
            size = 2 if b == 0xdc else 4
            n = int.from_bytes(data[pos:pos + size], "big")
            pos += size
            return [read() for _ in range(n)]
        elif b in (0xde, 0xdf):
            size = 2 if b == 0xde else 4
            n = int.from_bytes(data[pos:pos + size], "big")
            pos += size
            return {read(): read() for _ in range(n)}
        elif b in (0xcc, 0xcd, 0xce):
            size = {0xcc: 1, 0xcd: 2, 0xce: 4}[b]
            v = int.from_bytes(data[pos:pos + size], "big")
            pos += size
            return v
        elif b == 0xc0:
            return None
        elif b == 0xcb:
            v = struct.unpack(">d", data[pos:pos + 8])[0]
            pos += 8
            return v
        else:
            raise ValueError(f"MessagePack type 0x{b:02x} not handled")
        s = data[pos:pos + n].decode("utf-8")
        pos += n
        return s

    return read()


def is_word(w):
    # A word starts with a vowel or consonant, not a vowel sign or virama (wordfreq has a few such
    # fragments, like া on its own).
    return bool(w) and TOKEN.fullmatch(w) is not None and ("\u0985" <= w[0] <= "\u09b9" or w[0] in "\u09dc\u09dd\u09df")


# Evaluation sentences: Bangla, spaces and common punctuation only.
BANGLA_ONLY = re.compile(r"[\u0981-\u09e3\u09e6-\u09ef\s।,;:!?'\"‘’“”()\-–—.]+")


def main():
    wordfreq_path, subtitles_path, wiki_dir, *rest = sys.argv[1:]
    keys = Keys(os.path.join(OUT, "keys.json"))

    # wordfreq: bucket i holds words used 10^(-i/100) of the time.
    wordfreq = collections.Counter()
    buckets = read_msgpack(gzip.open(wordfreq_path).read())
    assert buckets[0].get("format") == "cB", buckets[0]
    for i, bucket in enumerate(buckets[1:]):
        for w in bucket:
            w = normalise(w)
            if is_word(w):
                wordfreq[w] += 10 ** (-i / 100)

    subtitles = collections.Counter()
    for line in open(subtitles_path, encoding="utf-8"):
        parts = line.split()
        if len(parts) == 2:
            w = normalise(parts[0])
            if is_word(w):
                subtitles[w] += int(parts[1])

    wikipedia = collections.Counter()
    bigrams = collections.Counter()
    templates = collections.Counter()
    skipped = 0
    with open(os.path.join(wiki_dir, "train.txt"), encoding="utf-8") as f:
        for line in f:
            template = hash(TEMPLATE_DIGITS.sub("0", line))
            templates[template] += 1
            if CITATION.search(line) or templates[template] > MAX_PER_TEMPLATE:
                skipped += 1
                continue
            for sentence in SENTENCE_SPLIT.split(line):
                previous = SENTENCE_START
                wikipedia[SENTENCE_START] += 1
                # Tokens in order; anything between words other than spaces breaks a pair.
                for piece in re.split(r"(\s+)", sentence.strip()):
                    if not piece or piece.isspace():
                        continue
                    word = normalise(piece.strip(",;:\"'()[]{}‘’“”-–—"))
                    if not is_word(word):
                        previous = None
                        continue
                    wikipedia[word] += 1
                    if previous is not None:
                        bigrams[previous, word] += 1
                    previous = word
    print(f"wikipedia: skipped {skipped} citation or repeated-template lines")

    totals = {
        "wordfreq": sum(wordfreq.values()),
        "subtitles": sum(subtitles.values()),
        "wikipedia": sum(c for w, c in wikipedia.items() if w != SENTENCE_START),
    }
    candidates = set(wordfreq) | {w for w, c in subtitles.items() if c >= 3} | {w for w, c in wikipedia.items() if c >= 5 and w != SENTENCE_START}
    scored = []
    for w in candidates:
        key = keys.of_word(w)
        if not key or len(w) > 30:
            continue
        p = (WEIGHTS["wordfreq"] * wordfreq[w] / totals["wordfreq"]
             + WEIGHTS["subtitles"] * subtitles[w] / totals["subtitles"]
             + WEIGHTS["wikipedia"] * wikipedia[w] / totals["wikipedia"])
        scored.append((p, w, key))
    scored.sort(reverse=True)
    scored = scored[:MAX_WORDS]
    lexicon = {w for _, w, _ in scored}
    print(f"{len(candidates)} candidate words, kept {len(scored)}")

    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "words.txt"), "w", encoding="utf-8") as out:
        out.write("# Bangla words: wordfreq, OpenSubtitles 2018 (FrequencyWords) and Bangla Wikipedia, CC BY-SA 4.0. key<TAB>word<TAB>cost\n")
        for p, w, key in sorted(scored, key=lambda s: (s[2], -s[0], s[1])):
            out.write(f"{key}\t{w}\t{max(0, min(127, round(-10 * math.log10(p))))}\n")

    followers = collections.defaultdict(list)
    for (p, w), c in bigrams.items():
        if c >= MIN_PAIR_COUNT and w in lexicon and (p == SENTENCE_START or p in lexicon):
            followers[p].append((c, w))
    previous_words = sorted((p for p in followers if wikipedia[p] >= MIN_PREVIOUS_COUNT), key=lambda p: -wikipedia[p])[:MAX_PREVIOUS]
    pairs = 0
    with open(os.path.join(OUT, "next.txt"), "w", encoding="utf-8") as out:
        out.write("# Next words, counted in Bangla Wikipedia (CC BY-SA 4.0). previous<TAB>next cost...\n")
        for p in previous_words:
            top = sorted(followers[p], key=lambda cw: (-cw[0], cw[1]))[:MAX_FOLLOWERS]
            pairs += len(top)
            out.write(p + "\t" + "\t".join(f"{w} {min(127, round(-10 * math.log10(c / wikipedia[p])))}" for c, w in top) + "\n")
    print(f"{len(previous_words)} previous words, {pairs} pairs")

    # Avro's list of English words typed in English spelling (account -> oZakaunT), MPL-2.0.
    avro = json.load(open("core/src/test/resources/avro-port/dictionary/avro/index.json", encoding="utf-8"))
    entries = {k.lower(): v for k, v in avro["autocorrect"].items() if k != v and k.isalpha() and k.isascii()}
    with open(os.path.join(OUT, "autocorrect.txt"), "w", encoding="utf-8") as out:
        out.write("# From Avro Phonetic's autocorrect.js (ibus-avro, (c) OmicronLab), MPL-2.0; see LICENSE-MPL-2.0.txt. typed<TAB>Avro spelling\n")
        for k in sorted(entries):
            out.write(f"{k}\t{entries[k]}\n")
    print(f"{len(entries)} autocorrect entries")

    if rest:
        kept = 0
        with open(os.path.join(wiki_dir, "heldout.txt"), encoding="utf-8") as f, open(rest[0], "w", encoding="utf-8") as out:
            out.write("# Held-out Bangla Wikipedia sentences (CC BY-SA 4.0), for the evaluation only.\n")
            for i, line in enumerate(f):
                if i % 25 or kept >= 2000 or CITATION.search(line) or re.search(r"[0-9০-৯]", line) or not BANGLA_ONLY.fullmatch(line.strip()):
                    continue
                n = len(TOKEN.findall(line))
                if 5 <= n <= 30:
                    out.write(normalise(line))
                    kept += 1
        print(f"{kept} evaluation sentences")


if __name__ == "__main__":
    main()
