# Returnless Results Report

> **Honest Data Notice**: Every number below was generated on **synthetic data** (`data-gen/generate.py --orders 50000 --seed 42`) by scripts checked into this repository. Unmeasured items are marked `TBD`.

## Phase 2: RTO Risk Model (Time-Based Split: 70% / 15% / 15%)
Source: `python ml-service/app/train.py` -> `ml-service/models/metrics.json`

| Model | PR-AUC | ROC-AUC | Brier Score | ECE |
|---|---:|---:|---:|---:|
| Naive Baseline (train mean) | 0.3321 | TBD | 0.2218 | TBD |
| LightGBM (raw) | 0.4076 | 0.5804 | 0.3129 | 0.2569 |
| **LightGBM (isotonic calibrated)** | **0.4127** | **0.6150** | **0.2121** | **0.0083** |

- Best profit-curve point on synthetic seller economics: threshold `0.15`, flagged rate `90.2%`, estimated net savings `Rs 11,867.60 / 1,000 orders`.
- Calibration: isotonic regression on the validation split reduced Expected Calibration Error (ECE) from `0.2569` to `0.0083` and Brier score from `0.3129` to `0.2121`, beating the naive baseline (`0.2218`).

## Phase 3: Address Intelligence & Intent Extraction (TBD)
| Metric | Result |
|---|---|
| Intent extraction accuracy (base vs fine-tuned vs large vs routed) | TBD |
| Schema-validity rate | TBD |
| Address pipeline cost/accuracy (staged vs LLM-only) | TBD |

## Phase 4: Reliability, Load & Evals (TBD)
| Metric | Result |
|---|---|
| Webhook ingestion throughput (events/sec, p95/p99) | TBD |
| Red-team policy violation rate | TBD |
| Ollama vs vLLM benchmark (50 concurrent users) | TBD |
