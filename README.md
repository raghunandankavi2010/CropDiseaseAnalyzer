# CropTriage: offline crop disease triage

An Android app that tells a farmer what is wrong with a tomato leaf **without internet**, shows
vetted treatment advice in English, Kannada or Hindi, and sends the photos it is unsure about to an
expert once the phone is back online. Expert answers come back to the phone and become training
data for the next model.

```mermaid
flowchart LR
  subgraph Phone["Android app (works in airplane mode)"]
    Cam["Camera + blur check<br/>CameraX, Laplacian variance"] --> Cls["Leaf classifier<br/>MobileNetV3, INT8 weights<br/>LiteRT, GPU then CPU"]
    Cls --> Gate{"Calibrated<br/>confidence ≥ threshold?"}
    Gate -- yes --> Card["Treatment card<br/>vetted KB, EN / KN / HI"]
    Gate -- "no / unknown" --> Queue["Expert queue<br/>Room"]
    Search["Symptom search<br/>SQLite FTS4"] --> Card
    Card -- "Ask more" --> SLM["On-device LLM<br/>Qwen3 1.7B, LiteRT-LM<br/>+ answer guard"]
    Queue --> Sync["WorkManager<br/>uploads when online"]
    Upd["Model updater<br/>sha256 + atomic swap"]
  end
  subgraph Server["Backend (one FastAPI service)"]
    API["/v1 API"] --> DB[("Postgres")]
    Portal["Expert portal"] --> DB
    DB --> Export["Labelled export"] --> Train["Retrain (ml/)"]
  end
  Sync <-- "cases up, verdicts down" --> API
  Train -- "new model via /v1/manifest" --> Upd
```

## What makes it more than an image classifier

| Concern | What the app does |
| --- | --- |
| No signal in the field | Classification, treatment cards, search and the assistant all run on the phone. Uploads wait in a queue and resume after dropped connections. |
| Overconfident models | Scores are temperature-calibrated on validation data. The "answer on the phone" threshold is chosen from an accuracy-vs-coverage curve on a **dirty** validation set, not guessed. An explicit `unknown` class (other crops, non-leaf scenes) always goes to an expert. |
| Dangerous advice | Doses are never generated. They are shown as structured fields copied from a Government of India IPM package. The language model only explains a single card, and a guard checks every number it writes, **while it streams**, against that card. Any number not on the card cuts the answer off. |
| Blurry or dark photos | A Laplacian-variance blur score on the camera's luma plane gates the shutter (live, no OpenCV). |
| Low-end phones | The vision model is a few MB and stays loaded. The 1 GB language model loads only on "Ask more", checks free memory and thermal state first, and is released after 2 idle minutes or when the app goes to the background. |
| Proving it | A local telemetry table, a debug overlay and a benchmark screen (median/p90 latency, decode tokens/s, memory, battery per scan) with CSV export. |

## Repository layout

```
android/   Kotlin + Jetpack Compose app, 10 Gradle modules
backend/   FastAPI + Postgres: phone API, expert portal, artifact downloads
ml/        Training, INT8 export, calibration and evaluation (TensorFlow/Keras → LiteRT)
kb/        Treatment cards (source of truth) and the builder that produces kb.json
render.yaml  One-click free deployment of the backend on Render
```

## Quick start: backend on your PC, app on a real phone

Needs Docker, Android Studio and a phone with USB or wireless debugging on (`adb devices` lists it).

1. Start the backend:
   ```bash
   cd backend && docker compose up -d --build
   curl localhost:8000/health        # {"ok":true}
   ```
2. Let the phone reach port 8000 on your PC through adb (works over USB and wireless debugging):
   ```bash
   adb reverse tcp:8000 tcp:8000
   ```
   Run it again whenever the phone reconnects. `adb reverse --list` shows whether it is active.
3. Point the dev build at that port. Add this line to `~/.gradle/gradle.properties` (your user file, not the repo's):
   ```
   apiUrlDev=http://localhost:8000/
   ```
   Without it the dev build uses `10.0.2.2`, which only works on the emulator. Instead of `adb reverse`
   you can use `http://<your-pc-lan-ip>:8000/` if the phone is on the same Wi-Fi.
4. Open `android/` in Android Studio, Gradle sync, pick the `devDebug` build variant, pick the phone, Run.
   Use **Running Devices** to mirror the phone's screen.
5. Open the expert portal at <http://localhost:8000/portal> and sign in with `admin@example.org` /
   `change-me-please` (set in `backend/docker-compose.yml`).

To try the full loop: scan a leaf the model is unsure about (it queues for an expert on its own), or on
a confident result tap **Doesn't look right? Ask an expert**. The case appears in the portal queue; give it a verdict there and the phone gets a notification with the answer.
Scanning itself needs no backend. "Ask more" stays unavailable locally until a language model is
published (see [Publish a new model](#publish-a-new-model-or-knowledge-base)).

Stop the backend with `docker compose down` (add `-v` to also delete the database).

## Android app

**Stack:** Kotlin, Jetpack Compose (Material 3), Navigation 3, Hilt, Room, DataStore, WorkManager,
CameraX, Ktor, LiteRT (CompiledModel API) and LiteRT-LM.

| Module | Responsibility |
| --- | --- |
| `:core:model` | Pure Kotlin: domain types, triage rule, softmax + temperature, blur score, answer guard. JVM unit-tested. |
| `:core:ml` | `LeafClassifier` (LiteRT, GPU→CPU), `SlmEngine` (LiteRT-LM, load/stream/release), `ModelStore` (file layout, atomic installs). |
| `:core:database` | Room: scans, treatment cards with an FTS4 index, telemetry. |
| `:core:data` | Repositories, backend client (resumable, checksum-verified downloads), WorkManager workers, settings, telemetry. |
| `:core:designsystem` | Theme (high contrast for sunlight) and shared components, including the treatment card. |
| `:feature:scan` | Camera with framing guide and live blur check, gallery pick, result screen. |
| `:feature:history` | Past scans with their status (answered, waiting for network, with expert, expert replied). |
| `:feature:ask` | Disease library, symptom search, and the grounded "Ask more" chat. |
| `:feature:settings` | Language, Wi-Fi-only uploads, assistant download, model info, benchmarks, debug overlay. |
| `:app` | Navigation shell, Application (WorkManager + Hilt), first-run language choice. |

Build conventions live in `android/build-logic` (`ct.*` plugins), so a feature's build file is just
its namespace.

### Run it

Requirements: Android Studio (or JDK 17 + Android SDK 37) and a 64-bit phone with Android 8.0+.

```bash
cd android
./gradlew :app:installDevDebug -PapiUrlDev=http://<your-pc-lan-ip>:8000/
```

- The `dev` flavor talks to `apiUrlDev` (default `http://10.0.2.2:8000/`, which is the host machine from the emulator). The `prod` flavor uses `-PapiUrlProd=https://<your-render-url>/`.
- The disease model and the treatment cards ship inside the APK, so scanning works on first launch with no network.
- "Ask more" asks once to download the language model (977 MB, Wi-Fi only, resumable, SHA-256 checked). It needs about 3.5 GB of RAM; on smaller phones the cards still work without it.

Unit tests: `./gradlew :core:model:test :core:ml:testDebugUnitTest :core:data:testDebugUnitTest`

## Backend

**Stack:** FastAPI, SQLAlchemy 2 + Alembic, Postgres (SQLite for tests), server-rendered Jinja portal.

| Endpoint | Used by | Purpose |
| --- | --- | --- |
| `POST /v1/devices` | app | Anonymous registration; returns a device id and API key (stored hashed). |
| `POST /v1/cases` | app | Upload an uncertain photo + top-3 predictions. Idempotent on `client_case_id`, rate limited, re-encodes the JPEG to strip EXIF/GPS. |
| `GET /v1/cases?since=` | app | Expert verdicts for this device since the last sync. |
| `GET /v1/manifest` | app | Newest vision model, knowledge base and language model, each with URL + SHA-256. |
| `GET /files/artifacts/...` | app | Model and KB downloads (Range requests on disk storage). |
| `/portal` | experts | Queue, case review, verdicts, reviewer accounts, training-data export (ZIP). |

### Run locally

```bash
cd backend
docker compose up --build        # API + portal on http://localhost:8000, Postgres alongside
```

Sign in at <http://localhost:8000/portal> with `ADMIN_EMAIL` / `ADMIN_PASSWORD` from
`docker-compose.yml` (change them first).

Tests (run against both storage backends in CI):

```bash
python3 -m venv .venv && .venv/bin/pip install -r requirements-dev.txt
.venv/bin/pytest
STORAGE_BACKEND=db .venv/bin/pytest
```

### Deploy for free (Render)

1. Push this repo to GitHub.
2. On [render.com](https://render.com), choose **New → Blueprint** and pick the repo. `render.yaml` creates a free web service (Docker) and a free Postgres.
3. Set `ADMIN_EMAIL` and `ADMIN_PASSWORD` when Render asks. The first admin is created at startup.
4. Build the app against it: `./gradlew :app:installProdDebug -PapiUrlProd=https://<service>.onrender.com/`

Free-tier trade-offs: the service sleeps after about 15 idle minutes, so the first request takes
about a minute. The phone's background sync simply retries. The disk is wiped on restart, so
`STORAGE_BACKEND=db` keeps photos and models in Postgres. Render's free Postgres expires after 30
days. For a longer-lived demo, point `DATABASE_URL` at a free [Neon](https://neon.tech) database.

### Publish a new model or knowledge base

Run the CLI anywhere that can reach the database (locally with the production `DATABASE_URL`):

```bash
python -m app.cli publish vision tomato-mnv3l-v2 export/model_int8.tflite --meta export/meta.json
python -m app.cli publish kb 2026.12.01-1 ../kb/kb.json
```

Phones pick these up on their daily Wi-Fi-and-charging update check, or straight away from
Settings → Check for updates.

## ML pipeline

`ml/` trains MobileNetV3-Large (ImageNet weights) on 10 tomato classes plus an `unknown` class. It runs
on a CPU-only machine. Data, models and reports stay outside git, in `~/MachineLearning/CropTriage`
(override with `CT_ROOT`).

```bash
ml/setup_env.sh        # conda env (Python 3.11, TensorFlow CPU) + PlantVillage via TFDS (~830 MB) + PlantDoc tomato (~460 MB)
ml/run_pipeline.sh     # cache → dirty + field sets → train → export FP32/INT8 → calibrate → evaluate → copy into the app
RETRAIN=1 ml/run_pipeline.sh --head-epochs 0 --ft-epochs 5 --init v1/models/leaf_classifier.keras   # how v2 was trained
```

| Step | Detail |
| --- | --- |
| Lab data | [PlantVillage](https://github.com/spMohanty/PlantVillage-Dataset) tomato. `unknown` = every 10th leaf of the other 28 PlantVillage classes plus generated non-leaf scenes (soil, sky, hands, noise). Fixed 70/15/15 split. |
| Field data | [PlantDoc](https://github.com/pratikkayal/PlantDoc-Dataset) tomato photos taken in real fields (CC BY 4.0, Singh et al. 2020). Its own train/test lists share near-duplicates, so both are pooled, de-duplicated by image hash and re-split by that hash: 432 train, 86 validation, 215 test. PlantDoc has no target spot and 2 spider-mite photos. |
| Damage | Field-style corruptions (motion blur, defocus, glare, harsh shadow, low light, noise, heavy JPEG, soil clutter). Training sees a corrupted copy of each lab photo half the time. A *dirty validation* set helps pick the threshold; the frozen **golden** set (275 images) is only ever measured. |
| Training | v1: frozen backbone 3 epochs, then the last 40 layers at 1e-4 with BatchNorm frozen. v2 starts from v1 and fine-tunes 5 epochs on lab + damaged lab + field photos (field repeated 6×). Class weights for imbalance; early stopping watches clean + damaged + field validation. |
| Export | FP32, dynamic-range INT8 (shipped) and full-integer INT8 PTQ, all with float input and output. |
| Calibration | Temperature fitted by NLL on clean + damaged + field validation. |
| Threshold | The lowest threshold (≥ 0.5) at which damaged validation **and** field validation *each* reach 95% answered accuracy. |

### Results

Measured by `ml/src/evaluate.py` (full report: [`ml/results/report.md`](ml/results/report.md)). Test, golden
and field test sets were never used to choose anything. **Real field photos are the honest number**: v2
trains on the same corruption code that made the golden set, so golden scores flatter it.

| Set | Model | Macro F1 | Answered on phone | Accuracy when answered | Wrong answer, no expert |
| --- | --- | --- | --- | --- | --- |
| Clean lab photos | v1 | 0.947 | 67.9% | 99.4% | 0.4% |
| | **v2 (shipped)** | **0.970** | 69.2% | 99.7% | 0.2% |
| Synthetic field damage (golden) | v1 | 0.643 | 39.6% | 95.4% | 1.8% |
| | **v2** | **0.886** | 49.8% | 99.3% | 0.4% |
| **Real field photos** (PlantDoc, 215) | v1 | 0.134 | 26.0% | 48.2% | 13.5% |
| | **v2** | **0.428** | 31.2% | 71.6% | **8.8%** |

Shipped variant comparison (v2):

| Model | Size | Runs on XNNPACK | Macro F1 clean | Macro F1 golden | Threshold |
| --- | --- | --- | --- | --- | --- |
| FP32 | 11.96 MB | yes | 0.975 | 0.883 | 0.98 |
| **Dynamic-range INT8 (shipped)** | **3.32 MB** | yes | **0.970** | **0.886** | **0.94** |
| Full INT8 PTQ | 3.53 MB | **no** | 0.573 | 0.438 | n/a |

What the numbers say:

- **v1 was unsafe in real fields.** Lab F1 0.95 became 0.13 on real farm photos, and 1 photo in 7 got a confident wrong answer. A clean test score said nothing about this; only a real field test set showed it.
- **v2 roughly triples real-field F1** by training on damaged and real field photos, and cuts confident wrong answers from 13.5% to 8.8%. That is still too high to trust: the 86-photo field validation set suggested ~95% answered accuracy at the chosen threshold, the 215-photo test gave 72%. More field data and expert verdicts from the app are the fix.
- **Threshold selection matters.** Pooling the 650 synthetic and 86 real validation photos put the threshold at 0.82, where real photos were answered wrongly 18% of the time. Requiring each set to pass on its own moved it to 0.94.
- **Quantization:** dynamic-range INT8 is 72% smaller than FP32 at the same accuracy. Full-integer PTQ wrecks MobileNetV3 (hard-swish and squeeze-excite are sensitive to it) and LiteRT 2.4.1's XNNPACK delegate refuses the graph, so it was measured and not shipped.
- **Motion blur** is still the worst damage (77% on golden, up from 17% in v1), which is why the camera blocks blurry shots before the model sees them.
- **Phone latency, memory and battery** are recorded in-app (Settings → Benchmarks). Desktop CPU numbers are not representative.

## Treatment knowledge base

`kb/cards_en.py` is the source of truth. Every chemical dose is copied from the Government of India
NIPHM *AESA based IPM package for Tomato* (per acre), with an "about N per litre" conversion for
knapsack sprayers. Leaf mould and target spot are not covered by that source, so their cards carry
field practices only and point to the local Krishi Vigyan Kendra. `kb/cards_kn.py` and
`kb/cards_hi.py` hold draft translations. `python3 kb/build_kb.py` fails if a translation is missing
a card or changes any number.

All cards ship with `reviewed: false` and the app shows a "not yet reviewed by an agronomist"
notice. Have an agronomist review the cards and fluent speakers check the translations before
anyone relies on this in the field.

## Known limits

- **Lab-to-field gap.** On real field photos v2 still answers wrongly without an expert 8.8% of the time, and the field test is only 215 photos. Target spot and spider mites have almost no field photos. The expert loop exists to collect the data that closes this gap.
- **One crop.** Only tomato. Paddy (Paddy Doctor dataset) needs a Kaggle account and is the next addition.
- **Language model quality.** A 1.7B model writes weak Kannada and Hindi, which is why the cards are pre-translated and the assistant is optional.
- **Licences.** PlantDoc is CC BY 4.0 (credit: Singh et al., "PlantDoc: A Dataset for Visual Plant Disease Detection", CoDS-COMAD 2020). Check the PlantVillage licence before redistributing the trained model.

## Design decisions changed from the original plan

| Plan | Built | Why |
| --- | --- | --- |
| Gemma 3 1B | Qwen3 1.7B (4-bit) | Gemma 3 1B on Hugging Face is licence-gated, so an app can't download it for the user. Qwen3 is Apache 2.0. |
| SQLite FTS5 | FTS4 (Room) | Room supports FTS4 natively, and every Android SQLite ships it. |
| Jinja + HTMX | Plain Jinja forms | The portal needs no partial updates. |
| Full INT8 PTQ | Dynamic-range INT8 | Full INT8 lost most of its accuracy and XNNPACK rejects the graph (see Results). |
| Object storage | Disk, or Postgres blobs | The free host has no persistent disk. Swap in S3/R2 behind `storage.put/get` when scaling. |

## APK size

A release APK is about 79 MB, almost all of it the native LiteRT and LiteRT-LM runtimes for arm64 and
x86_64. Publishing as an Android App Bundle splits per CPU, so a phone downloads roughly half of
that. The vision model adds 3.3 MB; the optional assistant model (977 MB) downloads separately.
