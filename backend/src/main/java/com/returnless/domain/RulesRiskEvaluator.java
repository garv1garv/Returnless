package com.returnless.domain;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Phase 1 rules-based risk placeholder before the Phase 2 LightGBM model.
 * Evaluates COD amount, first-time buyer status, and delivery address length.
 */
@Component
public class RulesRiskEvaluator {

    public record RiskEvaluation(BigDecimal probability, String band, String recommendedAction, List<String> reasons, String modelVersion) {}

    public RiskEvaluation evaluate(boolean isCod, BigDecimal codAmount, boolean isFirstTimeBuyer, String addressText) {
        double score = 0.15;
        List<String> reasons = new ArrayList<>();

        if (isCod && codAmount != null && codAmount.compareTo(new BigDecimal("2000")) > 0) {
            score += 0.30;
            reasons.add("COD amount above Rs 2,000");
        }
        if (isFirstTimeBuyer) {
            score += 0.20;
            reasons.add("First-time buyer");
        }
        if (addressText == null || addressText.trim().length() < 20) {
            score += 0.20;
            reasons.add("Short or incomplete delivery address");
        }

        score = Math.min(0.95, score);
        String band;
        String action;
        if (score >= 0.60) {
            band = "red";
            action = "prepaid_nudge";
        } else if (score >= 0.35) {
            band = "amber";
            action = "whatsapp_confirm";
        } else {
            band = "green";
            action = "ship";
        }

        if (reasons.isEmpty()) {
            reasons.add("Low risk order");
        }

        return new RiskEvaluation(
            BigDecimal.valueOf(score),
            band,
            action,
            reasons,
            "rules-v1-phase1"
        );
    }
}
