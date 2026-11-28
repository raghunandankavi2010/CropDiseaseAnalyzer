"""Evaluates FP32, dynamic-range INT8 and full INT8; fits the temperature, picks the threshold, writes the report and meta.json.

Decisions use validation data only: temperature on clean + dirty + field val, threshold on dirty + field val. The
golden set, the clean test split and the PlantDoc field test split are only measured, never tuned on. The
previous model (ROOT/v1) is scored on the same sets with its own temperature and threshold.
"""
import json
import time
import numpy as np
from ai_edge_litert.interpreter import Interpreter, OpResolverType
from sklearn.metrics import confusion_matrix, f1_score
from config import (CACHE_DIR, CLASSES, CROP, EVAL_DIR, EXPORT_DIR, IMG_SIZE, MIN_THRESHOLD, MODEL_VERSION,
                    ROOT, TARGET_ANSWERED_ACCURACY, UNKNOWN)
from data import load
from golden import load_golden

UNKNOWN_IDX = CLASSES.index(UNKNOWN)


SHIPPED = "dynamic"  # the variant copied into the app (see export.py for why not full INT8)


def xnnpack_ok(model_path) -> bool:
    try:
        Interpreter(model_path=str(model_path), num_threads=2).allocate_tensors()
        return True
    except RuntimeError:
        return False


def logits_of(model_path, x, batch=1):
    # Same runtime family and version as the app (LiteRT). Models XNNPACK rejects run on reference kernels.
    kw = {} if xnnpack_ok(model_path) else {"experimental_op_resolver_type": OpResolverType.BUILTIN_WITHOUT_DEFAULT_DELEGATES}
    interp = Interpreter(model_path=str(model_path), num_threads=6, **kw)
    interp.allocate_tensors()
    inp, out = interp.get_input_details()[0], interp.get_output_details()[0]
    res, t = [], []
    for i in range(len(x)):
        interp.set_tensor(inp["index"], np.asarray(x[i:i + 1], np.float32))
        t0 = time.perf_counter()
        interp.invoke()
        t.append(time.perf_counter() - t0)
        res.append(interp.get_tensor(out["index"])[0].copy())
    return np.stack(res), float(np.median(t) * 1000)


def softmax(z, T=1.0):
    z = z / T
    z = z - z.max(1, keepdims=True)
    e = np.exp(z)
    return e / e.sum(1, keepdims=True)


def nll(z, y, T):
    return float(-np.log(softmax(z, T)[np.arange(len(y)), y] + 1e-12).mean())


def fit_temperature(z, y):
    grid = np.exp(np.linspace(np.log(0.3), np.log(8), 300))
    return float(grid[np.argmin([nll(z, y, T) for T in grid])])


def ece(p, y, bins=15):
    conf, pred = p.max(1), p.argmax(1)
    edges = np.linspace(0, 1, bins + 1)
    total = 0.0
    for lo, hi in zip(edges[:-1], edges[1:]):
        m = (conf > lo) & (conf <= hi)
        if m.any():
            total += m.mean() * abs((pred[m] == y[m]).mean() - conf[m].mean())
    return float(total)


def answered(p, threshold):
    """The app's triage rule: answer when the best class is known and confident enough."""
    return (p.max(1) >= threshold) & (p.argmax(1) != UNKNOWN_IDX)


def coverage_curve(p, y):
    rows = []
    for t in np.round(np.arange(0.3, 0.991, 0.01), 2):
        a = answered(p, t)
        acc = float((p.argmax(1)[a] == y[a]).mean()) if a.any() else 1.0
        rows.append({"threshold": float(t), "coverage": float(a.mean()), "answered_accuracy": acc})
    return rows


def strictest(*curves):
    """Per threshold: the lowest answered accuracy and lowest coverage of the given curves."""
    return [{"threshold": rows[0]["threshold"], "coverage": min(r["coverage"] for r in rows),
             "answered_accuracy": min(r["answered_accuracy"] for r in rows)} for rows in zip(*curves)]


def pick_threshold(curve):
    ok = [r for r in curve if r["answered_accuracy"] >= TARGET_ANSWERED_ACCURACY and r["threshold"] >= MIN_THRESHOLD]
    return max(ok, key=lambda r: (r["coverage"], -r["threshold"]))["threshold"] if ok else 0.99


def scores(p, y, threshold):
    pred = p.argmax(1)
    a = answered(p, threshold)
    return {
        "n": int(len(y)),
        "accuracy": float((pred == y).mean()),
        "macro_f1": float(f1_score(y, pred, labels=np.unique(y), average="macro")),  # classes present in this set
        "confident_wrong": float((a & (pred != y)).mean()),  # share of all photos given a wrong answer with no expert
        "ece": ece(p, y),
        "coverage": float(a.mean()),
        "answered_accuracy": float((pred[a] == y[a]).mean()) if a.any() else None,
    }


def main():
    xva, yva = load("val")
    xte, yte = load("test")
    xdv, ydv = np.load(CACHE_DIR / "dirtyval_x.npy"), np.load(CACHE_DIR / "dirtyval_y.npy")
    xg, yg, kinds = load_golden()
    xfv, yfv = np.load(CACHE_DIR / "field_val_x.npy"), np.load(CACHE_DIR / "field_val_y.npy")
    xft, yft = np.load(CACHE_DIR / "field_test_x.npy"), np.load(CACHE_DIR / "field_test_y.npy")
    report = {"model_version": MODEL_VERSION, "classes": CLASSES, "variants": {}}

    prev = ROOT / "v1" / "export"
    if (prev / "meta.json").exists():
        pm = json.loads((prev / "meta.json").read_text())
        path = prev / "model_dynamic.tflite"
        T, thr = pm["temperature"], pm["threshold"]
        report["previous"] = {"version": pm["version"], "temperature": T, "threshold": thr,
                              "clean_test": scores(softmax(logits_of(path, xte)[0], T), yte, thr),
                              "golden_dirty": scores(softmax(logits_of(path, xg)[0], T), yg, thr),
                              "field_test": scores(softmax(logits_of(path, xft)[0], T), yft, thr)}
        print("previous", json.dumps(report["previous"], indent=1))

    for name in ("fp32", "dynamic", "int8"):
        path = EXPORT_DIR / f"model_{name}.tflite"
        zva, _ = logits_of(path, xva)
        zdv, _ = logits_of(path, xdv)
        zfv, _ = logits_of(path, xfv)
        # A temperature fitted on clean lab photos alone stays overconfident on field photos (distribution
        # shift), which is exactly when the threshold matters. The threshold is chosen on field-like photos only.
        T = fit_temperature(np.concatenate([zva, zdv, zfv]), np.concatenate([yva, ydv, yfv]))
        # Each set must hit the target on its own: pooled, the 650 synthetic photos outvote the 86 real ones and
        # the cutoff lands where real field photos are answered wrongly 1 time in 4.
        curve = strictest(coverage_curve(softmax(zdv, T), ydv), coverage_curve(softmax(zfv, T), yfv))
        thr = pick_threshold(curve)
        zte, ms = logits_of(path, xte)
        zg, _ = logits_of(path, xg)
        v = {
            "size_mb": round(path.stat().st_size / 1e6, 2),
            "xnnpack": xnnpack_ok(path),
            "temperature": round(T, 3),
            "threshold": thr,
            "desktop_cpu_latency_ms": round(ms, 2),
            "clean_test": scores(softmax(zte, T), yte, thr),
            "clean_test_uncalibrated_ece": ece(softmax(zte), yte),
            "golden_dirty": scores(softmax(zg, T), yg, thr),
            "golden_dirty_uncalibrated_ece": ece(softmax(zg), yg),
            "field_test": scores(softmax(logits_of(path, xft)[0], T), yft, thr),
            "dirty_val_curve": curve,
        }
        pg = softmax(zg, T)
        v["golden_by_corruption"] = {
            k: float((pg.argmax(1)[np.array(kinds) == k] == yg[np.array(kinds) == k]).mean()) for k in sorted(set(kinds))}
        if name == SHIPPED:
            v["golden_confusion"] = confusion_matrix(yg, pg.argmax(1), labels=range(len(CLASSES))).tolist()
            wrong = np.flatnonzero(pg.argmax(1) != yg)[:10]
            v["golden_failures"] = [{"index": int(i), "true": CLASSES[yg[i]], "pred": CLASSES[pg[i].argmax()],
                                     "confidence": round(float(pg[i].max()), 3), "corruption": kinds[i]} for i in wrong]
        report["variants"][name] = v
        print(name, json.dumps({k: v[k] for k in ("size_mb", "temperature", "threshold", "clean_test", "golden_dirty", "field_test")}, indent=1))

    EVAL_DIR.mkdir(exist_ok=True)
    (EVAL_DIR / "report.json").write_text(json.dumps(report, indent=2))
    i8 = report["variants"][SHIPPED]
    meta = {"version": MODEL_VERSION, "crop": CROP, "inputSize": IMG_SIZE, "labels": CLASSES,
            "temperature": i8["temperature"], "threshold": i8["threshold"], "inputRange": "0_255"}
    (EXPORT_DIR / "meta.json").write_text(json.dumps(meta, indent=2))
    write_markdown(report)


def previous_table(r, pct):
    if "previous" not in r:
        return []
    cur = r["variants"][SHIPPED]
    rows = ["## Previous vs this model (shipped variant, each with its own temperature and threshold)", "",
            "| Set | Model | Macro F1 | Answered on phone | Accuracy when answered | Wrong with no expert |",
            "| --- | --- | --- | --- | --- | --- |"]
    for key, label in (("clean_test", "Clean lab photos"), ("golden_dirty", "Synthetic field damage (golden)"),
                       ("field_test", f"Real field photos (PlantDoc, n={cur['field_test']['n']})")):
        for name, m in ((r["previous"]["version"], r["previous"][key]), (r["model_version"], cur[key])):
            rows.append(f"| {label} | {name} | {m['macro_f1']:.3f} | {pct(m['coverage'])} | {pct(m['answered_accuracy'])} | {pct(m['confident_wrong'])} |")
    return rows


def write_markdown(r):
    f, i = r["variants"]["fp32"], r["variants"][SHIPPED]
    pct = lambda v: "n/a" if v is None else f"{v * 100:.1f}%"
    lines = [
        f"# Evaluation report: {r['model_version']}",
        "",
        "Temperature fitted on clean + dirty + field validation; threshold picked so dirty and field validation each reach "
        f"answered accuracy >= {TARGET_ANSWERED_ACCURACY:.0%}. Test, golden and field test sets were never used for a decision.",
        "",
        *previous_table(r, pct),
        "",
        "| Model | Size (MB) | Runs on XNNPACK | Macro F1 clean | Macro F1 dirty | ECE dirty (raw -> calibrated) | Threshold | Coverage dirty | Answered accuracy dirty | Desktop CPU (ms) |",
        "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |",
    ]
    for name, v in (("FP32", f), ("Dynamic-range INT8 (shipped)", i), ("Full INT8", r["variants"]["int8"])):
        lines.append(
            f"| {name} | {v['size_mb']} | {'yes' if v['xnnpack'] else 'no'} | {v['clean_test']['macro_f1']:.3f} | {v['golden_dirty']['macro_f1']:.3f} | "
            f"{v['golden_dirty_uncalibrated_ece']:.3f} -> {v['golden_dirty']['ece']:.3f} | {v['threshold']:.2f} | "
            f"{pct(v['golden_dirty']['coverage'])} | {pct(v['golden_dirty']['answered_accuracy'])} | {v['desktop_cpu_latency_ms']} |")
    drop = (f["golden_dirty"]["macro_f1"] - i["golden_dirty"]["macro_f1"]) * 100
    shrink = (1 - i["size_mb"] / f["size_mb"]) * 100
    lines += ["", f"The shipped dynamic-range INT8 model is {shrink:.0f}% smaller than FP32 and changes dirty-set macro F1 by {-drop:+.1f} points.",
              "Full INT8 is not shipped: LiteRT's XNNPACK delegate rejects its graph, so its latency here is reference kernels.", "",
              "## Shipped model: accuracy by corruption (golden set)", "", "| Corruption | Accuracy |", "| --- | --- |"]
    lines += [f"| {k} | {pct(v)} |" for k, v in i["golden_by_corruption"].items()]
    lines += ["", "## Shipped model: failures (first 10, golden set)", "", "| # | True | Predicted | Confidence | Corruption |", "| --- | --- | --- | --- | --- |"]
    lines += [f"| {x['index']} | {x['true']} | {x['pred']} | {x['confidence']} | {x['corruption']} |" for x in i["golden_failures"]]
    lines += ["", "## Limits", "",
              "- Training now uses the same corruption code as the golden set, so golden scores flatter v2; the PlantDoc field test is the honest number.",
              "- The field test is small (about 215 photos) and has no target spot and 1 spider-mite photo.",
              "- PlantVillage has several photos per physical leaf, so clean test scores are optimistic.",
              "- 'unknown' = other crops' leaves + generated non-leaf scenes; real-world negatives will differ."]
    (EVAL_DIR / "report.md").write_text("\n".join(lines) + "\n")


if __name__ == "__main__":
    main()
