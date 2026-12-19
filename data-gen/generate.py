"""
Seeded, reproducible synthetic data generator for Returnless.
Produces 50,000 realistic Indian COD/prepaid e-commerce orders with:
- Indian addresses (landmarks, Hinglish phrasing, abbreviations like opp/nr/rd, occasional wrong pincodes)
- Customers (first-time vs repeat)
- Courier event sequences (picked up -> in transit -> out for delivery -> NDR -> delivered / RTO)
- Correlated RTO outcomes (COD value, pincode risk, new customer, address quality, time of day)

NOTE: All data is synthetic.
"""

import argparse
import csv
import json
import math
import os
import random
from datetime import datetime, timedelta, timezone
from pathlib import Path

CITIES = [
    ("Mumbai", "400001", 0.14),
    ("Delhi", "110001", 0.22),
    ("Bengaluru", "560001", 0.12),
    ("Hyderabad", "500001", 0.15),
    ("Pune", "411001", 0.13),
    ("Jaipur", "302001", 0.26),
    ("Lucknow", "226001", 0.28),
    ("Patna", "800001", 0.34),
    ("Indore", "452001", 0.19),
    ("Ahmedabad", "380001", 0.16),
    ("Kolkata", "700001", 0.21),
    ("Chennai", "600001", 0.11),
]

LANDMARKS = [
    "opp SBI bank",
    "nr Metro station",
    "behind Hanuman mandir",
    "opp Shivani medical store",
    "nr chai tapri, main rd",
    "school ke samne",
    "bus stand ke paas",
    "opp HP petrol pump",
    "nr water tank, phase 2",
    "",
]

LOCALITIES = [
    "MG Rd", "Station Rd", "Sector 14", "Indira Nagar", "Gandhi Chowk",
    "Civil Lines", "Rajendra Nagar", "Shanti Colony", "Model Town", "Nehru Marg",
]

HOUSE_FORMATS = [
    "H.No {n}, {loc}, {lm}",
    "Flat {n}B, {loc}, {lm}",
    "{n}/{m}, {loc} {lm}",
    "Plot {n}, {lm}, {loc}",
    "Shop {n}, {loc}",
    "{loc} near {n}",  # short / lower quality
]

NDR_REASONS = [
    "CUSTOMER_UNAVAILABLE",
    "ADDRESS_INCOMPLETE",
    "CUSTOMER_REFUSED",
    "PHONE_UNREACHABLE",
    "RESCHEDULE_REQUESTED",
]


def sigmoid(x: float) -> float:
    return 1.0 / (1.0 + math.exp(-x))


def make_address(rng: random.Random, city: str, pincode: str) -> tuple[str, str, bool]:
    bad_pincode = rng.random() < 0.08
    actual_pin = str(rng.randint(100000, 999999)) if bad_pincode else pincode
    fmt = rng.choice(HOUSE_FORMATS)
    loc = rng.choice(LOCALITIES)
    lm = rng.choice(LANDMARKS)
    addr = fmt.format(n=rng.randint(1, 450), m=rng.randint(1, 12), loc=loc, lm=lm)
    addr = " ".join(addr.split()).strip(", ")
    if rng.random() < 0.07:
        addr = loc  # intentionally short/incomplete address
    else:
        addr = f"{addr}, {city} - {actual_pin}"
    return addr, actual_pin, bad_pincode


def build_courier_events(rng: random.Random, order_id: str, created_at: datetime, is_rto: bool) -> list[dict]:
    events = [
        {"order_id": order_id, "seq": 1, "state": "CONFIRMED", "ndr_reason": None,
         "ts": (created_at + timedelta(hours=1)).isoformat()},
        {"order_id": order_id, "seq": 2, "state": "SHIPPED", "ndr_reason": None,
         "ts": (created_at + timedelta(hours=rng.randint(6, 24))).isoformat()},
    ]
    attempt_ts = created_at + timedelta(days=rng.randint(2, 5))
    had_ndr = is_rto or (rng.random() < 0.18)
    if had_ndr:
        reason = rng.choice(NDR_REASONS)
        events.append({"order_id": order_id, "seq": 3, "state": "ATTEMPTED", "ndr_reason": reason,
                       "ts": attempt_ts.isoformat()})
        final_ts = attempt_ts + timedelta(days=rng.randint(1, 3))
    else:
        final_ts = attempt_ts
    events.append({
        "order_id": order_id,
        "seq": 4 if had_ndr else 3,
        "state": "RTO" if is_rto else "DELIVERED",
        "ndr_reason": None,
        "ts": final_ts.isoformat(),
    })
    return events


def generate(num_orders: int, seed: int, out_dir: Path) -> dict:
    rng = random.Random(seed)
    out_dir.mkdir(parents=True, exist_ok=True)
    orders_path = out_dir / "orders.csv"
    events_path = out_dir / "courier_events.jsonl"

    start = datetime(2026, 7, 1, tzinfo=timezone.utc)
    rto_count = 0

    with orders_path.open("w", newline="", encoding="utf-8") as f_ord, \
         events_path.open("w", encoding="utf-8") as f_evt:
        writer = csv.DictWriter(f_ord, fieldnames=[
            "order_id", "customer_id", "created_at", "order_hour", "is_cod",
            "cod_amount", "is_first_time_buyer", "city", "pincode", "bad_pincode",
            "address_text", "address_len", "is_rto",
        ])
        writer.writeheader()

        for i in range(num_orders):
            order_id = f"ORD-{i+1:06d}"
            customer_id = f"CUST-{rng.randint(1, max(1, num_orders // 2)):06d}"
            created_at = start + timedelta(minutes=rng.randint(0, 150 * 24 * 60))
            order_hour = created_at.hour
            is_cod = rng.random() < 0.68
            cod_amount = round(rng.uniform(299, 4999), 2) if is_cod else 0.0
            is_first_time = rng.random() < 0.55
            city, pin, pin_risk = rng.choice(CITIES)
            address_text, actual_pin, bad_pincode = make_address(rng, city, pin)
            addr_len = len(address_text)

            # Log-odds model for believable RTO correlations
            logit = -2.2
            logit += 1.1 if is_cod else -1.5
            logit += 0.6 if (is_cod and cod_amount > 2000) else 0.0
            logit += 0.65 if is_first_time else -0.35
            logit += (pin_risk - 0.16) * 5.0
            logit += 0.9 if bad_pincode else 0.0
            logit += 0.8 if addr_len < 22 else 0.0
            logit += 0.35 if (order_hour >= 23 or order_hour <= 4) else 0.0
            is_rto = rng.random() < sigmoid(logit)
            if is_rto:
                rto_count += 1

            writer.writerow({
                "order_id": order_id,
                "customer_id": customer_id,
                "created_at": created_at.isoformat(),
                "order_hour": order_hour,
                "is_cod": int(is_cod),
                "cod_amount": cod_amount,
                "is_first_time_buyer": int(is_first_time),
                "city": city,
                "pincode": actual_pin,
                "bad_pincode": int(bad_pincode),
                "address_text": address_text,
                "address_len": addr_len,
                "is_rto": int(is_rto),
            })

            for evt in build_courier_events(rng, order_id, created_at, is_rto):
                f_evt.write(json.dumps(evt) + "\n")

    return {
        "orders": num_orders,
        "seed": seed,
        "rto_count": rto_count,
        "rto_rate": round(rto_count / num_orders, 4),
        "orders_path": str(orders_path),
        "events_path": str(events_path),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--orders", type=int, default=50000)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--out", type=str, default=os.path.join(os.path.dirname(__file__), "out"))
    args = parser.parse_args()
    summary = generate(args.orders, args.seed, Path(args.out))
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
