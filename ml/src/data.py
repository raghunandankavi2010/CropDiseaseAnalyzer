"""Loads PlantVillage from TFDS, keeps tomato + an 'unknown' class, and splits it reproducibly.

Images are resized once to IMG_SIZE and cached as uint8 .npy per split, so training epochs don't
re-decode JPEGs (CPU-only machine).
"""
import json
import numpy as np
import tensorflow as tf
import tensorflow_datasets as tfds
from config import (CACHE_DIR, CLASSES, IMG_SIZE, SEED, SYNTHETIC_UNKNOWN, TFDS_DIR, TOMATO, UNKNOWN,
                    UNKNOWN_EVERY, split_of)


def _synthetic_unknown(n: int, rng: np.random.Generator) -> np.ndarray:
    """Non-leaf scenes: soil, sky, skin-toned blobs, noise and stripes. Cheap negatives for 'unknown'."""
    out = np.zeros((n, IMG_SIZE, IMG_SIZE, 3), np.uint8)
    yy, xx = np.mgrid[0:IMG_SIZE, 0:IMG_SIZE] / IMG_SIZE
    for i in range(n):
        kind = i % 5
        if kind == 0:  # soil
            img = rng.normal([105, 80, 55], 30, (IMG_SIZE, IMG_SIZE, 3))
        elif kind == 1:  # sky gradient
            top, bottom = rng.uniform(150, 255, 3), rng.uniform(80, 200, 3)
            img = top * (1 - yy[..., None]) + bottom * yy[..., None]
        elif kind == 2:  # skin-toned blob on a background (a hand or finger in frame)
            img = np.full((IMG_SIZE, IMG_SIZE, 3), rng.uniform(30, 200, 3))
            mask = ((xx - rng.uniform(.3, .7)) ** 2 + (yy - rng.uniform(.3, .7)) ** 2) < rng.uniform(.04, .12)
            img[mask] = rng.uniform([150, 100, 80], [230, 180, 150])
        elif kind == 3:  # noise
            img = rng.uniform(0, 255, (IMG_SIZE, IMG_SIZE, 3))
        else:  # stripes / fabric / walls
            f = rng.uniform(5, 40)
            img = (np.sin(xx * f + yy * rng.uniform(0, f))[..., None] * 60 + rng.uniform(60, 190, 3))
        out[i] = np.clip(img, 0, 255).astype(np.uint8)
    return out


def build_cache() -> None:
    """One pass over PlantVillage: writes {train,val,test}_{x,y}.npy and classes.json."""
    if (CACHE_DIR / "test_y.npy").exists():
        print("cache exists:", CACHE_DIR)
        return
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    ds, info = tfds.load("plant_village", split="train", data_dir=str(TFDS_DIR), with_info=True, as_supervised=True)
    names = info.features["label"].names
    to_class = {names.index(k): CLASSES.index(v) for k, v in TOMATO.items()}
    unknown_idx = CLASSES.index(UNKNOWN)

    buckets = {s: ([], []) for s in ("train", "val", "test")}
    other_seen = 0
    for i, (img, label) in enumerate(tfds.as_numpy(ds)):
        label = int(label)
        if label in to_class:
            y = to_class[label]
        else:
            other_seen += 1
            if other_seen % UNKNOWN_EVERY:
                continue
            y = unknown_idx
        x = tf.image.resize(img, (IMG_SIZE, IMG_SIZE), antialias=True).numpy().round().astype(np.uint8)
        xs, ys = buckets[split_of(i)]
        xs.append(x)
        ys.append(y)
        if i % 5000 == 0:
            print("read", i)

    rng = np.random.default_rng(SEED)
    synth = _synthetic_unknown(SYNTHETIC_UNKNOWN, rng)
    for j, x in enumerate(synth):
        s = ("train", "train", "train", "train", "val", "test")[j % 6]
        buckets[s][0].append(x)
        buckets[s][1].append(unknown_idx)

    counts = {}
    for s, (xs, ys) in buckets.items():
        np.save(CACHE_DIR / f"{s}_x.npy", np.stack(xs))
        np.save(CACHE_DIR / f"{s}_y.npy", np.array(ys, np.int32))
        counts[s] = {c: int((np.array(ys) == k).sum()) for k, c in enumerate(CLASSES)}
    (CACHE_DIR / "classes.json").write_text(json.dumps({"classes": CLASSES, "counts": counts}, indent=2))
    print(json.dumps(counts, indent=2))


def load(split: str):
    return np.load(CACHE_DIR / f"{split}_x.npy", mmap_mode="r"), np.load(CACHE_DIR / f"{split}_y.npy")


if __name__ == "__main__":
    build_cache()
