from typing import Any, Literal, Optional
from fastapi import FastAPI
from fastapi.responses import PlainTextResponse
from pydantic import BaseModel, Field
from prometheus_client import Counter, generate_latest, CONTENT_TYPE_LATEST

app = FastAPI(title="Returnless ML Service (Phase 1 Stub)", version="0.1.0")

REQUEST_COUNTER = Counter("ml_service_requests_total", "Total ML service requests", ["endpoint"])


class ScoreRequest(BaseModel):
    order_id: str
    store_id: str
    cod_amount: float
    is_cod: bool
    is_first_time_buyer: bool
    pincode: Optional[str] = None
    address_text: str
    order_hour: Optional[int] = Field(default=None, ge=0, le=23)


class ScoreResponse(BaseModel):
    order_id: str
    risk_probability: float = Field(ge=0.0, le=1.0)
    risk_band: Literal["green", "amber", "red"]
    recommended_action: Literal["ship", "whatsapp_confirm", "prepaid_nudge", "ask_seller"]
    reasons: list[str]
    model_version: str


class AddressAnalyzeRequest(BaseModel):
    raw_address: str
    pincode: Optional[str] = None


class AddressAnalyzeResponse(BaseModel):
    parsed_fields: dict[str, Optional[str]]
    validation_flags: list[str]
    deliverability_score: float = Field(ge=0.0, le=1.0)
    llm_rescue_used: bool
    stage_resolved: str


class IntentRequest(BaseModel):
    message: str
    conversation_id: Optional[str] = None


class IntentResponse(BaseModel):
    intent: str
    entities: dict[str, Any]
    confidence: float = Field(ge=0.0, le=1.0)
    language: Literal["hi", "hinglish", "en", "unknown"]


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.get("/metrics")
def metrics() -> PlainTextResponse:
    return PlainTextResponse(generate_latest().decode("utf-8"), media_type=CONTENT_TYPE_LATEST)


@app.post("/score", response_model=ScoreResponse)
def score(req: ScoreRequest) -> ScoreResponse:
    REQUEST_COUNTER.labels(endpoint="score").inc()
    prob = 0.15
    reasons: list[str] = []
    if req.is_cod and req.cod_amount > 2000:
        prob += 0.30
        reasons.append("COD amount above Rs 2,000")
    if req.is_first_time_buyer:
        prob += 0.20
        reasons.append("First-time buyer")
    if len(req.address_text.strip()) < 20:
        prob += 0.20
        reasons.append("Short/incomplete delivery address")
    prob = min(0.95, prob)
    band: Literal["green", "amber", "red"] = "green"
    action: Literal["ship", "whatsapp_confirm", "prepaid_nudge", "ask_seller"] = "ship"
    if prob >= 0.60:
        band = "red"
        action = "prepaid_nudge"
    elif prob >= 0.35:
        band = "amber"
        action = "whatsapp_confirm"
    return ScoreResponse(
        order_id=req.order_id,
        risk_probability=round(prob, 4),
        risk_band=band,
        recommended_action=action,
        reasons=reasons or ["Low risk order"],
        model_version="phase1-stub-v0",
    )


@app.post("/address/analyze", response_model=AddressAnalyzeResponse)
def analyze_address(req: AddressAnalyzeRequest) -> AddressAnalyzeResponse:
    REQUEST_COUNTER.labels(endpoint="address_analyze").inc()
    flags = []
    if len(req.raw_address.strip()) < 20:
        flags.append("too_short")
    if not req.pincode or len(req.pincode) != 6 or not req.pincode.isdigit():
        flags.append("invalid_pincode")
    return AddressAnalyzeResponse(
        parsed_fields={"raw": req.raw_address, "pincode": req.pincode},
        validation_flags=flags,
        deliverability_score=0.5 if flags else 0.85,
        llm_rescue_used=False,
        stage_resolved="phase1-stub",
    )


@app.post("/intent", response_model=IntentResponse)
def intent(req: IntentRequest) -> IntentResponse:
    REQUEST_COUNTER.labels(endpoint="intent").inc()
    return IntentResponse(
        intent="unknown",
        entities={},
        confidence=0.0,
        language="unknown",
    )
