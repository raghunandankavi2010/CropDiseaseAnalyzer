"""Exports the trained Keras model to LiteRT (.tflite) in three flavours:

- model_fp32.tflite: the reference.
- model_dynamic.tflite: dynamic-range INT8 (int8 weights, float activations). SHIPPED in the app.
- model_int8.tflite: full-integer INT8 PTQ (300 representative images, float in/out). Smallest on paper,
  but LiteRT 2.4.1's XNNPACK delegate refuses to prepare this MobileNetV3 graph, so on a phone's CPU it
  would fail or fall back to slow reference kernels. Kept for the comparison in the report.
"""
import shutil
import numpy as np
import tensorflow as tf
import keras
from config import EXPORT_DIR, MODEL_DIR, SEED
from data import load

tf.config.threading.set_intra_op_parallelism_threads(6)


def main():
    model = keras.models.load_model(MODEL_DIR / "leaf_classifier.keras")
    saved = MODEL_DIR / "saved_model"
    shutil.rmtree(saved, ignore_errors=True)
    model.export(str(saved), format="tf_saved_model")  # Keras 3: go through a SavedModel for the converter
    EXPORT_DIR.mkdir(parents=True, exist_ok=True)

    fp32 = tf.lite.TFLiteConverter.from_saved_model(str(saved)).convert()
    (EXPORT_DIR / "model_fp32.tflite").write_bytes(fp32)

    dyn = tf.lite.TFLiteConverter.from_saved_model(str(saved))
    dyn.optimizations = [tf.lite.Optimize.DEFAULT]  # no representative data: weights-only INT8
    dynamic = dyn.convert()
    (EXPORT_DIR / "model_dynamic.tflite").write_bytes(dynamic)

    xtr, ytr = load("train")
    rng = np.random.default_rng(SEED)
    # Stratified-ish: every class shows up in the calibration batch so no activation range is missed.
    idx = np.concatenate([rng.choice(np.flatnonzero(ytr == c), size=min(28, int((ytr == c).sum())), replace=False)
                          for c in np.unique(ytr)])

    def representative():
        for i in idx:
            yield [np.asarray(xtr[i:i + 1], np.float32)]

    conv = tf.lite.TFLiteConverter.from_saved_model(str(saved))
    conv.optimizations = [tf.lite.Optimize.DEFAULT]
    conv.representative_dataset = representative
    conv.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
    conv.inference_input_type = tf.float32
    conv.inference_output_type = tf.float32
    int8 = conv.convert()
    (EXPORT_DIR / "model_int8.tflite").write_bytes(int8)
    print(f"fp32 {len(fp32) / 1e6:.2f} MB, dynamic {len(dynamic) / 1e6:.2f} MB, int8 {len(int8) / 1e6:.2f} MB")


if __name__ == "__main__":
    main()
