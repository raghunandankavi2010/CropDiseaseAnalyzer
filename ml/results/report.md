# Evaluation report: tomato-mnv3l-v2

Temperature fitted on clean + dirty + field validation; threshold picked so dirty and field validation each reach answered accuracy >= 95%. Test, golden and field test sets were never used for a decision.

## Previous vs this model (shipped variant, each with its own temperature and threshold)

| Set | Model | Macro F1 | Answered on phone | Accuracy when answered | Wrong with no expert |
| --- | --- | --- | --- | --- | --- |
| Clean lab photos | tomato-mnv3l-v1 | 0.947 | 67.9% | 99.4% | 0.4% |
| Clean lab photos | tomato-mnv3l-v2 | 0.970 | 69.2% | 99.7% | 0.2% |
| Synthetic field damage (golden) | tomato-mnv3l-v1 | 0.643 | 39.6% | 95.4% | 1.8% |
| Synthetic field damage (golden) | tomato-mnv3l-v2 | 0.886 | 49.8% | 99.3% | 0.4% |
| Real field photos (PlantDoc, n=215) | tomato-mnv3l-v1 | 0.134 | 26.0% | 48.2% | 13.5% |
| Real field photos (PlantDoc, n=215) | tomato-mnv3l-v2 | 0.428 | 31.2% | 71.6% | 8.8% |

| Model | Size (MB) | Runs on XNNPACK | Macro F1 clean | Macro F1 dirty | ECE dirty (raw -> calibrated) | Threshold | Coverage dirty | Answered accuracy dirty | Desktop CPU (ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| FP32 | 11.96 | yes | 0.975 | 0.883 | 0.042 -> 0.047 | 0.98 | 39.3% | 100.0% | 2.75 |
| Dynamic-range INT8 (shipped) | 3.32 | yes | 0.970 | 0.886 | 0.036 -> 0.034 | 0.94 | 49.8% | 99.3% | 8.42 |
| Full INT8 | 3.53 | no | 0.573 | 0.438 | 0.454 -> 0.099 | 0.78 | 3.3% | 100.0% | 55.75 |

The shipped dynamic-range INT8 model is 72% smaller than FP32 and changes dirty-set macro F1 by +0.3 points.
Full INT8 is not shipped: LiteRT's XNNPACK delegate rejects its graph, so its latency here is reference kernels.

## Shipped model: accuracy by corruption (golden set)

| Corruption | Accuracy |
| --- | --- |
| clutter | 88.2% |
| defocus | 94.3% |
| glare | 91.4% |
| harsh_shadow | 97.1% |
| jpeg | 94.1% |
| low_light | 88.2% |
| motion_blur | 77.1% |
| noise | 79.4% |

## Shipped model: failures (first 10, golden set)

| # | True | Predicted | Confidence | Corruption |
| --- | --- | --- | --- | --- |
| 0 | tomato_bacterial_spot | tomato_late_blight | 0.501 | motion_blur |
| 2 | tomato_bacterial_spot | tomato_late_blight | 0.666 | glare |
| 8 | tomato_bacterial_spot | unknown | 0.548 | motion_blur |
| 13 | tomato_bacterial_spot | tomato_leaf_mold | 0.388 | noise |
| 20 | tomato_bacterial_spot | tomato_target_spot | 0.593 | low_light |
| 24 | tomato_bacterial_spot | unknown | 0.849 | motion_blur |
| 29 | tomato_early_blight | tomato_late_blight | 0.941 | noise |
| 32 | tomato_early_blight | unknown | 0.956 | motion_blur |
| 36 | tomato_early_blight | tomato_spider_mites | 0.677 | low_light |
| 42 | tomato_early_blight | unknown | 0.726 | glare |

## Limits

- Training now uses the same corruption code as the golden set, so golden scores flatter v2; the PlantDoc field test is the honest number.
- The field test is small (about 215 photos) and has no target spot and 1 spider-mite photo.
- PlantVillage has several photos per physical leaf, so clean test scores are optimistic.
- 'unknown' = other crops' leaves + generated non-leaf scenes; real-world negatives will differ.
