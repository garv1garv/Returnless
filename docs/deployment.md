# How I Would Deploy Returnless for a Real Seller

- **Data Residency & DPDP Act (India)**: Deploy Postgres, Redpanda, Redis, and Ollama/vLLM inside the seller's own VPC (e.g., AWS `ap-south-1` Mumbai). Never send customer phone numbers or addresses to third-party proprietary LLM APIs.
- **Consent & WhatsApp Compliance**: Track explicit WhatsApp opt-in per customer, use approved templates for the first outbound message, respect the 24-hour customer service window, and honor `opt_out` immediately.
- **Model Licenses**: Use permissive open-weight models (e.g., Apache 2.0 / Qwen2.5 license check before production).
- **Kill Switch & Blast Radius**: Keep the per-store `kill_switch` and `trust_dial` accessible in the seller dashboard, keep the 10% holdout running continuously to measure true incremental savings, and escalate low-confidence or angry messages to a human.
