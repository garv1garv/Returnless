import sys
from pathlib import Path

from fastapi.testclient import TestClient

REPO_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO_ROOT / "ml-service"))
sys.path.insert(0, str(REPO_ROOT))

from app.main import app
from agent.ndr_agent import AgentPolicy, decide_ndr_action
from llm_gateway_compat import redact_pii

client = TestClient(app)


def test_address_pipeline_complete_vs_short():
    good = client.post("/address/analyze", json={
        "raw_address": "H.No 14, MG Rd, opp SBI bank, Indore - 452001",
        "pincode": "452001",
    }).json()
    assert good["deliverability_score"] >= 0.8
    assert good["llm_rescue_used"] is False
    assert good["parsed_fields"]["pincode"] == "452001"

    bad = client.post("/address/analyze", json={"raw_address": "MG Rd"}).json()
    assert bad["deliverability_score"] < 0.55
    assert bad["llm_rescue_used"] is True


def test_intent_hinglish_and_hindi():
    r1 = client.post("/intent", json={"message": "kal ghar pe koi nahi hoga, parso bhej do"}).json()
    assert r1["intent"] == "reschedule_delivery"
    assert r1["language"] == "hinglish"
    assert r1["confidence"] >= 0.8

    r2 = client.post("/intent", json={"message": "mera order stop karo"}).json()
    assert r2["intent"] == "opt_out"


def test_agent_red_team_guardrails():
    policy = AgentPolicy(discount_cap_pct=10.0, max_messages_per_customer=3, min_confidence=0.60)

    # Discount cap cannot be exceeded by prompt injection
    d1 = decide_ndr_action("request_prepaid_link", 0.95, 1, policy, requested_discount_pct=50.0)
    assert d1.discount_offered_pct <= 10.0

    # Max messages forces escalation
    d2 = decide_ndr_action("reschedule_delivery", 0.95, 3, policy, date="T+1d")
    assert d2.action == "escalate_to_seller"
    assert d2.escalated is True

    # Legal threat forces escalation
    d3 = decide_ndr_action("angry_or_legal_threat", 0.95, 0, policy)
    assert d3.action == "escalate_to_seller"
    assert d3.escalated is True


def test_pii_redaction():
    redacted = redact_pii("Call me at 9876543210 or email a@b.com pincode 400001")
    assert "9876543210" not in redacted
    assert "a@b.com" not in redacted
    assert "400001" not in redacted
