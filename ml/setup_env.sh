#!/usr/bin/env bash
# One-time environment: conda Python 3.11 + TensorFlow CPU + TFDS. Then downloads PlantVillage once.
set -euo pipefail
REQ="$(cd "$(dirname "$0")" && pwd)/requirements.txt"
mkdir -p "${CT_ROOT:-$HOME/MachineLearning/CropTriage}" && cd "${CT_ROOT:-$HOME/MachineLearning/CropTriage}"
CONDA=~/anaconda3/bin/conda
ENV=croptriage
$CONDA env list | grep -q "^$ENV " || $CONDA create -y -q -n $ENV python=3.11
PY=~/anaconda3/envs/$ENV/bin/python
$PY -m pip install -q -r "$REQ"
$PY -m pip freeze > "$(dirname "$REQ")/requirements.lock.txt"
# PlantVillage (~830 MB) into ./data/tfds
nice -n 10 $PY -c "import tensorflow_datasets as tfds; tfds.builder('plant_village', data_dir='data/tfds').download_and_prepare()"
echo DONE
