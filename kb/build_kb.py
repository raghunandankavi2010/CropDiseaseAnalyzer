"""Builds kb.json (every card in every language) for the app and for /v1/manifest.

    python3 kb/build_kb.py            # writes kb/kb.json and android/core/data/src/main/assets/kb.json

A translation inherits anything it doesn't override (chemical product + dose stay as on the label).
Fails loudly if a translation is missing a card or a dose number differs, so the KB can't drift.
"""
import json
import re
import sys
from datetime import date
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import cards_en, cards_hi, cards_kn  # noqa: E402

VERSION = f"{date.today():%Y.%m.%d}-1"
CROP = "tomato"


def numbers(text: str) -> set[str]:
    return set(re.findall(r"\d+(?:\.\d+)?", text))


def build() -> dict:
    cards = []
    for class_id, en in cards_en.CARDS.items():
        base = dict(
            classId=class_id, crop=CROP, lang="en", title=en["title"], summary=en["summary"],
            symptoms=en["symptoms"], cultural=en["cultural"], organic=en["organic"], chemical=en["chemical"],
            safety=en["safety"], sourceTitle=cards_en.SOURCE_TITLE, sourceUrl=cards_en.SOURCE_URL,
            checkedOn=cards_en.CHECKED_ON, reviewed=False,
        )
        cards.append(base)
        for lang, mod in (("kn", cards_kn), ("hi", cards_hi)):
            t = mod.CARDS.get(class_id)
            if t is None:
                sys.exit(f"{lang}: missing card {class_id}")
            safety = t.get("safety") or (mod.SPRAY_SAFETY if en["safety"] is cards_en.SPRAY_SAFETY else None)
            if safety is None:
                sys.exit(f"{lang}: {class_id} needs its own safety text")
            chemical = [dict(c, interval=mod.NOTES.get(c["interval"], c["interval"]), notes=mod.NOTES.get(c["notes"], c["notes"]))
                        for c in en["chemical"]]
            for c in chemical:
                for field in ("interval", "notes"):
                    if c[field] and c[field] == next(x for x in en["chemical"] if x["product"] == c["product"])[field] and c[field] not in mod.NOTES:
                        sys.exit(f"{lang}: untranslated note {c[field]!r}")
            organic = t.get("organic", [])
            if numbers(" ".join(organic)) != numbers(" ".join(en["organic"])):
                sys.exit(f"{lang}: {class_id} organic numbers differ from English")
            if numbers(" ".join(t["cultural"])) - numbers(" ".join(en["cultural"])):
                sys.exit(f"{lang}: {class_id} cultural text adds a number not in English")
            cards.append(dict(base, lang=lang, title=t["title"], summary=t["summary"], symptoms=t["symptoms"],
                              cultural=t["cultural"], organic=organic, chemical=chemical, safety=safety))
    return {"version": VERSION, "cards": cards}


if __name__ == "__main__":
    kb = build()
    text = json.dumps(kb, ensure_ascii=False, indent=1)
    (HERE / "kb.json").write_text(text)
    asset = HERE.parent / "android/core/data/src/main/assets/kb.json"
    asset.parent.mkdir(parents=True, exist_ok=True)
    asset.write_text(text)
    print(f"kb {kb['version']}: {len(kb['cards'])} cards -> {asset}")
