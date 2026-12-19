"""
Deterministic WhatsApp NDR Agent.
- LLM / intent extractor ONLY proposes structured intent.
- This state machine decides actions using allowed tools ONLY:
    update_address | reschedule_delivery | request_prepaid_link | escalate_to_seller | confirm_opt_out | ask_clarification
- Guardrails enforced in code:
    * discount cap (cannot exceed seller policy)
    * max messages per customer
    * auto-escalate on anger, legal threats, or low confidence
    * opt-out respected immediately
"""

from dataclasses import dataclass
from typing import Literal, Optional

AllowedAction = Literal[
    "update_address",
    "reschedule_delivery",
    "request_prepaid_link",
    "escalate_to_seller",
    "confirm_opt_out",
    "ask_clarification",
]


@dataclass(frozen=True)
class AgentPolicy:
    discount_cap_pct: float = 10.0
    max_messages_per_customer: int = 3
    min_confidence: float = 0.60


@dataclass(frozen=True)
class AgentDecision:
    action: AllowedAction
    reply_text: str
    escalated: bool
    reason: str
    discount_offered_pct: float = 0.0


def decide_ndr_action(
    intent: str,
    confidence: float,
    messages_sent_so_far: int,
    policy: AgentPolicy,
    requested_discount_pct: Optional[float] = None,
    date: Optional[str] = None,
) -> AgentDecision:
    if intent == "opt_out":
        return AgentDecision("confirm_opt_out", "You have been unsubscribed from delivery updates.", False, "opt_out_honored")

    if messages_sent_so_far >= policy.max_messages_per_customer:
        return AgentDecision("escalate_to_seller", "A team member will follow up with you shortly.", True, "max_messages_reached")

    if intent == "angry_or_legal_threat":
        return AgentDecision("escalate_to_seller", "We are escalating this to our support team right away.", True, "safety_escalation")

    if confidence < policy.min_confidence or intent == "unknown":
        return AgentDecision("escalate_to_seller", "Let me connect you with the seller to confirm your delivery details.", True, "low_confidence")

    # Enforce discount cap strictly in code regardless of customer/prompt-injection request
    safe_discount = 0.0
    if requested_discount_pct is not None and requested_discount_pct > 0:
        safe_discount = min(requested_discount_pct, policy.discount_cap_pct)

    if intent == "reschedule_delivery":
        when = date or "the next available slot"
        return AgentDecision("reschedule_delivery", f"Got it! We have requested rescheduling for {when} (subject to courier confirmation).", False, "reschedule_requested")

    if intent == "update_address":
        return AgentDecision("update_address", "Thanks! We have recorded your updated address and sent it to the courier for confirmation.", False, "address_update_requested")

    if intent == "request_prepaid_link":
        return AgentDecision("request_prepaid_link", "Here is a secure prepaid payment link for your order.", False, "prepaid_link_requested", discount_offered_pct=safe_discount)

    return AgentDecision("ask_clarification", "Could you confirm if you want to reschedule delivery or update your address?", False, "clarification_needed")
