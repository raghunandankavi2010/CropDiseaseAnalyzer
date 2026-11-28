"""Builds the dirty sets from the clean splits.

- eval/golden/: the frozen golden test set (from the test split). Never used for any decision.
- data/cache/dirtyval_*.npy: the same corruptions on validation images, used to pick the threshold.
"""
import csv
import numpy as np
from PIL import Image
from config import CACHE_DIR, CLASSES, GOLDEN_DIR, SEED
from corrupt import KINDS, corrupt
from data import load

PER_CLASS = 25


def _make(split: str, seed: int, per_class: int):
    x, y = load(split)
    rng = np.random.default_rng(seed)
    picked = []
    for c in range(len(CLASSES)):
        idx = np.flatnonzero(y == c)
        picked += list(rng.choice(idx, size=min(per_class, len(idx)), replace=False))
    images, labels, kinds = [], [], []
    for n, i in enumerate(picked):
        kind = KINDS[n % len(KINDS)]
        images.append(np.asarray(corrupt(Image.fromarray(np.asarray(x[i])), kind, rng)))
        labels.append(int(y[i]))
        kinds.append(kind)
    return np.stack(images), np.array(labels, np.int32), kinds


def build() -> None:
    if (GOLDEN_DIR / "golden.csv").exists():
        print("golden set exists (frozen):", GOLDEN_DIR)
    else:
        imgs, labels, kinds = _make("test", SEED + 1, PER_CLASS)
        (GOLDEN_DIR / "images").mkdir(parents=True, exist_ok=True)
        with open(GOLDEN_DIR / "golden.csv", "w", newline="") as f:
            w = csv.writer(f)
            w.writerow(["path", "label", "corruption", "source"])
            for n, (img, lab, kind) in enumerate(zip(imgs, labels, kinds)):
                path = f"images/{n:04d}_{CLASSES[lab]}_{kind}.jpg"
                Image.fromarray(img).save(GOLDEN_DIR / path, quality=92)
                w.writerow([path, CLASSES[lab], kind, "plantvillage-test+synthetic-corruption"])
        print("golden set:", len(labels), "images")
    if not (CACHE_DIR / "dirtyval_y.npy").exists():
        imgs, labels, _ = _make("val", SEED + 2, 60)
        np.save(CACHE_DIR / "dirtyval_x.npy", imgs)
        np.save(CACHE_DIR / "dirtyval_y.npy", labels)
        print("dirty val:", len(labels), "images")


def load_golden():
    rows = list(csv.DictReader(open(GOLDEN_DIR / "golden.csv")))
    x = np.stack([np.asarray(Image.open(GOLDEN_DIR / r["path"]).convert("RGB")) for r in rows])
    y = np.array([CLASSES.index(r["label"]) for r in rows], np.int32)
    return x, y, [r["corruption"] for r in rows]


if __name__ == "__main__":
    build()
