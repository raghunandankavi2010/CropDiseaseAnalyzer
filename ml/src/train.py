"""Fine-tunes MobileNetV3-Large (ImageNet) on tomato diseases + unknown. CPU-friendly, two stages.

Stage 1 trains only the new head with the backbone frozen; stage 2 unfreezes the last blocks at a low
learning rate. The model outputs logits; softmax + temperature happen on the phone.
"""
import argparse
import json
import math
import time
import numpy as np
import tensorflow as tf
import keras
from config import BATCH, CACHE_DIR, CLASSES, IMG_SIZE, MODEL_DIR, SEED
from data import load

tf.config.threading.set_intra_op_parallelism_threads(6)  # leave cores for the desktop
tf.config.threading.set_inter_op_parallelism_threads(2)
keras.utils.set_random_seed(SEED)


class Batches(keras.utils.PyDataset):
    """Batches straight from the memory-mapped uint8 cache; reshuffled every epoch."""

    def __init__(self, x, y, shuffle: bool, **kw):
        super().__init__(**kw)
        self.x, self.y, self.shuffle = x, y, shuffle
        self.order = np.arange(len(y))
        self.rng = np.random.default_rng(SEED)
        self.on_epoch_end()

    def __len__(self):
        return math.ceil(len(self.y) / BATCH)

    def __getitem__(self, i):
        idx = np.sort(self.order[i * BATCH:(i + 1) * BATCH])  # sorted: faster reads from the mmap
        return np.asarray(self.x[idx], np.float32), self.y[idx]

    def on_epoch_end(self):
        if self.shuffle:
            self.rng.shuffle(self.order)



class MixedBatches(Batches):
    """v2 training stream: each PlantVillage image is the clean or the corrupted copy (50/50, redrawn every
    epoch), plus the PlantDoc field photos repeated FIELD_REPEAT times. Field rows are stored after PV rows."""

    def __init__(self, x, x_dirty, y, fx, fy, **kw):
        self.n_pv, self.x_dirty, self.fx = len(y), x_dirty, fx
        rows = np.concatenate([np.arange(len(y)), np.tile(len(y) + np.arange(len(fy)), FIELD_REPEAT)])
        super().__init__(x, np.concatenate([y, fy]), shuffle=True, **kw)
        self.order = rows
        self.on_epoch_end()

    def __len__(self):
        return math.ceil(len(self.order) / BATCH)

    def __getitem__(self, i):
        idx = np.sort(self.order[i * BATCH:(i + 1) * BATCH])
        pv, field = idx[idx < self.n_pv], idx[idx >= self.n_pv] - self.n_pv
        dirty = self.rng.random(len(pv)) < 0.5
        parts = [np.asarray(self.x[pv[~dirty]]), np.asarray(self.x_dirty[pv[dirty]]), self.fx[field]]
        ys = [self.y[pv[~dirty]], self.y[pv[dirty]], self.y[self.n_pv + field]]
        return np.concatenate(parts).astype(np.float32), np.concatenate(ys)


FIELD_REPEAT = 6  # 432 field photos x6 ~ 15% of an epoch next to 15.6k PlantVillage images

def build_inference_model() -> keras.Model:
    """Backbone + head, no augmentation: this is what gets exported to the phone."""
    base = keras.applications.MobileNetV3Large(
        input_shape=(IMG_SIZE, IMG_SIZE, 3), include_top=False, weights="imagenet",
        include_preprocessing=True, pooling="avg",  # takes raw 0..255 pixels, rescales inside
    )
    inp = keras.Input((IMG_SIZE, IMG_SIZE, 3), name="image")
    x = base(inp)
    x = keras.layers.Dropout(0.25)(x)
    out = keras.layers.Dense(len(CLASSES), name="logits")(x)
    return keras.Model(inp, out, name="leaf_classifier")


def augmentation() -> keras.Sequential:
    layers = [
        keras.layers.RandomFlip("horizontal_and_vertical"),
        keras.layers.RandomRotation(0.15),
        keras.layers.RandomZoom((-0.15, 0.2)),
        keras.layers.RandomTranslation(0.1, 0.1),
        keras.layers.RandomBrightness(0.25, value_range=(0, 255)),
        keras.layers.RandomContrast(0.25),
    ]
    if hasattr(keras.layers, "RandomGaussianBlur"):  # field photos are often soft
        layers.append(keras.layers.RandomGaussianBlur(factor=0.5, value_range=(0, 255)))
    return keras.Sequential(layers, name="augment")


def class_weights(y: np.ndarray) -> dict:
    counts = np.bincount(y, minlength=len(CLASSES)).astype(np.float64)
    w = np.sqrt(counts.sum() / (len(CLASSES) * np.maximum(counts, 1)))  # sqrt: help rare classes without wrecking common ones
    return {i: float(v) for i, v in enumerate(w)}


def main(head_epochs: int, ft_epochs: int, unfreeze: int, limit: int | None, init: str | None):
    xtr, ytr = load("train")
    xdirty = np.load(CACHE_DIR / "train_dirty_x.npy", mmap_mode="r")
    ftx, fty = np.load(CACHE_DIR / "field_train_x.npy"), np.load(CACHE_DIR / "field_train_y.npy")
    if limit:
        xtr, ytr = xtr[:limit], ytr[:limit]
    train = MixedBatches(xtr, xdirty, ytr, ftx, fty, workers=2, use_multiprocessing=False)
    # Early stopping watches what the phone will meet: field + corrupted photos, plus some clean ones.
    xva, yva = load("val")
    parts = [(np.asarray(xva[:800]), yva[:800]),
             (np.load(CACHE_DIR / "dirtyval_x.npy"), np.load(CACHE_DIR / "dirtyval_y.npy")),
             (np.load(CACHE_DIR / "field_val_x.npy"), np.load(CACHE_DIR / "field_val_y.npy"))]
    val = Batches(np.concatenate([p[0] for p in parts]), np.concatenate([p[1] for p in parts]), shuffle=False)
    yall = train.y[train.order]

    core = keras.models.load_model(init) if init else build_inference_model()
    inp = keras.Input((IMG_SIZE, IMG_SIZE, 3))
    model = keras.Model(inp, core(augmentation()(inp)))
    loss = keras.losses.SparseCategoricalCrossentropy(from_logits=True)
    backbone = core.layers[1]
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    history = {}

    t0 = time.time()
    if head_epochs:
        backbone.trainable = False
        model.compile(keras.optimizers.Adam(1e-3), loss, metrics=["accuracy"])
        h1 = model.fit(train, validation_data=val, epochs=head_epochs, class_weight=class_weights(yall), verbose=2)
        history["head"] = h1.history

    backbone.trainable = True
    for layer in backbone.layers[:-unfreeze]:
        layer.trainable = False
    for layer in backbone.layers:  # BatchNorm stays in inference mode: small batches on CPU would wreck its statistics
        if isinstance(layer, keras.layers.BatchNormalization):
            layer.trainable = False
    model.compile(keras.optimizers.Adam(1e-4), loss, metrics=["accuracy"])
    h2 = model.fit(
        train, validation_data=val, epochs=ft_epochs, class_weight=class_weights(yall), verbose=2,
        callbacks=[keras.callbacks.EarlyStopping("val_loss", patience=2, restore_best_weights=True)],
    )
    history["finetune"] = h2.history
    history["minutes"] = (time.time() - t0) / 60

    core.save(MODEL_DIR / "leaf_classifier.keras")
    (MODEL_DIR / "history.json").write_text(json.dumps(history, indent=2, default=float))
    print(f"saved {MODEL_DIR / 'leaf_classifier.keras'} after {history['minutes']:.1f} min")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--head-epochs", type=int, default=3)
    ap.add_argument("--ft-epochs", type=int, default=4)
    ap.add_argument("--unfreeze", type=int, default=40, help="last N backbone layers to fine-tune")
    ap.add_argument("--limit", type=int, default=None, help="train on the first N images (smoke test)")
    ap.add_argument("--init", default=None, help="start from this .keras model (v2 warm-starts from v1)")
    a = ap.parse_args()
    main(a.head_epochs, a.ft_epochs, a.unfreeze, a.limit, a.init)
