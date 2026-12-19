"""
Webhook replayer: fires HMAC-signed Shopify order/create events at the Returnless backend.
"""

import argparse
import base64
import csv
import hashlib
import hmac
import json
import time
import urllib.request
from pathlib import Path


def sign_shopify(body: bytes, secret: str) -> str:
    digest = hmac.new(secret.encode("utf-8"), body, hashlib.sha256).digest()
    return base64.b64encode(digest).decode("utf-8")


def replay(orders_csv: Path, base_url: str, store_id: str, secret: str, limit: int) -> None:
    url = f"{base_url.rstrip('/')}/webhooks/shopify/{store_id}"
    sent = 0
    with orders_csv.open("r", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if sent >= limit:
                break
            payload = json.dumps({
                "id": row["order_id"],
                "total_price": row["cod_amount"],
                "cod": bool(int(row["is_cod"])),
                "first_time_buyer": bool(int(row["is_first_time_buyer"])),
                "shipping_address": {
                    "address1": row["address_text"],
                    "city": row["city"],
                    "zip": row["pincode"],
                },
            }).encode("utf-8")
            req = urllib.request.Request(
                url,
                data=payload,
                method="POST",
                headers={
                    "Content-Type": "application/json",
                    "X-Shopify-Hmac-Sha256": sign_shopify(payload, secret),
                    "X-Shopify-Webhook-Id": f"replay-{row['order_id']}",
                    "X-Shopify-Topic": "orders/create",
                    "X-Webhook-Timestamp": str(int(time.time())),
                },
            )
            with urllib.request.urlopen(req, timeout=5) as resp:
                resp.read()
            sent += 1
    print(f"Replayed {sent} signed webhooks to {url}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--orders", type=str, required=True)
    parser.add_argument("--url", type=str, default="http://localhost:8080")
    parser.add_argument("--store-id", type=str, default="00000000-0000-0000-0000-000000000001")
    parser.add_argument("--secret", type=str, default="dev_shopify_secret")
    parser.add_argument("--limit", type=int, default=20)
    args = parser.parse_args()
    replay(Path(args.orders), args.url, args.store_id, args.secret, args.limit)


if __name__ == "__main__":
    main()
