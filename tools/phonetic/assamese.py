"""Generates the Assamese phonetic pack from Bangla's Avro rules.

Run from the repo root: python3 tools/phonetic/assamese.py

Assamese is written in the Bengali script, with its own ৰ (ra) where Bangla has র. So the rules
are Avro's (packs/bn/phonetic/avro.json, MPL-2.0) with every র in what they type changed to ৰ;
the file stays MPL-2.0, as the licence requires, and its licence text ships next to it. The
layout is Bangla's: Bengali digits and the dari (।).
"""
import json
import os
import shutil

RA, ASSAMESE_RA = "র", "ৰ"


def assamese(value):
    """Every "replace" in the rules, with র changed to ৰ."""
    if isinstance(value, dict):
        return {k: (v.replace(RA, ASSAMESE_RA) if k == "replace" else assamese(v)) for k, v in value.items()}
    if isinstance(value, list):
        return [assamese(v) for v in value]
    return value


avro = json.load(open("packs/bn/phonetic/avro.json", encoding="utf-8"))
rules = assamese(avro)
rules["id"] = "avro_as"
rules["name"] = "Avro Phonetic for Assamese"
rules["source"] = avro["source"] + " Changed for Assamese by tools/phonetic/assamese.py: র (U+09B0) is typed as ৰ (U+09F0)."
os.makedirs("packs/as/phonetic", exist_ok=True)
with open("packs/as/phonetic/avro_as.json", "w", encoding="utf-8") as f:
    json.dump(rules, f, ensure_ascii=False, indent=1)
    f.write("\n")
shutil.copy("packs/bn/phonetic/LICENSE-MPL-2.0.txt", "packs/as/phonetic/LICENSE-MPL-2.0.txt")

layout = json.load(open("packs/bn/layouts/bn_phonetic.json", encoding="utf-8"))
layout.update({"id": "as_phonetic", "name": "অসমীয়া", "locale": "as"})
# Assamese ৱ (wa), which Avro has no spelling for, is on a long press of w.
for key in layout["sheets"]["letters"]["rows"][0]:
    if isinstance(key, dict) and key.get("value") == "w":
        key["popup"] = key.get("popup", []) + ["\u09F1"]
os.makedirs("packs/as/layouts", exist_ok=True)
with open("packs/as/layouts/as_phonetic.json", "w", encoding="utf-8") as f:
    json.dump(layout, f, ensure_ascii=False, indent=2)
    f.write("\n")

os.makedirs("packs/as/languages", exist_ok=True)
with open("packs/as/languages/as.json", "w", encoding="utf-8") as f:
    json.dump({
        "schemaVersion": 1, "id": "as", "name": "Assamese", "nativeName": "অসমীয়া", "locale": "as",
        "layout": "as_phonetic", "input": "phonetic", "phoneticRules": "avro_as",
    }, f, ensure_ascii=False, indent=2)
    f.write("\n")
if not os.path.exists("packs/as/release.json"):
    with open("packs/as/release.json", "w", encoding="utf-8") as f:
        f.write('{\n  "version": 1,\n  "licence": "MPL-2.0"\n}\n')
print("Wrote the Assamese pack")
