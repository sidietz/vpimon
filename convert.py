#!/usr/bin/env python3
"""
convert.py — Converts one or more canonical tariff JSON files produced by eg-gen.py
into two normalized UTF-8 CSV files for vpimon's tariff_table / tariff_entry / tariff_step schema:

  1. tariff-tables.csv
  2. tariff-steps.csv
"""

from __future__ import annotations

import argparse
import csv
import json
from decimal import Decimal
from pathlib import Path
from typing import Any

TABLES_HEADER = [
    "table_code",
    "profile",
    "name",
    "region",
    "country_code",
    "currency",
    "salary_period",
    "additional_compensation_type",
    "additional_compensation_value",
    "additional_compensation_label",
    "source",
]

STEPS_HEADER = [
    "table_code",
    "pay_group",
    "group_sort_order",
    "step",
    "step_sort_order",
    "effective_date",
    "valid_until",
    "amount",
]


def convert_json_datasets(
    datasets: list[dict[str, Any]],
    out_dir: Path,
    additional_type: str = "EXTRA_MONTHS",
    additional_value: str = "1.00",
    additional_label: str = "13th month salary",
) -> tuple[Path, Path]:
    out_dir.mkdir(parents=True, exist_ok=True)
    tables_path = out_dir / "tariff-tables.csv"
    steps_path = out_dir / "tariff-steps.csv"

    seen_tables: dict[str, dict[str, Any]] = {}
    step_rows: list[list[Any]] = []
    norm_add_val = f"{Decimal(additional_value).quantize(Decimal('0.01')):.2f}"

    for dataset in datasets:
        table_code = dataset["table_code"]
        seen_tables[table_code] = {
            "table_code": table_code,
            "profile": dataset["profile"],
            "name": dataset["name"],
            "region": dataset["region"],
            "country_code": dataset.get("country_code", "DE"),
            "currency": dataset.get("currency", "EUR"),
            "salary_period": dataset.get("salary_period", "MONTHLY"),
            "additional_compensation_type": additional_type,
            "additional_compensation_value": norm_add_val,
            "additional_compensation_label": additional_label if additional_type != "NONE" else "",
            "source": dataset.get("source", ""),
        }

        step_order_map = {step: idx for idx, step in enumerate(dataset.get("steps", []), start=1)}
        effective_date = dataset["effective_date"]
        valid_until = dataset.get("valid_until") or ""

        for group in dataset.get("groups", []):
            pay_group = group["pay_group"]
            group_sort = int(group["sort_order"])
            for step_label, amount in group.get("steps", {}).items():
                step_sort = step_order_map.get(step_label, 999)
                step_rows.append(
                    [
                        table_code,
                        pay_group,
                        group_sort,
                        step_label,
                        step_sort,
                        effective_date,
                        valid_until,
                        f"{Decimal(str(amount)).quantize(Decimal('0.01')):.2f}",
                    ]
                )

    with tables_path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(TABLES_HEADER)
        for tbl in seen_tables.values():
            writer.writerow([tbl[col] for col in TABLES_HEADER])

    with steps_path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(STEPS_HEADER)
        for row in step_rows:
            writer.writerow(row)

    return tables_path, steps_path


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Convert canonical eg-gen.py JSON files into normalized tariff-tables.csv and tariff-steps.csv."
    )
    parser.add_argument(
        "inputs",
        nargs="+",
        help="One or more canonical tariff JSON files produced by eg-gen.py.",
    )
    parser.add_argument(
        "--out-dir",
        default="src/main/resources/data",
        help="Output directory for tariff-tables.csv and tariff-steps.csv (default: src/main/resources/data).",
    )
    parser.add_argument(
        "--additional-type",
        default="EXTRA_MONTHS",
        choices=["NONE", "EXTRA_MONTHS", "PERCENT_OF_BASE", "FIXED_ANNUAL_EUR"],
        help="Default additional_compensation_type for generated tariff tables (default: EXTRA_MONTHS).",
    )
    parser.add_argument(
        "--additional-value",
        default="1.00",
        help="Default additional_compensation_value (default: 1.00).",
    )
    parser.add_argument(
        "--additional-label",
        default="13th month salary",
        help="Default additional_compensation_label (default: '13th month salary').",
    )
    args = parser.parse_args(argv)

    datasets = [json.loads(Path(p).read_text(encoding="utf-8")) for p in args.inputs]
    tables_path, steps_path = convert_json_datasets(
        datasets,
        out_dir=Path(args.out_dir),
        additional_type=args.additional_type,
        additional_value=args.additional_value,
        additional_label=args.additional_label,
    )
    print(f"Wrote {tables_path} and {steps_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
