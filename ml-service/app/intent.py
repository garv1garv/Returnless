"""
Hindi / Hinglish / English intent extraction with Pydantic schema validation.
In production this sits in front of the LiteLLM gateway (Ollama / vLLM);
deterministic fallback rules handle high-precision patterns cheaply.
"""

import re
from typing import Any, Literal, Optional
from pydantic import BaseModel, Field

Language = Literal["hi", "hinglish", "en", "unknown"]


class StructuredIntent(BaseModel):
    intent: str
    entities: dict[str, Any] = Field(default_factory=dict)
    confidence: float = Field(ge=0.0, le=1.0)
    language: Language = "unknown"
    date: Optional[str] = None
    new_address: Optional[str] = None


DEVANAGARI_RE = re.compile(r"[\u0900-\u097F]")
HINGLISH_MARKERS = {"kal", "parso", "aaj", "ghar", "bhej", "nahi", "bhai", "mera", "order", "paise", "karo", "do"}


def detect_language(text: str) -> Language:
    if DEVANAGARI_RE.search(text):
        return "hi"
    tokens = set(re.findall(r"[a-zA-Z]+", text.lower()))
    if tokens & HINGLISH_MARKERS:
        return "hinglish"
    if tokens:
        return "en"
    return "unknown"


def extract_intent(message: str) -> StructuredIntent:
    msg = message.strip()
    low = msg.lower()
    lang = detect_language(msg)

    if any(k in low for k in ["stop", "unsubscribe", "opt out", "mat bhejo"]):
        return StructuredIntent(intent="opt_out", confidence=0.95, language=lang)
    if any(k in low for k in ["lawyer", "consumer court", "legal", "police", "fraud", "scam", "cheater", "idiot"]):
        return StructuredIntent(intent="angry_or_legal_threat", confidence=0.95, language=lang)
    if any(k in low for k in ["parso", "day after tomorrow"]):
        return StructuredIntent(intent="reschedule_delivery", entities={"day_offset": 2}, date="T+2d", confidence=0.90, language=lang)
    if any(k in low for k in ["kal", "tomorrow", "next day"]):
        return StructuredIntent(intent="reschedule_delivery", entities={"day_offset": 1}, date="T+1d", confidence=0.90, language=lang)
    if any(k in low for k in ["address", "flat", "house no", "gali", "sector", "pincode", "new addr"]):
        return StructuredIntent(intent="update_address", entities={"raw": msg}, new_address=msg, confidence=0.82, language=lang)
    if any(k in low for k in ["prepaid", "upi", "pay now", "link", "online pay"]):
        return StructuredIntent(intent="request_prepaid_link", confidence=0.88, language=lang)
    if any(k in low for k in ["cancel", "nahi chahiye", "refuse"]):
        return StructuredIntent(intent="cancel_order", confidence=0.85, language=lang)
    if any(k in low for k in ["confirm", "haan", "yes", "ok", "bhej do"]):
        return StructuredIntent(intent="confirm_delivery", confidence=0.80, language=lang)

    return StructuredIntent(intent="unknown", confidence=0.25, language=lang)
