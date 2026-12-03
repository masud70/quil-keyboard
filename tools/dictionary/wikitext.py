"""Extracts sentences from a Wikipedia CirrusSearch dump, for word statistics (Phase 4).

    python3 tools/dictionary/wikitext.py <dump.json.bz2>... <out-dir>

Dumps: https://dumps.wikimedia.org/other/cirrus_search_index/ (<wiki>_content). Their "text"
field is the article's plain text. Writes <out-dir>/train.txt and <out-dir>/heldout.txt, one
sentence per line. Articles whose page ID is a multiple of 50 are held out: they are never
counted, and the suggestion evaluation types them.

Wikipedia text is CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/).
"""
import bz2
import json
import os
import re
import sys

HELD_OUT_EVERY = 50

# A sentence ends at . ! ? or the danda, before a space and a capital, digit, quote or Bangla
# letter. Abbreviations (Mr. Smith) split wrongly sometimes; that only adds a few false
# sentence starts.
SENTENCE_END = re.compile(r"(?<=[.!?।])\s+(?=[\"'“‘(]?[A-Z0-9ঀ-৿])")


def sentences(text):
    for paragraph in text.split("\n"):
        for s in SENTENCE_END.split(paragraph):
            s = s.strip()
            if len(s) >= 12:
                yield s


def main():
    *dumps, out = sys.argv[1:]
    os.makedirs(out, exist_ok=True)
    counts = {"train": 0, "heldout": 0}
    with open(os.path.join(out, "train.txt"), "w", encoding="utf-8") as train, \
         open(os.path.join(out, "heldout.txt"), "w", encoding="utf-8") as heldout:
        for dump in dumps:
            with bz2.open(dump, "rt", encoding="utf-8") as f:
                for line in f:
                    if not line.startswith('{"page_id"'):
                        continue  # The index lines between documents.
                    doc = json.loads(line)
                    if doc.get("namespace") != 0 or doc.get("page_type") == "redirect" or not doc.get("text"):
                        continue
                    held = doc["page_id"] % HELD_OUT_EVERY == 0
                    target = heldout if held else train
                    for s in sentences(doc["text"]):
                        target.write(s + "\n")
                        counts["heldout" if held else "train"] += 1
    print(counts)


if __name__ == "__main__":
    main()
