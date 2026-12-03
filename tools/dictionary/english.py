"""Builds the English suggestion data in app/src/main/suggest/en/ (Phase 4, FR-30 to FR-32).

    python3 tools/dictionary/english.py <en_wordlist.combined.gz> <wikitext-dir> [<eval-sample-out>]

Inputs:
  en_wordlist.combined.gz  AOSP LatinIME dictionaries/ (Apache-2.0), the words and how common
                           they are, plus its list of common misspellings ("shortcut" whitelist).
  <wikitext-dir>/train.txt Simple English Wikipedia sentences from wikitext.py (CC BY-SA 4.0),
                           counted for which word follows which.

Writes:
  words.txt        word<TAB>cost[<TAB>h]; cost = -10 log10 P(word); h = known but never offered
  next.txt         previous<TAB>next cost<TAB>...; cost = -10 log10 P(next | previous); <s> = sentence start
  corrections.txt  misspelling<TAB>fix
  [eval sample]    every 25th held-out sentence, for the suggestion evaluation in :core tests
"""
import collections
import gzip
import math
import os
import re
import sys

OUT = "app/src/main/suggest/en"
# Most common previous words kept, and followers kept for each.
MAX_PREVIOUS = 12000
MAX_FOLLOWERS = 12
MIN_PAIR_COUNT = 3
MIN_PREVIOUS_COUNT = 30
HIDDEN_FLAGS = {"offensive"}
TOKEN = re.compile(r"[A-Za-zÀ-ÖØ-öø-ÿ]+(?:'[A-Za-z]+)*")
SENTENCE_START = "<s>"
# Citations ("Retrieved 4 May 2020", "Archived from the original") aren't sentences anyone types.
CITATION = re.compile(r"\b(?:Retrieved|Archived|ISBN|doi|https?|www)\b|\d{4}-\d{2}-\d{2}")
# Stub articles repeat one sentence with different names ("X is a commune in Y, France"); a
# template is the sentence with capitalised words and numbers blanked, counted at most this often.
MAX_PER_TEMPLATE = 3
TEMPLATE = re.compile(r"\b(?:[A-Z][\w'-]*|\d[\d,.]*)")


def read_aosp(path):
    words = {}  # spelling -> (f, hidden)
    corrections = {}
    last = None
    with gzip.open(path, "rt", encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if line.startswith(" word="):
                fields = dict(kv.split("=", 1) for kv in line.strip().split(","))
                last = fields["word"]
                if fields.get("not_a_word") == "true":
                    continue
                flags = set(filter(None, fields.get("flags", "").split("|")))
                hidden = bool(flags & HIDDEN_FLAGS)
                words[last] = (int(fields["f"]), hidden)
            elif line.startswith("  shortcut=") and last is not None:
                fields = dict(kv.split("=", 1) for kv in line.strip().split(","))
                if fields.get("f") == "whitelist":
                    corrections[last.lower()] = fields["shortcut"]
    return words, corrections


def tokens(sentence):
    return TOKEN.findall(sentence.replace("’", "'"))


def main():
    aosp_path, wiki_dir, *rest = sys.argv[1:]
    words, corrections = read_aosp(aosp_path)
    by_key = collections.defaultdict(list)
    for w in words:
        by_key[w.lower()].append(w)

    def spelling(token):
        if token in words:
            return token
        options = by_key.get(token.lower())
        if not options:
            return None
        return max(options, key=lambda w: words[w][0])

    unigrams = collections.Counter()
    bigrams = collections.Counter()
    templates = collections.Counter()
    skipped = 0
    with open(os.path.join(wiki_dir, "train.txt"), encoding="utf-8") as f:
        for sentence in f:
            template = hash(TEMPLATE.sub("X", sentence))
            templates[template] += 1
            if CITATION.search(sentence) or templates[template] > MAX_PER_TEMPLATE:
                skipped += 1
                continue
            previous = SENTENCE_START
            unigrams[previous] += 1
            for t in tokens(sentence):
                w = spelling(t)
                if w is None:
                    previous = None  # A gap: don't pair across an unknown word.
                    continue
                unigrams[w] += 1
                if previous is not None:
                    bigrams[previous, w] += 1
                previous = w

    print(f"skipped {skipped} citation or repeated-template sentences")

    # AOSP's f is a log-scale frequency (0-255). Map it to a cost by fitting it against the
    # Wikipedia counts of words common enough in both to measure.
    total = sum(c for w, c in unigrams.items() if w != SENTENCE_START)
    pairs = [(words[w][0], -10 * math.log10(c / total)) for w, c in unigrams.items()
             if w != SENTENCE_START and c >= 20 and words[w][0] >= 30]
    n = len(pairs)
    mx = sum(p[0] for p in pairs) / n
    my = sum(p[1] for p in pairs) / n
    slope = sum((x - mx) * (y - my) for x, y in pairs) / sum((x - mx) ** 2 for x, _ in pairs)
    intercept = my - slope * mx
    print(f"cost = {intercept:.1f} + {slope:.3f} f, from {n} words")

    def cost(f):
        return max(0, min(127, round(intercept + slope * f)))

    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "words.txt"), "w", encoding="utf-8") as out:
        out.write("# English words: AOSP LatinIME word list (Apache-2.0). word<TAB>cost[<TAB>h]\n")
        # Sorted as the keyboard keeps them (lower case, then cost), so loading needn't sort.
        for w in sorted(words, key=lambda w: (w.lower(), cost(words[w][0]))):
            f, hidden = words[w]
            out.write(f"{w}\t{cost(f)}" + ("\th" if hidden else "") + "\n")

    followers = collections.defaultdict(list)
    for (p, w), c in bigrams.items():
        if c >= MIN_PAIR_COUNT:
            followers[p].append((c, w))
    previous_words = sorted((p for p in followers if unigrams[p] >= MIN_PREVIOUS_COUNT), key=lambda p: -unigrams[p])[:MAX_PREVIOUS]
    pair_count = 0
    with open(os.path.join(OUT, "next.txt"), "w", encoding="utf-8") as out:
        out.write("# Next words, counted in Simple English Wikipedia (CC BY-SA 4.0). previous<TAB>next cost...\n")
        for p in previous_words:
            top = sorted(followers[p], key=lambda cw: (-cw[0], cw[1]))[:MAX_FOLLOWERS]
            cells = [f"{w} {min(127, round(-10 * math.log10(c / unigrams[p])))}" for c, w in top]
            pair_count += len(cells)
            out.write(p + "\t" + "\t".join(cells) + "\n")
    print(f"{len(words)} words, {len(previous_words)} previous words, {pair_count} pairs")

    with open(os.path.join(OUT, "corrections.txt"), "w", encoding="utf-8") as out:
        out.write("# Common misspellings: AOSP LatinIME whitelist (Apache-2.0). misspelling<TAB>fix\n")
        for typo in sorted(corrections):
            out.write(f"{typo}\t{corrections[typo]}\n")
    print(f"{len(corrections)} corrections")

    if rest:
        with open(os.path.join(wiki_dir, "heldout.txt"), encoding="utf-8") as f, \
             open(rest[0], "w", encoding="utf-8") as out:
            out.write("# Held-out Simple English Wikipedia sentences (CC BY-SA 4.0), for the evaluation only.\n")
            kept = 0
            for i, s in enumerate(f):
                if i % 25 == 0 and kept < 2000 and 5 <= len(tokens(s)) <= 40 and not CITATION.search(s):
                    out.write(s)
                    kept += 1
        print(f"{kept} evaluation sentences")


if __name__ == "__main__":
    main()
