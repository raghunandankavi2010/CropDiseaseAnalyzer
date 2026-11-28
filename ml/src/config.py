"""Shared settings for the CropTriage vision pipeline. One place for paths, classes and seeds."""
import os
from pathlib import Path

# Code lives in the repo (ml/src); data, trained models and reports live in a workspace outside git.
ROOT = Path(os.environ.get("CT_ROOT", Path.home() / "MachineLearning" / "CropTriage"))
DATA_DIR = ROOT / "data"
TFDS_DIR = DATA_DIR / "tfds"
CACHE_DIR = DATA_DIR / "cache"
EVAL_DIR = ROOT / "eval"
GOLDEN_DIR = EVAL_DIR / "golden"
EXPORT_DIR = ROOT / "export"
MODEL_DIR = ROOT / "models"

SEED = 1234
IMG_SIZE = 224
BATCH = 32
CROP = "tomato"
MODEL_VERSION = "tomato-mnv3l-v2"

# PlantVillage label -> app class id. Order here is the model's output order.
TOMATO = {
    "Tomato___Bacterial_spot": "tomato_bacterial_spot",
    "Tomato___Early_blight": "tomato_early_blight",
    "Tomato___healthy": "tomato_healthy",
    "Tomato___Late_blight": "tomato_late_blight",
    "Tomato___Leaf_Mold": "tomato_leaf_mold",
    "Tomato___Septoria_leaf_spot": "tomato_septoria_leaf_spot",
    "Tomato___Spider_mites Two-spotted_spider_mite": "tomato_spider_mites",
    "Tomato___Target_Spot": "tomato_target_spot",
    "Tomato___Tomato_mosaic_virus": "tomato_mosaic_virus",
    "Tomato___Tomato_Yellow_Leaf_Curl_Virus": "tomato_yellow_leaf_curl_virus",
}
# PlantDoc (CC BY 4.0, github.com/pratikkayal/PlantDoc-Dataset): real field photos. It has no target spot
# and only 2 spider-mite photos, so those two classes still rely on PlantVillage.
PLANTDOC_DIR = DATA_DIR / "plantdoc"
PLANTDOC = {
    "Tomato leaf bacterial spot": "tomato_bacterial_spot",
    "Tomato Early blight leaf": "tomato_early_blight",
    "Tomato leaf": "tomato_healthy",
    "Tomato leaf late blight": "tomato_late_blight",
    "Tomato mold leaf": "tomato_leaf_mold",
    "Tomato Septoria leaf spot": "tomato_septoria_leaf_spot",
    "Tomato two spotted spider mites leaf": "tomato_spider_mites",
    "Tomato leaf mosaic virus": "tomato_mosaic_virus",
    "Tomato leaf yellow virus": "tomato_yellow_leaf_curl_virus",
}
UNKNOWN = "unknown"
CLASSES = list(TOMATO.values()) + [UNKNOWN]

# Every Nth non-tomato PlantVillage leaf becomes an "unknown" example (other crops: not a tomato leaf).
UNKNOWN_EVERY = 10
SYNTHETIC_UNKNOWN = 600  # plus generated non-leaf images (soil, sky, noise, hands-coloured blobs)

# Split by example index: 70 / 15 / 15.
def split_of(index: int) -> str:
    r = (index * 2654435761) % 100  # Knuth hash so neighbouring files don't all land in one split
    return "train" if r < 70 else "val" if r < 85 else "test"

# The triage rule: answer locally only when accuracy on answered photos stays at least this high.
TARGET_ANSWERED_ACCURACY = 0.95
MIN_THRESHOLD = 0.5
