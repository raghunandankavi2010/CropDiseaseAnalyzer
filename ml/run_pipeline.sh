#!/usr/bin/env bash
# Full pipeline: data cache -> dirty sets -> train -> export -> evaluate -> copy into the Android app.
set -euo pipefail
cd "${CT_ROOT:-$HOME/MachineLearning/CropTriage}"
SRC="$(cd "$(dirname "$0")" && pwd)/src"
PY=~/anaconda3/envs/croptriage/bin/python
nice -n 10 $PY $SRC/data.py
nice -n 10 $PY $SRC/golden.py
nice -n 10 $PY $SRC/field.py      # PlantDoc field photos + corrupted training copy (v2)
[ -f models/leaf_classifier.keras ] && [ "${RETRAIN:-0}" != 1 ] || nice -n 15 $PY $SRC/train.py "$@"
nice -n 10 $PY $SRC/export.py
nice -n 10 $PY $SRC/evaluate.py
APP="$(cd "$SRC/../.." && pwd)/android/app/src/main/assets/vision"
mkdir -p "$APP" && cp export/model_dynamic.tflite "$APP/model.tflite" && cp export/meta.json "$APP/meta.json"
echo "Installed $(cat export/meta.json | grep version) into $APP"
