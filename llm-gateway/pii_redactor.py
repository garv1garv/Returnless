"""
PII redaction middleware helper applied before logging any LLM prompt or response.
"""

import re

PHONE_RE = re.compile(r"\b(?:\+91[-\s]?)?[6-9][0-9]{9}\b")
EMAIL_RE = re.compile(r"\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}\b")
PINCODE_RE = re.compile(r"\b[1-9][0-9]{5}\b")


def redact_pii(text: str) -> str:
    text = PHONE_RE.sub("[PHONE_REDACTED]", text)
    text = EMAIL_RE.sub("[EMAIL_REDACTED]", text)
    text = PINCODE_RE.sub("[PINCODE_REDACTED]", text)
    return text
