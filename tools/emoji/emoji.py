"""Builds the emoji list for the emoji panel (FR-04): app/src/main/assets/emoji/emoji.txt.

    python3 tools/emoji/emoji.py <emoji-test.txt>

emoji-test.txt is Unicode's list of emoji (https://unicode.org/Public/emoji/16.0/emoji-test.txt,
Unicode License v3). Only fully-qualified emoji are kept, in Unicode's order. Each line of the
output is one emoji followed by its skin-tone variants, separated by spaces; `= Name icon` lines
start a category, with the emoji its tab shows. The keyboard hides emoji the phone's font can't
draw, so older phones simply show fewer.
"""
import os
import shutil
import sys

OUT = "app/src/main/assets/emoji"
TONES = {chr(c) for c in range(0x1F3FB, 0x1F400)}
ICONS = {
    "Smileys & Emotion": "😀",
    "People & Body": "👋",
    "Animals & Nature": "🐻",
    "Food & Drink": "🍔",
    "Travel & Places": "🚗",
    "Activities": "⚽",
    "Objects": "💡",
    "Symbols": "🔣",
    "Flags": "🏁",
}


def main():
    source = sys.argv[1]
    groups = []  # (name, [[base, variants...]])
    index = {}   # base emoji -> its entry
    group = None
    skipped = 0
    for line in open(source, encoding="utf-8"):
        if line.startswith("# group: "):
            name = line[len("# group: "):].strip()
            group = None if name == "Component" else (name, [])
            if group:
                groups.append(group)
            continue
        if group is None or line.startswith("#") or "; fully-qualified" not in line:
            continue
        emoji = "".join(chr(int(cp, 16)) for cp in line.split(";")[0].split())
        tones = [c for c in emoji if c in TONES]
        if not tones:
            entry = [emoji]
            group[1].append(entry)
            index[emoji] = entry
            continue
        if len(tones) > 1:
            skipped += 1  # Two people with different tones: too many to offer.
            continue
        base = emoji.replace(tones[0], "")
        entry = index.get(base) or index.get(base[0] + "️" + base[1:])
        if entry is None:
            skipped += 1
            continue
        entry.append(emoji)
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "emoji.txt"), "w", encoding="utf-8") as out:
        out.write("# Emoji from Unicode emoji-test.txt 16.0 (Unicode License v3, see LICENSE-Unicode.txt).\n")
        out.write("# '= Category icon' starts a category; each line is an emoji and its skin-tone variants.\n")
        for name, entries in groups:
            out.write(f"= {name} {ICONS[name]}\n")
            for entry in entries:
                out.write(" ".join(entry) + "\n")
    shutil.copy(os.path.join(os.path.dirname(source), "unicode-license.txt"), os.path.join(OUT, "LICENSE-Unicode.txt"))
    total = sum(len(e) for _, es in groups for e in es)
    print(f"{sum(len(es) for _, es in groups)} emoji ({total} with skin tones) in {len(groups)} categories; {skipped} two-tone sequences left out")


if __name__ == "__main__":
    main()
