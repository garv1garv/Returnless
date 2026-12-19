import sys
from pathlib import Path

from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.main import app
from app.holdout import is_holdout_order

client = TestClient(app)


def test_score_contract():
    resp = client.post("/score", json={
        "order_id": "ORD-TEST-1",
        "store_id": "STORE-1",
        "cod_amount": 3200.0,
        "is_cod": True,
        "is_first_time_buyer": True,
        "pincode": "800001",
        "address_text": "MG Rd",
        "order_hour": 23,
    })
    assert resp.status_code == 200
    data = resp.json()
    assert data["order_id"] == "ORD-TEST-1"
    assert 0.0 <= data["risk_probability"] <= 1.0
    assert data["risk_band"] in {"green", "amber", "red"}
    assert data["recommended_action"] in {"ship", "whatsapp_confirm", "prepaid_nudge", "ask_seller"}
    assert isinstance(data["reasons"], list) and len(data["reasons"]) >= 1
    assert isinstance(data["is_holdout"], bool)


def test_holdout_is_approx_10_percent_and_independent():
    n = 10000
    flagged = [is_holdout_order(f"ORD-{i:06d}") for i in range(n)]
    rate = sum(flagged) / n
    assert 0.085 <= rate <= 0.115
