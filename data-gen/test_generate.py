import csv
from pathlib import Path
from generate import generate


def test_generator_is_deterministic_and_correlated(tmp_path: Path):
    s1 = generate(500, 123, tmp_path / "run1")
    s2 = generate(500, 123, tmp_path / "run2")
    assert s1["rto_count"] == s2["rto_count"]
    assert s1["orders"] == 500
    assert 0.05 < s1["rto_rate"] < 0.70

    with (tmp_path / "run1" / "orders.csv").open(encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    assert len(rows) == 500
    cod_rto = sum(int(r["is_rto"]) for r in rows if r["is_cod"] == "1") / max(1, sum(1 for r in rows if r["is_cod"] == "1"))
    prepaid_rto = sum(int(r["is_rto"]) for r in rows if r["is_cod"] == "0") / max(1, sum(1 for r in rows if r["is_cod"] == "0"))
    assert cod_rto > prepaid_rto
