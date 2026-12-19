"""
Phase 2 ML Training Pipeline for Returnless RTO Risk Prediction.
- Strictly TIME-BASED train/val/test split (70% / 15% / 15%) to prevent future leakage.
- Hierarchical target encoding with shrinkage for sparse pincodes and cold-start customers (fit on train ONLY).
- LightGBM classifier + isotonic calibration (fit on val ONLY).
- Cost-based decision policy & profit curve.
- Fairness audit across cities/regions.
- Exports real metrics to ml-service/models/metrics.json and model artifact to ml-service/models/model_bundle.pkl.
"""

import json
import pickle
from pathlib import Path

import lightgbm as lgb
import numpy as np
import pandas as pd
import shap
from sklearn.isotonic import IsotonicRegression
from sklearn.metrics import average_precision_score, brier_score_loss, roc_auc_score

REPO_ROOT = Path(__file__).resolve().parents[2]
DATA_PATH = REPO_ROOT / "data-gen" / "out" / "orders.csv"
MODELS_DIR = REPO_ROOT / "ml-service" / "models"


def compute_ece(y_true: np.ndarray, y_prob: np.ndarray, n_bins: int = 10) -> float:
    bins = np.linspace(0.0, 1.0, n_bins + 1)
    ece = 0.0
    n = len(y_true)
    for i in range(n_bins):
        mask = (y_prob >= bins[i]) & (y_prob < bins[i + 1] if i < n_bins - 1 else y_prob <= bins[i + 1])
        if mask.sum() > 0:
            ece += (mask.sum() / n) * abs(y_true[mask].mean() - y_prob[mask].mean())
    return float(ece)


def fit_shrinkage_encoding(series: pd.Series, target: pd.Series, global_mean: float, m: float = 20.0) -> dict[str, float]:
    stats = pd.DataFrame({"key": series, "y": target}).groupby("key")["y"].agg(["count", "sum"])
    encoded = (stats["sum"] + m * global_mean) / (stats["count"] + m)
    return encoded.to_dict()


def build_features(df: pd.DataFrame, pin_map: dict[str, float], cust_map: dict[str, float], global_mean: float) -> pd.DataFrame:
    out = pd.DataFrame(index=df.index)
    out["is_cod"] = df["is_cod"].astype(float)
    out["cod_amount"] = df["cod_amount"].astype(float)
    out["is_first_time_buyer"] = df["is_first_time_buyer"].astype(float)
    out["order_hour"] = df["order_hour"].astype(float)
    out["is_late_night"] = ((df["order_hour"] >= 23) | (df["order_hour"] <= 4)).astype(float)
    out["address_len"] = df["address_len"].astype(float)
    out["is_short_address"] = (df["address_len"] < 22).astype(float)
    out["bad_pincode"] = df["bad_pincode"].astype(float)
    out["pincode_te"] = df["pincode"].astype(str).map(pin_map).fillna(global_mean)
    out["customer_te"] = df["customer_id"].astype(str).map(cust_map).fillna(global_mean)
    return out


def compute_profit_curve(y_true: np.ndarray, y_prob: np.ndarray) -> dict:
    # Seller economics (Rs per order)
    reverse_shipping_loss = 180.0   # avoided if RTO prevented
    intervention_cost = 4.0         # WhatsApp confirmation / nudge cost
    prevent_prob = 0.35             # assumed share of flagged RTOs converted/prevented
    lost_margin_fp = 8.0            # small friction cost on false-positive customers

    thresholds = np.linspace(0.10, 0.90, 17)
    curve = []
    best = {"threshold": 0.50, "net_savings_per_1k": -1e9}

    for thr in thresholds:
        flagged = y_prob >= thr
        tp = int((flagged & (y_true == 1)).sum())
        fp = int((flagged & (y_true == 0)).sum())
        savings = tp * prevent_prob * reverse_shipping_loss - flagged.sum() * intervention_cost - fp * lost_margin_fp
        savings_per_1k = float(savings / max(1, len(y_true)) * 1000.0)
        point = {"threshold": round(float(thr), 2), "flagged_rate": round(float(flagged.mean()), 4), "net_savings_per_1k": round(savings_per_1k, 2)}
        curve.append(point)
        if savings_per_1k > best["net_savings_per_1k"]:
            best = point
    return {"best_point": best, "curve": curve}


def main() -> None:
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    df = pd.read_csv(DATA_PATH)
    df["created_at"] = pd.to_datetime(df["created_at"])
    df = df.sort_values("created_at").reset_index(drop=True)

    # Strictly chronological split: 70% train, 15% val, 15% test
    n = len(df)
    train_end = int(n * 0.70)
    val_end = int(n * 0.85)
    train_df = df.iloc[:train_end].copy()
    val_df = df.iloc[train_end:val_end].copy()
    test_df = df.iloc[val_end:].copy()

    global_mean = float(train_df["is_rto"].mean())
    pin_map = fit_shrinkage_encoding(train_df["pincode"].astype(str), train_df["is_rto"], global_mean, m=25.0)
    cust_map = fit_shrinkage_encoding(train_df["customer_id"].astype(str), train_df["is_rto"], global_mean, m=10.0)

    X_train = build_features(train_df, pin_map, cust_map, global_mean)
    y_train = train_df["is_rto"].values
    X_val = build_features(val_df, pin_map, cust_map, global_mean)
    y_val = val_df["is_rto"].values
    X_test = build_features(test_df, pin_map, cust_map, global_mean)
    y_test = test_df["is_rto"].values

    # Naive baseline: predict train global mean for everyone
    naive_prob = np.full_like(y_test, fill_value=global_mean, dtype=float)
    naive_pr_auc = float(average_precision_score(y_test, naive_prob))
    naive_brier = float(brier_score_loss(y_test, naive_prob))

    # LightGBM model
    model = lgb.LGBMClassifier(
        n_estimators=250,
        learning_rate=0.05,
        num_leaves=31,
        subsample_for_bin=50000,
        random_state=42,
        verbose=-1,
    )
    model.fit(X_train, y_train)

    val_raw = model.predict_proba(X_val)[:, 1]
    test_raw = model.predict_proba(X_test)[:, 1]

    # Isotonic calibration on validation split only
    iso = IsotonicRegression(out_of_bounds="clip")
    iso.fit(val_raw, y_val)
    test_cal = iso.predict(test_raw)

    raw_pr_auc = float(average_precision_score(y_test, test_raw))
    cal_pr_auc = float(average_precision_score(y_test, test_cal))
    raw_roc_auc = float(roc_auc_score(y_test, test_raw))
    cal_roc_auc = float(roc_auc_score(y_test, test_cal))
    raw_brier = float(brier_score_loss(y_test, test_raw))
    cal_brier = float(brier_score_loss(y_test, test_cal))
    raw_ece = compute_ece(y_test, test_raw)
    cal_ece = compute_ece(y_test, test_cal)

    # Profit curve & decision thresholds
    profit = compute_profit_curve(y_test, test_cal)

    # SHAP feature importance summary on a sample
    explainer = shap.TreeExplainer(model)
    sample = X_test.iloc[:500]
    shap_vals = explainer.shap_values(sample)
    if isinstance(shap_vals, list):
        shap_vals = shap_vals[1]
    mean_abs_shap = {
        col: round(float(np.abs(shap_vals[:, idx]).mean()), 5)
        for idx, col in enumerate(X_test.columns)
    }

    # Fairness audit by city (mean predicted risk vs actual RTO rate & FPR at 0.5)
    audit_df = test_df[["city", "is_rto"]].copy()
    audit_df["pred_prob"] = test_cal
    audit_df["pred_flag"] = (test_cal >= 0.50).astype(int)
    fairness_by_city = {}
    for city, grp in audit_df.groupby("city"):
        neg = grp[grp["is_rto"] == 0]
        fpr = float(neg["pred_flag"].mean()) if len(neg) > 0 else 0.0
        fairness_by_city[str(city)] = {
            "count": int(len(grp)),
            "actual_rto_rate": round(float(grp["is_rto"].mean()), 4),
            "mean_pred_prob": round(float(grp["pred_prob"].mean()), 4),
            "fpr_at_0_5": round(fpr, 4),
        }

    bundle = {
        "model": model,
        "calibrator": iso,
        "pin_map": pin_map,
        "cust_map": cust_map,
        "global_mean": global_mean,
        "feature_cols": list(X_train.columns),
        "model_version": "lgbm-iso-v1",
    }
    with (MODELS_DIR / "model_bundle.pkl").open("wb") as f:
        pickle.dump(bundle, f)

    metrics = {
        "dataset": {
            "total_orders": n,
            "train_orders": len(train_df),
            "val_orders": len(val_df),
            "test_orders": len(test_df),
            "train_rto_rate": round(global_mean, 4),
            "test_rto_rate": round(float(y_test.mean()), 4),
        },
        "naive_baseline": {
            "pr_auc": round(naive_pr_auc, 4),
            "brier": round(naive_brier, 4),
        },
        "lightgbm_raw": {
            "pr_auc": round(raw_pr_auc, 4),
            "roc_auc": round(raw_roc_auc, 4),
            "brier": round(raw_brier, 4),
            "ece": round(raw_ece, 4),
        },
        "lightgbm_calibrated": {
            "pr_auc": round(cal_pr_auc, 4),
            "roc_auc": round(cal_roc_auc, 4),
            "brier": round(cal_brier, 4),
            "ece": round(cal_ece, 4),
        },
        "shap_mean_abs": dict(sorted(mean_abs_shap.items(), key=lambda x: x[1], reverse=True)),
        "profit_curve": profit,
        "fairness_by_city": fairness_by_city,
    }
    with (MODELS_DIR / "metrics.json").open("w", encoding="utf-8") as f:
        json.dump(metrics, f, indent=2)

    print(json.dumps({
        "naive_baseline": metrics["naive_baseline"],
        "lightgbm_raw": metrics["lightgbm_raw"],
        "lightgbm_calibrated": metrics["lightgbm_calibrated"],
        "best_profit_point": profit["best_point"],
    }, indent=2))


if __name__ == "__main__":
    main()
