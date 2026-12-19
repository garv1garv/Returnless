# Postmortem-001: Raw LightGBM Miscalibration on Synthetic Data

- **Date**: 2026-12-19
- **What happened**: The initial raw `LightGBM` model trained on the 50k synthetic orders achieved a strong PR-AUC (`0.4076` vs `0.3321` baseline), but its **Brier score (`0.3129`) was worse than the naive baseline (`0.2218`)** with an Expected Calibration Error (ECE) of `0.2569`.
- **Why**: Tree-based boosting on noisy synthetic log-odds pushed predicted probabilities too far toward the extremes before calibration, which would have distorted cost-based decision thresholds and overstated/understated risk to sellers.
- **Fix**: Fit **isotonic regression** strictly on the chronological validation split (never train or test). On the held-out test set, Brier score dropped from `0.3129` -> `0.2121` (beating baseline `0.2218`) and ECE dropped from `0.2569` -> `0.0083`.
- **Lesson**: Never feed raw classifier probabilities directly into a cost-based policy. Always report Brier score and ECE alongside PR-AUC on a time-based split.
