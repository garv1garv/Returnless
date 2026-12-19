# ADR-003: Self-Hosted LLM Routing and Ollama vs vLLM

- **Status**: Accepted
- **Date**: 2026-12-19
- **Context**: Returnless handles sensitive Indian customer PII (addresses, phone numbers). Sending customer data to proprietary third-party LLM APIs violates the core self-hosted privacy requirement.
- **Decision**:
  1. **LiteLLM OpenAI-compatible gateway**: Decouples backend/agent code from the underlying inference engine.
  2. **Staged routing**: Try rules/small model first (`qwen2.5:3b-instruct`); escalate to larger model (`qwen2.5:7b-instruct`) only when confidence is low.
  3. **Ollama for dev, vLLM for production**: Ollama offers zero-friction local setup on laptops; vLLM provides continuous batching and higher throughput on GPU servers via a single `LLM_BACKEND` / `VLLM_BASE_URL` config switch.
  4. **PII redaction**: Phone numbers, emails, and pincodes are redacted before any log or trace is emitted.
- **Consequences**:
  - Zero customer data leaves the seller's infrastructure.
  - Same client code works locally and in GPU production deployments.
