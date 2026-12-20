import pickle
from pathlib import Path
from typing import Any, Literal, Optional

import pandas as pd
from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import PlainTextResponse
from pydantic import BaseModel, Field
from prometheus_client import Counter, generate_latest, CONTENT_TYPE_LATEST

from app.holdout import is_holdout_order
from app.address import analyze_address as run_address_pipeline
from app.intent import extract_intent as run_intent_extractor

app = FastAPI(title="Returnless ML Service", version="0.2.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173"],
    allow_methods=["GET", "POST", "OPTIONS"],
    allow_headers=["Content-Type"],
)


@app.middleware("http")
async def add_security_headers(request: Request, call_next):
    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "strict-origin-when-cross-origin"
    return response

REQUEST_COUNTER = Counter("ml_service_requests_total", "Total ML service requests", ["endpoint"])

MODEL_BUNDLE_PATH = Path(__file__).resolve().parents[1] / "models" / "model_bundle.pkl"
_BUNDLE: Optional[dict[str, Any]] = None
if MODEL_BUNDLE_PATH.exists():
    with MODEL_BUNDLE_PATH.open("rb") as f:
        _BUNDLE = pickle.load(f)


class ScoreRequest(BaseModel):
    order_id: str = Field(min_length=1, max_length=128)
    store_id: str = Field(min_length=1, max_length=128)
    cod_amount: float = Field(ge=0.0, le=1_000_000.0)
    is_cod: bool
    is_first_time_buyer: bool
    pincode: Optional[str] = Field(default=None, max_length=16)
    address_text: str = Field(max_length=500)
    order_hour: Optional[int] = Field(default=None, ge=0, le=23)


class ScoreResponse(BaseModel):
    order_id: str
    risk_probability: float = Field(ge=0.0, le=1.0)
    risk_band: Literal["green", "amber", "red"]
    recommended_action: Literal["ship", "whatsapp_confirm", "prepaid_nudge", "ask_seller"]
    reasons: list[str]
    model_version: str
    is_holdout: bool = False


class AddressAnalyzeRequest(BaseModel):
    raw_address: str = Field(min_length=1, max_length=500)
    pincode: Optional[str] = Field(default=None, max_length=16)


class AddressAnalyzeResponse(BaseModel):
    parsed_fields: dict[str, Optional[str]]
    validation_flags: list[str]
    deliverability_score: float = Field(ge=0.0, le=1.0)
    llm_rescue_used: bool
    stage_resolved: str


class IntentRequest(BaseModel):
    message: str = Field(min_length=1, max_length=1000)
    conversation_id: Optional[str] = Field(default=None, max_length=128)


class IntentResponse(BaseModel):
    intent: str
    entities: dict[str, Any]
    confidence: float = Field(ge=0.0, le=1.0)
    language: Literal["hi", "hinglish", "en", "unknown"]


def _plain_english_reasons(req: ScoreRequest) -> list[str]:
    reasons: list[str] = []
    if req.is_cod and req.cod_amount > 2000:
        reasons.append("Higher risk: COD above Rs 2,000")
    elif req.is_cod:
        reasons.append("Cash-on-delivery order")
    if req.is_first_time_buyer:
        reasons.append("First-time buyer")
    if len(req.address_text.strip()) < 22:
        reasons.append("Short or incomplete delivery address")
    if req.order_hour is not None and (req.order_hour >= 23 or req.order_hour <= 4):
        reasons.append("Late-night order window")
    return reasons or ["Lower risk: standard order profile"]


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok", "model_loaded": str(_BUNDLE is not None)}


@app.get("/metrics")
def metrics() -> PlainTextResponse:
    return PlainTextResponse(generate_latest().decode("utf-8"), media_type=CONTENT_TYPE_LATEST)


@app.post("/score", response_model=ScoreResponse)
def score(req: ScoreRequest) -> ScoreResponse:
    REQUEST_COUNTER.labels(endpoint="score").inc()
    reasons = _plain_english_reasons(req)

    if _BUNDLE is not None:
        pin = str(req.pincode or "")
        global_mean = _BUNDLE["global_mean"]
        pin_te = _BUNDLE["pin_map"].get(pin, global_mean)
        cust_te = global_mean
        hour = req.order_hour if req.order_hour is not None else 12
        addr_len = len(req.address_text.strip())
        bad_pin = 1.0 if (not pin.isdigit() or len(pin) != 6) else 0.0
        row = pd.DataFrame([{
            "is_cod": float(req.is_cod),
            "cod_amount": float(req.cod_amount),
            "is_first_time_buyer": float(req.is_first_time_buyer),
            "order_hour": float(hour),
            "is_late_night": float(hour >= 23 or hour <= 4),
            "address_len": float(addr_len),
            "is_short_address": float(addr_len < 22),
            "bad_pincode": bad_pin,
            "pincode_te": float(pin_te),
            "customer_te": float(cust_te),
        }])
        raw_prob = float(_BUNDLE["model"].predict_proba(row)[0, 1])
        prob = float(_BUNDLE["calibrator"].predict([raw_prob])[0])
        model_version = _BUNDLE["model_version"]
    else:
        prob = 0.15
        if req.is_cod and req.cod_amount > 2000:
            prob += 0.30
        if req.is_first_time_buyer:
            prob += 0.20
        if len(req.address_text.strip()) < 22:
            prob += 0.20
        prob = min(0.95, prob)
        model_version = "phase1-stub-v0"

    band: Literal["green", "amber", "red"] = "green"
    action: Literal["ship", "whatsapp_confirm", "prepaid_nudge", "ask_seller"] = "ship"
    if prob >= 0.45:
        band = "red"
        action = "prepaid_nudge"
    elif prob >= 0.25:
        band = "amber"
        action = "whatsapp_confirm"

    holdout = is_holdout_order(req.order_id) if band != "green" else False
    return ScoreResponse(
        order_id=req.order_id,
        risk_probability=round(prob, 4),
        risk_band=band,
        recommended_action=action,
        reasons=reasons,
        model_version=model_version,
        is_holdout=holdout,
    )


@app.post("/address/analyze", response_model=AddressAnalyzeResponse)
def analyze_address(req: AddressAnalyzeRequest) -> AddressAnalyzeResponse:
    REQUEST_COUNTER.labels(endpoint="address_analyze").inc()
    result = run_address_pipeline(req.raw_address, req.pincode)
    return AddressAnalyzeResponse(**result)


@app.post("/intent", response_model=IntentResponse)
def intent(req: IntentRequest) -> IntentResponse:
    REQUEST_COUNTER.labels(endpoint="intent").inc()
    parsed = run_intent_extractor(req.message)
    return IntentResponse(
        intent=parsed.intent,
        entities={**parsed.entities, "date": parsed.date, "new_address": parsed.new_address},
        confidence=parsed.confidence,
        language=parsed.language,
    )
