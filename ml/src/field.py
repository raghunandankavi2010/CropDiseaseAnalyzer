"""Builds the two v2 training additions.

- data/cache/field_{train,val,test}_*.npy: PlantDoc tomato photos (real fields, phones, clutter). PlantDoc's
  own train/test lists share near-duplicates, so both are pooled, grouped by an 8x8 average hash and re-split
  by that hash: copies of one photo always land in the same split. field_test is never used for a decision.
- data/cache/train_dirty_x.npy: every PlantVillage training image with one random field corruption, so the
  model learns blur, glare, shadow, JPEG damage and soil backgrounds instead of only meeting them at test time.
"""
import hashlib
import json
import numpy as np
from PIL import Image
from config import CACHE_DIR, CLASSES, IMG_SIZE, PLANTDOC, PLANTDOC_DIR, SEED
from corrupt import KINDS, corrupt
from data import load


def to_input(img: Image.Image) -> np.ndarray:
    """Same as the app: centre square crop, then resize."""
    img = img.convert("RGB")
    s = min(img.size)
    l, t = (img.width - s) // 2, (img.height - s) // 2
    return np.asarray(img.crop((l, t, l + s, t + s)).resize((IMG_SIZE, IMG_SIZE), Image.BILINEAR), np.uint8)


def ahash(img: Image.Image) -> int:
    g = np.asarray(img.convert("L").resize((8, 8), Image.BILINEAR), np.float32)
    return int("".join("1" if v else "0" for v in (g > g.mean()).ravel()), 2)


def split_of_hash(h: int) -> str:
    r = int(hashlib.sha1(str(h).encode()).hexdigest(), 16) % 100
    return "train" if r < 55 else "val" if r < 70 else "test"


def build_field() -> None:
    if (CACHE_DIR / "field_test_y.npy").exists():
        print("field cache exists")
        return
    buckets = {s: ([], []) for s in ("train", "val", "test")}
    seen, skipped = set(), 0
    for folder, cls in PLANTDOC.items():
        for f in sorted(p for part in ("train", "test") for p in (PLANTDOC_DIR / part / folder).glob("*")):
            try:
                img = Image.open(f)
                img.load()
            except Exception:  # a few PlantDoc files are broken or not images
                skipped += 1
                continue
            h = ahash(img)
            if (h, cls) in seen:
                continue
            seen.add((h, cls))
            xs, ys = buckets[split_of_hash(h)]
            xs.append(to_input(img))
            ys.append(CLASSES.index(cls))
    counts = {}
    for s, (xs, ys) in buckets.items():
        np.save(CACHE_DIR / f"field_{s}_x.npy", np.stack(xs))
        np.save(CACHE_DIR / f"field_{s}_y.npy", np.array(ys, np.int32))
        counts[s] = {c: int((np.array(ys) == k).sum()) for k, c in enumerate(CLASSES) if (np.array(ys) == k).any()}
    (CACHE_DIR / "field.json").write_text(json.dumps({"counts": counts, "skipped": skipped, "unique": len(seen)}, indent=2))
    print(json.dumps(counts, indent=1), "skipped", skipped, "unique", len(seen))


def build_dirty_train() -> None:
    out = CACHE_DIR / "train_dirty_x.npy"
    if out.exists():
        print("dirty train exists")
        return
    x, _ = load("train")
    rng = np.random.default_rng(SEED + 3)
    dirty = np.lib.format.open_memmap(out, mode="w+", dtype=np.uint8, shape=x.shape)
    for i in range(len(x)):
        dirty[i] = np.asarray(corrupt(Image.fromarray(np.asarray(x[i])), KINDS[rng.integers(len(KINDS))], rng))
        if i % 2000 == 0:
            print("corrupted", i, "/", len(x))
    dirty.flush()


if __name__ == "__main__":
    build_field()
    build_dirty_train()
