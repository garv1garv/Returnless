# ADR-002: Time-Based Splits and Pincode Fairness

- **Status**: Accepted
- **Date**: 2026-12-19
- **Context**: RTO risk models use historical pincode and customer return rates. Random train/test splits leak future outcomes (a customer's return next month informs today's prediction) and inflate offline metrics. Additionally, Indian pincodes correlate with geography and socio-economic factors, creating proxy-bias risk.
- **Decision**:
  1. **Time-based splits only**: Sort orders chronologically by `created_at` and split 70% train / 15% validation / 15% test. Fit shrinkage target encodings strictly on the training slice.
  2. **Exclude direct protected attributes**: Never pass customer names or religion/caste/gender proxies into the model.
  3. **Audit pincode/city disparities**: Report per-city actual RTO rate, mean predicted probability, and false-positive rate in `/docs/results.md`.
  4. **Human-in-the-loop & holdout**: High-risk actions support seller approval/rejection, and 10% of flagged orders are held out randomly to measure real incremental impact honestly.
- **Consequences**:
  - Offline metrics are more conservative than random splits, which better reflects production performance.
  - Even with shrinkage, pincode target encoding can still act as a geographic proxy and must be monitored regularly in production.
