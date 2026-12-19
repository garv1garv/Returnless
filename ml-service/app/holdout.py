"""
Deterministic, auditable random 10% holdout assigner for flagged orders.
Assignment depends ONLY on (order_id, salt) via SHA-256 hashing so it cannot
be influenced by order features, risk score, or customer attributes.
"""

import hashlib


def is_holdout_order(order_id: str, holdout_rate: float = 0.10, salt: str = "returnless-holdout-v1") -> bool:
    if not (0.0 <= holdout_rate <= 1.0):
        raise ValueError("holdout_rate must be between 0.0 and 1.0")
    digest = hashlib.sha256(f"{salt}:{order_id}".encode("utf-8")).digest()
    bucket = int.from_bytes(digest[:4], "big") / float(2**32)
    return bucket < holdout_rate
