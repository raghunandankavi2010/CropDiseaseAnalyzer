"""Field-style corruptions: what real farm photos look like next to PlantVillage's lab shots.

Used twice with different seeds: a 'dirty validation' set to choose the threshold on, and the frozen
golden test set that is never used for any decision.
"""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import io

KINDS = ["motion_blur", "defocus", "glare", "harsh_shadow", "low_light", "noise", "jpeg", "clutter"]


def _motion_blur(img, rng):
    k = int(rng.integers(7, 15))
    kernel = np.zeros((k, k), np.float32)
    kernel[k // 2, :] = 1.0 / k
    angle = float(rng.uniform(0, 180))
    arr = np.asarray(img.rotate(angle, resample=Image.BILINEAR), np.float32)
    from scipy.ndimage import convolve  # only needed here
    out = np.stack([convolve(arr[..., c], kernel, mode="reflect") for c in range(3)], -1)
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8)).rotate(-angle, resample=Image.BILINEAR)


def _glare(img, rng):
    w, h = img.size
    overlay = Image.new("L", img.size, 0)
    d = ImageDraw.Draw(overlay)
    cx, cy = rng.uniform(0.2, 0.8) * w, rng.uniform(0.2, 0.8) * h
    r = rng.uniform(0.2, 0.45) * w
    d.ellipse([cx - r, cy - r * 0.6, cx + r, cy + r * 0.6], fill=int(rng.integers(140, 230)))
    overlay = overlay.filter(ImageFilter.GaussianBlur(w * 0.08))
    white = Image.new("RGB", img.size, (255, 255, 240))
    return Image.composite(white, img, overlay)


def _shadow(img, rng):
    w, h = img.size
    mask = Image.new("L", img.size, 0)
    d = ImageDraw.Draw(mask)
    x1, x2 = rng.uniform(0, w), rng.uniform(0, w)
    d.polygon([(x1, 0), (w, 0), (w, h), (x2, h)], fill=int(rng.integers(120, 190)))
    mask = mask.filter(ImageFilter.GaussianBlur(4))
    dark = Image.eval(img, lambda v: int(v * 0.35))
    return Image.composite(dark, img, mask)


def _clutter(img, rng):
    w, h = img.size
    soil = rng.normal([110, 85, 60], 25, (h, w, 3))
    soil += rng.normal(0, 30, (h // 8 + 1, w // 8 + 1, 1)).repeat(8, 0).repeat(8, 1)[:h, :w]
    bg = Image.fromarray(np.clip(soil, 0, 255).astype(np.uint8))
    scale = rng.uniform(0.55, 0.8)
    leaf = img.resize((int(w * scale), int(h * scale)))
    bg.paste(leaf, (int(rng.uniform(0, w - leaf.width)), int(rng.uniform(0, h - leaf.height))))
    return bg


def corrupt(img: Image.Image, kind: str, rng: np.random.Generator) -> Image.Image:
    img = img.convert("RGB")
    if kind == "motion_blur":
        return _motion_blur(img, rng)
    if kind == "defocus":
        return img.filter(ImageFilter.GaussianBlur(float(rng.uniform(2.0, 4.0))))
    if kind == "glare":
        return _glare(img, rng)
    if kind == "harsh_shadow":
        return _shadow(img, rng)
    if kind == "low_light":
        g = float(rng.uniform(1.8, 2.6))
        return Image.eval(img, lambda v: int(255 * (v / 255) ** g))
    if kind == "noise":
        arr = np.asarray(img, np.float32) + rng.normal(0, float(rng.uniform(12, 25)), (img.height, img.width, 3))
        return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8))
    if kind == "jpeg":
        buf = io.BytesIO()
        img.save(buf, "JPEG", quality=int(rng.integers(8, 18)))
        return Image.open(io.BytesIO(buf.getvalue())).convert("RGB")
    if kind == "clutter":
        return _clutter(img, rng)
    raise ValueError(kind)
