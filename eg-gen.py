#!/usr/bin/env python3
"""
eg-gen.py — Unified German tariff matrix extractor for vpimon.

Supports three profiles (all monthly gross EUR):
  - TVÖD (alias TVOED): Crawls and parses TVöD Bund 2026 from oeffentlicher-dienst.info
  - IGM: Parses Bavaria (Bayern) Stufe A/B/C from EG-IGM.pdf
  - A:   Parses Besoldungsordnung A Bayern (Stufe 2..11) from EG-A-Bayern.pdf

Emits canonical JSON representing a sparse 2D pay matrix:
  (pay_group x step) -> monthly EUR amount (exact 2-decimal string).
"""

from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
from decimal import Decimal, InvalidOperation
from pathlib import Path
from typing import Any

import requests
from bs4 import BeautifulSoup

DEFAULT_TVOED_URL = (
    "https://oeffentlicher-dienst.info/c/t/rechner/tvoed/bund?id=tvoed-bund-2026&matrix=1"
)
DEFAULT_IGM_PDF = "EG-IGM.pdf"
DEFAULT_A_PDF = "EG-A-Bayern.pdf"

GERMAN_MONTHS = {
    "januar": 1,
    "februar": 2,
    "märz": 3,
    "maerz": 3,
    "april": 4,
    "mai": 5,
    "juni": 6,
    "juli": 7,
    "august": 8,
    "september": 9,
    "oktober": 10,
    "november": 11,
    "dezember": 12,
}


def normalize_profile(raw: str) -> str:
    upper = raw.strip().upper()
    if upper in ("TVÖD", "TVOED"):
        return "TVÖD"
    if upper in ("IGM", "IG-METALL", "IGMETALL"):
        return "IGM"
    if upper == "A":
        return "A"
    raise ValueError(f"Unsupported profile '{raw}'. Expected one of: TVÖD, IGM, A.")


def parse_dmy_date(raw: str) -> str:
    match = re.match(r"^(\d{1,2})\.(\d{1,2})\.(\d{4})$", raw.strip())
    if not match:
        raise ValueError(f"Invalid DD.MM.YYYY date: '{raw}'")
    day, month, year = int(match.group(1)), int(match.group(2)), int(match.group(3))
    return f"{year:04d}-{month:02d}-{day:02d}"


def parse_german_text_date(text: str) -> str:
    match = re.search(
        r"Gültig\s+ab\s+(\d{1,2})\.\s*([A-Za-zÄÖÜäöüß]+)\s+(\d{4})",
        text,
        re.IGNORECASE,
    )
    if not match:
        raise ValueError("Could not locate 'Gültig ab <day>. <Month> <year>' date in PDF.")
    day = int(match.group(1))
    month_name = match.group(2).strip().lower()
    year = int(match.group(3))
    if month_name not in GERMAN_MONTHS:
        raise ValueError(f"Unrecognized German month name: '{match.group(2)}'")
    return f"{year:04d}-{GERMAN_MONTHS[month_name]:02d}-{day:02d}"


def format_decimal(raw: str, german_format: bool) -> str:
    cleaned = raw.strip()
    if german_format:
        cleaned = cleaned.replace(".", "").replace(" ", "").replace(",", ".")
    try:
        value = Decimal(cleaned)
    except InvalidOperation as exc:
        raise ValueError(f"Invalid numeric amount: '{raw}'") from exc
    if value <= 0:
        raise ValueError(f"Amount must be positive: '{raw}'")
    return f"{value.quantize(Decimal('0.01')):.2f}"


def extract_pdf_layout(pdf_path: Path, first_page: int | None = None, last_page: int | None = None) -> str:
    if not pdf_path.is_file():
        raise FileNotFoundError(f"PDF file not found: {pdf_path}")
    cmd = ["pdftotext", "-layout"]
    if first_page is not None:
        cmd.extend(["-f", str(first_page)])
    if last_page is not None:
        cmd.extend(["-l", str(last_page)])
    cmd.extend([str(pdf_path), "-"])
    proc = subprocess.run(cmd, capture_output=True, text=True, check=False)
    if proc.returncode != 0:
        raise RuntimeError(f"pdftotext failed ({proc.returncode}): {proc.stderr.strip()}")
    return proc.stdout


def parse_tvoed_html(html: str, source: str) -> dict[str, Any]:
    soup = BeautifulSoup(html, "lxml")
    page_text = soup.get_text(" ", strip=True)

    validity_match = re.search(
        r"Gültigkeit\s+der\s+Tabelle:\s*(\d{2}\.\d{2}\.\d{4})\s*-\s*(\d{2}\.\d{2}\.\d{4})",
        page_text,
        re.IGNORECASE,
    )
    effective_date = parse_dmy_date(validity_match.group(1)) if validity_match else "2026-05-01"
    valid_until = parse_dmy_date(validity_match.group(2)) if validity_match else None

    target_table = None
    step_headers: list[str] = []
    for table in soup.find_all("table"):
        for tr in table.find_all("tr"):
            cells = [c.get_text(" ", strip=True).replace("\xa0", " ") for c in tr.find_all(["th", "td"])]
            if len(cells) >= 7 and cells[0] == "€" and cells[1:7] == ["1", "2", "3", "4", "5", "6"]:
                target_table = table
                step_headers = cells[1:7]
                break
        if target_table is not None:
            break

    if target_table is None:
        raise ValueError("Could not find TVöD Bund monthly pay matrix table in HTML.")

    raw_groups: list[tuple[str, dict[str, str]]] = []
    for tr in target_table.find_all("tr"):
        cells = [c.get_text(" ", strip=True).replace("\xa0", " ") for c in tr.find_all(["th", "td"])]
        if len(cells) < 2:
            continue
        group_name = re.sub(r"\s+", " ", cells[0]).strip()
        if not re.match(r"^E\s+\d+[a-zÜü]*$", group_name):
            continue
        steps_map: dict[str, str] = {}
        for idx, step_label in enumerate(step_headers):
            cell_idx = idx + 1
            if cell_idx < len(cells) and cells[cell_idx]:
                steps_map[step_label] = format_decimal(cells[cell_idx], german_format=False)
        if steps_map:
            raw_groups.append((group_name, steps_map))

    if not raw_groups:
        raise ValueError("Parsed 0 pay groups from TVöD Bund table.")

    # Web table is descending (E 15Ü .. E 1); reverse to canonical ascending order (E 1 .. E 15Ü)
    raw_groups.reverse()
    groups = [
        {"pay_group": name, "sort_order": idx, "steps": steps_map}
        for idx, (name, steps_map) in enumerate(raw_groups, start=1)
    ]

    return {
        "schema_version": 1,
        "profile": "TVÖD",
        "table_code": "DE_TVOED_BUND",
        "name": "TVöD Bund",
        "country_code": "DE",
        "region": "Bund",
        "currency": "EUR",
        "salary_period": "MONTHLY",
        "effective_date": effective_date,
        "valid_until": valid_until,
        "source": source,
        "steps": step_headers,
        "groups": groups,
    }


def crawl_tvoed(url: str) -> dict[str, Any]:
    response = requests.get(url, timeout=20)
    response.raise_for_status()
    response.encoding = "iso-8859-15"
    return parse_tvoed_html(response.text, source=url)


def parse_igm_bayern_text(layout_text: str, source: str) -> dict[str, Any]:
    date_match = re.search(r"gültig\s+ab\s+(\d{2}\.\d{2}\.\d{4})", layout_text, re.IGNORECASE)
    if not date_match:
        raise ValueError("Could not find 'gültig ab DD.MM.YYYY' in EG-IGM.pdf.")
    effective_date = parse_dmy_date(date_match.group(1))

    lines = layout_text.splitlines()
    header_line = None
    for line in lines:
        if "Stufe A" in line and "Stufe B" in line and "Stufe C" in line:
            header_line = line
            break
    if header_line is None:
        raise ValueError("Could not find Bayern 'Stufe A / Stufe B / Stufe C' header on page 1 of EG-IGM.pdf.")

    # Compute horizontal column boundaries for Bayern's Stufe A, B, C using neighbor headers
    col_markers = [
        ("Grundentgelt", header_line.index("Grundentgelt")),
        ("A", header_line.index("Stufe A")),
        ("B", header_line.index("Stufe B")),
        ("C", header_line.index("Stufe C")),
        ("Eingangsstufe", header_line.index("Eingangsstufe")),
    ]
    centers = [pos + len(lbl) // 2 if lbl not in ("A", "B", "C") else pos + len(f"Stufe {lbl}") // 2 for lbl, pos in col_markers]
    bounds: dict[str, tuple[int, int]] = {}
    for idx, step_key in ((1, "A"), (2, "B"), (3, "C")):
        left = (centers[idx - 1] + centers[idx]) // 2
        right = (centers[idx] + centers[idx + 1]) // 2
        bounds[step_key] = (left, right)

    groups: list[dict[str, Any]] = []
    for line in lines:
        match = re.match(r"^\s*EG\s+(\d+)\b", line)
        if not match:
            continue
        eg_num = int(match.group(1))
        steps_map: dict[str, str] = {}
        for step_key in ("A", "B", "C"):
            left, right = bounds[step_key]
            cell = line[left:right].strip()
            if not cell or cell == "-":
                continue
            amount_match = re.search(r"\d{1,2}\.\d{3},\d{2}", cell)
            if amount_match:
                steps_map[step_key] = format_decimal(amount_match.group(0), german_format=True)
        if steps_map:
            groups.append({"pay_group": f"EG {eg_num}", "sort_order": eg_num, "steps": steps_map})

    if not groups:
        raise ValueError("Parsed 0 Bayern pay groups from EG-IGM.pdf.")

    return {
        "schema_version": 1,
        "profile": "IGM",
        "table_code": "DE_IGM_BAYERN",
        "name": "IG Metall ERA Bayern",
        "country_code": "DE",
        "region": "Bayern",
        "currency": "EUR",
        "salary_period": "MONTHLY",
        "effective_date": effective_date,
        "valid_until": None,
        "source": source,
        "steps": ["A", "B", "C"],
        "groups": groups,
    }


def parse_igm_bayern(pdf_path: Path) -> dict[str, Any]:
    layout_text = extract_pdf_layout(pdf_path, first_page=1, last_page=1)
    return parse_igm_bayern_text(layout_text, source=pdf_path.name)


def parse_besoldung_a_bayern_text(layout_text: str, source: str) -> dict[str, Any]:
    effective_date = parse_german_text_date(layout_text)
    lines = layout_text.splitlines()

    step_header_line = None
    for line in lines:
        tokens = line.split()
        if tokens == [str(n) for n in range(2, 12)]:
            step_header_line = line
            break
    if step_header_line is None:
        raise ValueError("Could not find step header line (2..11) in EG-A-Bayern.pdf.")

    step_centers: list[tuple[str, float]] = []
    for match in re.finditer(r"\b(\d{1,2})\b", step_header_line):
        step_centers.append((match.group(1), (match.start() + match.end()) / 2.0))

    groups: list[dict[str, Any]] = []
    for line in lines:
        group_match = re.match(r"^\s*A\s*(\d+)\b", line)
        if not group_match:
            continue
        a_num = int(group_match.group(1))
        steps_map: dict[str, str] = {}
        for amt_match in re.finditer(r"\d{1,2}\s+\d{3},\d{2}", line):
            amt_center = (amt_match.start() + amt_match.end()) / 2.0
            nearest_step = min(step_centers, key=lambda sc: abs(sc[1] - amt_center))[0]
            steps_map[nearest_step] = format_decimal(amt_match.group(0), german_format=True)
        if steps_map:
            groups.append({"pay_group": f"A {a_num}", "sort_order": a_num, "steps": steps_map})

    if not groups:
        raise ValueError("Parsed 0 pay groups from EG-A-Bayern.pdf.")

    return {
        "schema_version": 1,
        "profile": "A",
        "table_code": "DE_A_BAYERN",
        "name": "Besoldungsordnung A Bayern",
        "country_code": "DE",
        "region": "Bayern",
        "currency": "EUR",
        "salary_period": "MONTHLY",
        "effective_date": effective_date,
        "valid_until": None,
        "source": source,
        "steps": [step for step, _ in step_centers],
        "groups": groups,
    }


def parse_besoldung_a_bayern(pdf_path: Path) -> dict[str, Any]:
    layout_text = extract_pdf_layout(pdf_path)
    return parse_besoldung_a_bayern_text(layout_text, source=pdf_path.name)


def generate(profile: str, url: str = DEFAULT_TVOED_URL, pdf: str | None = None) -> dict[str, Any]:
    normalized = normalize_profile(profile)
    if normalized == "TVÖD":
        return crawl_tvoed(url)
    if normalized == "IGM":
        return parse_igm_bayern(Path(pdf or DEFAULT_IGM_PDF))
    return parse_besoldung_a_bayern(Path(pdf or DEFAULT_A_PDF))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Extract TVÖD Bund, IG Metall Bayern, or Besoldungsordnung A Bayern monthly tariff tables into canonical JSON."
    )
    parser.add_argument(
        "profile",
        help="Tariff profile to extract: TVÖD (or TVOED), IGM, or A.",
    )
    parser.add_argument(
        "--url",
        default=DEFAULT_TVOED_URL,
        help=f"Source URL for TVÖD profile (default: {DEFAULT_TVOED_URL}).",
    )
    parser.add_argument(
        "--pdf",
        default=None,
        help="Override PDF file path for IGM (default: EG-IGM.pdf) or A (default: EG-A-Bayern.pdf).",
    )
    parser.add_argument(
        "-o",
        "--output",
        default=None,
        help="Output JSON file path (default: stdout).",
    )
    args = parser.parse_args(argv)

    data = generate(args.profile, url=args.url, pdf=args.pdf)
    rendered = json.dumps(data, indent=2, ensure_ascii=False) + "\n"

    if args.output:
        out_path = Path(args.output)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(rendered, encoding="utf-8")
    else:
        sys.stdout.write(rendered)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
