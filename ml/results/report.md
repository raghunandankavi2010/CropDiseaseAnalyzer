# Evaluation report: tomato-mnv3l-v1

Temperature fitted on clean + dirty validation; threshold picked on the dirty validation set (answered accuracy >= 95%). Test and golden sets were never used for a decision.

| Model | Size (MB) | Runs on XNNPACK | Macro F1 clean | Macro F1 dirty | ECE dirty (raw -> calibrated) | Threshold | Coverage dirty | Answered accuracy dirty | Desktop CPU (ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| FP32 | 11.96 | yes | 0.955 | 0.679 | 0.190 -> 0.126 | 0.78 | 37.8% | 96.2% | 2.71 |
| Dynamic-range INT8 (shipped) | 3.32 | yes | 0.947 | 0.643 | 0.203 -> 0.127 | 0.75 | 39.6% | 95.4% | 8.27 |
| Full INT8 | 3.53 | no | 0.306 | 0.121 | 0.761 -> 0.316 | 0.50 | 0.0% | n/a | 55.71 |

The shipped dynamic-range INT8 model is 72% smaller than FP32 and changes dirty-set macro F1 by -3.6 points.
Full INT8 is not shipped: LiteRT's XNNPACK delegate rejects its graph, so its latency here is reference kernels.

## Shipped model: accuracy by corruption (golden set)

| Corruption | Accuracy |
| --- | --- |
| clutter | 47.1% |
| defocus | 65.7% |
| glare | 71.4% |
| harsh_shadow | 88.2% |
| jpeg | 64.7% |
| low_light | 85.3% |
| motion_blur | 17.1% |
| noise | 73.5% |

## Shipped model: failures (first 10, golden set)

| # | True | Predicted | Confidence | Corruption |
| --- | --- | --- | --- | --- |
| 0 | tomato_bacterial_spot | tomato_late_blight | 0.87 | motion_blur |
| 2 | tomato_bacterial_spot | tomato_late_blight | 0.827 | glare |
| 4 | tomato_bacterial_spot | tomato_late_blight | 0.416 | low_light |
| 7 | tomato_bacterial_spot | unknown | 0.995 | clutter |
| 8 | tomato_bacterial_spot | unknown | 0.994 | motion_blur |
| 13 | tomato_bacterial_spot | tomato_leaf_mold | 0.393 | noise |
| 16 | tomato_bacterial_spot | unknown | 0.827 | motion_blur |
| 20 | tomato_bacterial_spot | tomato_target_spot | 0.461 | low_light |
| 24 | tomato_bacterial_spot | unknown | 0.999 | motion_blur |
| 26 | tomato_early_blight | unknown | 0.568 | glare |

## Limits

- All images are PlantVillage lab photos; the dirty set adds synthetic corruptions, not real field photos.
- PlantVillage has several photos per physical leaf, so clean test scores are optimistic.
- 'unknown' = other crops' leaves + generated non-leaf scenes; real-world negatives will differ.
