"""
Staged Indian delivery address pipeline (cheapest first):
1. normalize: expand common abbreviations (opp, nr, rd, h.no, apt, etc.)
2. parse: extract pincode, house_no, landmark, locality
3. validate: pincode format & completeness flags
4. score: deliverability score [0, 1]
5. llm_rescue_used: flagged True when confidence/score is below threshold
"""

import re
from typing import Optional

ABBREVIATIONS = {
    r"\bopp\.?\b": "opposite",
    r"\bnr\.?\b": "near",
    r"\brd\.?\b": "road",
    r"\bh\.?\s*no\.?\b": "house no",
    r"\bapt\.?\b": "apartment",
    r"\bflr\.?\b": "floor",
    r"\bblk\.?\b": "block",
    r"\bmkt\.?\b": "market",
    r"\bst\.?\b": "street",
}

PINCODE_RE = re.compile(r"\b([1-9][0-9]{5})\b")
HOUSE_RE = re.compile(r"\b(?:house no|flat|plot|shop)\s*([0-9]+[a-zA-Z0-9/-]*)", re.IGNORECASE)
LANDMARK_RE = re.compile(r"\b(?:opposite|near|behind|samne|paas)\s+([a-zA-Z0-9\s]{3,30})", re.IGNORECASE)


def normalize_address(raw: str) -> str:
    text = raw.strip().lower()
    for pattern, repl in ABBREVIATIONS.items():
        text = re.sub(pattern, repl, text)
    return re.sub(r"\s+", " ", text).strip()


def analyze_address(raw_address: str, pincode: Optional[str] = None) -> dict:
    normalized = normalize_address(raw_address)
    pin_match = PINCODE_RE.search(normalized)
    detected_pin = pincode if (pincode and re.fullmatch(r"[1-9][0-9]{5}", pincode)) else (pin_match.group(1) if pin_match else None)

    house_match = HOUSE_RE.search(normalized)
    landmark_match = LANDMARK_RE.search(normalized)

    parsed_fields = {
        "normalized": normalized,
        "house_no": house_match.group(1) if house_match else None,
        "landmark": landmark_match.group(1).strip(" ,") if landmark_match else None,
        "pincode": detected_pin,
    }

    flags: list[str] = []
    if len(normalized) < 20:
        flags.append("too_short")
    if not detected_pin:
        flags.append("invalid_or_missing_pincode")
    if not parsed_fields["house_no"]:
        flags.append("missing_house_number")
    if not parsed_fields["landmark"]:
        flags.append("missing_landmark")

    score = 1.0
    score -= 0.35 if "too_short" in flags else 0.0
    score -= 0.30 if "invalid_or_missing_pincode" in flags else 0.0
    score -= 0.15 if "missing_house_number" in flags else 0.0
    score -= 0.10 if "missing_landmark" in flags else 0.0
    score = max(0.05, round(score, 4))

    llm_rescue_needed = score < 0.55
    stage_resolved = "stage5_llm_rescue_needed" if llm_rescue_needed else "stage3_rules_validated"

    return {
        "parsed_fields": parsed_fields,
        "validation_flags": flags,
        "deliverability_score": score,
        "llm_rescue_used": llm_rescue_needed,
        "stage_resolved": stage_resolved,
    }
