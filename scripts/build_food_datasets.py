#!/usr/bin/env python3
"""
Downloads and normalizes open clinical food composition datasets for Sunkita:
  - IFCT 2017 (Indian Food Composition Tables via @ifct2017/compositions CSV)
  - Anuvaad INDB 2024 (Indian Nutrient Databank Excel workbook)
  - UK CoFID 2021 (Composition of Foods Integrated Dataset Excel workbook)

Outputs compact JSON packs plus datasets-manifest.json with SHA-256 checksums.
Each upstream source fails softly (with optional fallback to previously published
Pages dataset packs) so temporary server downtime never breaks APK deployment.
"""

from __future__ import annotations

import argparse
import csv
import datetime
import hashlib
import io
import json
import math
import pathlib
import re
import sys
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
from typing import Any, Dict, List, Optional, Tuple

USER_AGENT = "Sunkita-Dataset-Builder/1.0 (+https://github.com)"
MAX_BYTES = 25 * 1024 * 1024


def fetch_bytes(url: str, timeout: int = 30) -> bytes:
    if not url.lower().startswith("https://"):
        raise ValueError(f"Refusing non-HTTPS URL: {url}")
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        if resp.status < 200 or resp.status >= 300:
            raise RuntimeError(f"HTTP {resp.status} for {url}")
        data = resp.read(MAX_BYTES + 1)
        if len(data) > MAX_BYTES:
            raise RuntimeError(f"Response exceeded {MAX_BYTES} bytes for {url}")
        return data


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def parse_num(val: Any) -> float:
    if val is None:
        return 0.0
    if isinstance(val, (int, float)):
        return float(val) if math.isfinite(val) and val >= 0 else 0.0
    s = str(val).strip().lower()
    if s in {"", "n", "tr", "trace", "-", "—", "na", "n/a", "null", "nd", "*"}:
        return 0.0
    s = s.replace(",", "").replace("<", "").strip()
    try:
        n = float(s)
        return n if math.isfinite(n) and n >= 0 else 0.0
    except ValueError:
        return 0.0


def round1(val: float) -> float:
    return round(val, 1)


def is_valid_item(item: Dict[str, Any]) -> bool:
    name = str(item.get("name", "")).strip()
    if not name:
        return False
    kcal = float(item.get("kcalPer100g", 0.0))
    carbs = float(item.get("carbsPer100g", 0.0))
    protein = float(item.get("proteinPer100g", 0.0))
    fat = float(item.get("fatPer100g", 0.0))
    fibre = float(item.get("fibrePer100g", 0.0))
    na = float(item.get("sodiumMgPer100g", 0.0))
    k = float(item.get("potassiumMgPer100g", 0.0))
    vals = [kcal, carbs, protein, fat, fibre, na, k]
    if any(not math.isfinite(v) or v < 0 for v in vals):
        return False
    return (
        kcal <= 960.0
        and carbs <= 105.0
        and protein <= 105.0
        and fat <= 105.0
        and fibre <= 105.0
        and na <= 50000.0
        and k <= 50000.0
    )


def infer_state(name: str, default: str = "RAW") -> str:
    lower = name.lower()
    raw_words = ("raw", "uncooked", "dry", "flour", "whole grain", "seed")
    cooked_words = (
        "cooked", "boiled", "steamed", "baked", "fried", "roasted", "grilled",
        "stewed", "braised", "sauteed", "poached", "dal", "sabzi", "curry",
        "khichdi", "sambar", "idli", "dosa", "roti", "phulka", "chapati",
        "paratha", "upma", "poha", "soup",
    )
    if any(w in lower for w in raw_words):
        return "RAW"
    if any(w in lower for w in cooked_words):
        return "COOKED"
    return default


def build_ifct2017() -> Tuple[List[Dict[str, Any]], str]:
    urls = [
        "https://cdn.jsdelivr.net/npm/@ifct2017/compositions/index.csv",
        "https://unpkg.com/@ifct2017/compositions/index.csv",
    ]
    raw_bytes = None
    last_err = None
    for u in urls:
        try:
            raw_bytes = fetch_bytes(u)
            break
        except Exception as e:
            last_err = e
    if raw_bytes is None:
        raise RuntimeError(f"Failed to download IFCT 2017 CSV: {last_err}")

    text = raw_bytes.decode("utf-8-sig", errors="replace")
    reader = csv.DictReader(io.StringIO(text))
    items: List[Dict[str, Any]] = []
    seen = set()

    for idx, row in enumerate(reader):
        norm = {}
        for k, v in row.items():
            if k is None:
                continue
            raw_k = str(k).strip().lower()
            norm[raw_k] = v
            if ";" in raw_k:
                norm[raw_k.split(";")[-1].strip()] = v
        code = str(norm.get("code") or norm.get("food_code") or f"ifct_{idx + 1}").strip()
        name = str(norm.get("name") or norm.get("food_name") or "").strip()
        if not name or code in seen:
            continue
        seen.add(code)

        # @ifct2017/compositions reports enerc in kJ per 100g edible portion.
        raw_enerc = parse_num(norm.get("enerc"))
        kcal = raw_enerc / 4.184 if raw_enerc > 0 else parse_num(norm.get("energy_kcal"))
        if kcal > 960.0 and raw_enerc > 960.0:
            kcal = raw_enerc / 4.184

        # @ifct2017/compositions reports na and k in grams per 100g edible portion.
        na_raw = parse_num(norm.get("na"))
        k_raw = parse_num(norm.get("k"))
        if norm.get("na") is not None:
            na = na_raw * 1000.0
        else:
            na = parse_num(norm.get("sodium_mg"))
        if norm.get("k") is not None:
            k = k_raw * 1000.0
        else:
            k = parse_num(norm.get("potassium_mg"))
        aliases = " ".join(
            str(norm.get(col) or "").strip()
            for col in ("scie", "lang", "grup", "regn")
        ).strip()

        item = {
            "externalId": code,
            "name": name,
            "aliases": aliases,
            "source": "IFCT 2017",
            "state": "RAW",
            "kcalPer100g": round1(kcal),
            "carbsPer100g": round1(parse_num(norm.get("choavldf") or norm.get("carb_g"))),
            "proteinPer100g": round1(parse_num(norm.get("protcnt") or norm.get("protein_g"))),
            "fatPer100g": round1(parse_num(norm.get("fatce") or norm.get("fat_g"))),
            "fibrePer100g": round1(parse_num(norm.get("fibtg") or norm.get("fibre_g"))),
            "sodiumMgPer100g": round1(na),
            "potassiumMgPer100g": round1(k),
            "defaultMeasureLabel": "100 g raw",
            "defaultMeasureGrams": 100.0,
        }
        if is_valid_item(item):
            items.append(item)

    if not items:
        raise RuntimeError("IFCT 2017 CSV parsed 0 valid items")
    return items, "2017.1"


def find_col(headers: List[str], *candidates: str) -> Optional[int]:
    lowered = [h.strip().lower() for h in headers]
    for cand in candidates:
        c = cand.lower()
        for idx, h in enumerate(lowered):
            if h == c:
                return idx
    for cand in candidates:
        c = cand.lower()
        for idx, h in enumerate(lowered):
            if c in h:
                return idx
    return None


def _col_letters_to_index(ref: str) -> int:
    col = 0
    for ch in ref:
        if "A" <= ch <= "Z":
            col = col * 26 + (ord(ch) - ord("A") + 1)
        elif "a" <= ch <= "z":
            col = col * 26 + (ord(ch) - ord("a") + 1)
        else:
            break
    return max(0, col - 1)


def _read_xlsx_stdlib(xlsx_bytes: bytes) -> Dict[str, List[Tuple[Any, ...]]]:
    ns_main = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
    ns_rel = "{http://schemas.openxmlformats.org/officeDocument/2006/relationships}"
    result: Dict[str, List[Tuple[Any, ...]]] = {}

    with zipfile.ZipFile(io.BytesIO(xlsx_bytes)) as zf:
        shared_strings: List[str] = []
        if "xl/sharedStrings.xml" in zf.namelist():
            root = ET.fromstring(zf.read("xl/sharedStrings.xml"))
            for si in root.iter(f"{ns_main}si"):
                parts = [t.text or "" for t in si.iter(f"{ns_main}t")]
                shared_strings.append("".join(parts))

        rels_map: Dict[str, str] = {}
        if "xl/_rels/workbook.xml.rels" in zf.namelist():
            r_root = ET.fromstring(zf.read("xl/_rels/workbook.xml.rels"))
            for rel in r_root:
                rid = rel.attrib.get("Id", "")
                target = rel.attrib.get("Target", "").lstrip("/")
                if not target.startswith("xl/"):
                    target = f"xl/{target}"
                rels_map[rid] = target

        wb_root = ET.fromstring(zf.read("xl/workbook.xml"))
        sheet_entries: List[Tuple[str, str]] = []
        for sheet in wb_root.iter(f"{ns_main}sheet"):
            name = sheet.attrib.get("name", "")
            rid = sheet.attrib.get(f"{ns_rel}id", "")
            target = rels_map.get(rid, "")
            if name and target in zf.namelist():
                sheet_entries.append((name, target))

        for sheet_name, target in sheet_entries:
            rows: List[Tuple[Any, ...]] = []
            with zf.open(target) as sf:
                for event, elem in ET.iterparse(sf, events=("end",)):
                    if elem.tag == f"{ns_main}row":
                        row_map: Dict[int, Any] = {}
                        max_col = -1
                        for c in elem.findall(f"{ns_main}c"):
                            ref = c.attrib.get("r", "")
                            col_idx = _col_letters_to_index(ref) if ref else max_col + 1
                            if col_idx > max_col:
                                max_col = col_idx
                            ctype = c.attrib.get("t", "")
                            v_el = c.find(f"{ns_main}v")
                            if ctype == "s" and v_el is not None and v_el.text is not None:
                                s_idx = int(v_el.text)
                                val: Any = shared_strings[s_idx] if 0 <= s_idx < len(shared_strings) else ""
                            elif ctype == "inlineStr":
                                is_el = c.find(f"{ns_main}is")
                                val = "".join(t.text or "" for t in is_el.iter(f"{ns_main}t")) if is_el is not None else ""
                            elif ctype == "b" and v_el is not None:
                                val = v_el.text == "1"
                            elif v_el is not None and v_el.text is not None:
                                raw_t = v_el.text
                                try:
                                    val = float(raw_t)
                                except ValueError:
                                    val = raw_t
                            else:
                                val = None
                            row_map[col_idx] = val
                        if max_col >= 0:
                            rows.append(tuple(row_map.get(i) for i in range(max_col + 1)))
                        else:
                            rows.append(())
                        elem.clear()
            result[sheet_name] = rows
    return result


def read_xlsx_workbook(xlsx_bytes: bytes) -> Dict[str, List[Tuple[Any, ...]]]:
    try:
        import openpyxl
        wb = openpyxl.load_workbook(io.BytesIO(xlsx_bytes), read_only=True, data_only=True)
        return {name: list(wb[name].iter_rows(values_only=True)) for name in wb.sheetnames}
    except ImportError:
        return _read_xlsx_stdlib(xlsx_bytes)


def build_indb2024() -> Tuple[List[Dict[str, Any]], str]:
    url = "https://www.anuvaad.org.in/wp-content/uploads/2020/07/ANUVAAD_INDB_2024.xlsx"
    xlsx_bytes = fetch_bytes(url, timeout=45)
    sheets = read_xlsx_workbook(xlsx_bytes)
    first_rows = next(iter(sheets.values()), [])
    if not first_rows:
        raise RuntimeError("Anuvaad INDB workbook is empty")
    header_row = first_rows[0]
    rows_iter = iter(first_rows[1:])
    headers = [str(h or "") for h in header_row]

    code_idx = find_col(headers, "food_code", "code")
    name_idx = find_col(headers, "food_name", "name")
    group_idx = find_col(headers, "primarysource", "food_group", "category")
    kcal_idx = find_col(headers, "energy_kcal", "kcal")
    carb_idx = find_col(headers, "carb_g", "carbohydrate")
    prot_idx = find_col(headers, "protein_g", "protein")
    fat_idx = find_col(headers, "fat_g", "fat")
    fib_idx = find_col(headers, "fibre_g", "fiber_g", "fibre", "fiber")
    na_idx = find_col(headers, "sodium_mg", "sodium")
    k_idx = find_col(headers, "potassium_mg", "potassium")
    serv_g_idx = find_col(headers, "servings_unit_g", "serving_g", "unit_serving_energy_kcal")
    serv_label_idx = find_col(headers, "servings_unit", "serving_label")

    if name_idx is None or kcal_idx is None:
        raise RuntimeError("Could not identify required columns in Anuvaad INDB workbook")

    items: List[Dict[str, Any]] = []
    seen = set()
    for idx, row in enumerate(rows_iter):
        if not row or len(row) <= name_idx:
            continue
        name = str(row[name_idx] or "").strip()
        if not name:
            continue
        raw_code = str(row[code_idx] or "").strip() if code_idx is not None and code_idx < len(row) else ""
        code = raw_code or f"indb_{idx + 1}"
        if code in seen:
            continue
        seen.add(code)

        def cell(i: Optional[int]) -> Any:
            return row[i] if i is not None and i < len(row) else None

        serv_label = str(cell(serv_label_idx) or "").strip()
        serv_g = parse_num(cell(serv_g_idx))
        if not (1.0 <= serv_g <= 1500.0):
            serv_g = 100.0
        if not serv_label:
            serv_label = f"{int(round(serv_g))} g cooked"

        item = {
            "externalId": code,
            "name": name,
            "aliases": str(cell(group_idx) or "").strip(),
            "source": "INDB",
            "state": "COOKED",
            "kcalPer100g": round1(parse_num(cell(kcal_idx))),
            "carbsPer100g": round1(parse_num(cell(carb_idx))),
            "proteinPer100g": round1(parse_num(cell(prot_idx))),
            "fatPer100g": round1(parse_num(cell(fat_idx))),
            "fibrePer100g": round1(parse_num(cell(fib_idx))),
            "sodiumMgPer100g": round1(parse_num(cell(na_idx))),
            "potassiumMgPer100g": round1(parse_num(cell(k_idx))),
            "defaultMeasureLabel": serv_label,
            "defaultMeasureGrams": round1(serv_g),
        }
        if is_valid_item(item):
            items.append(item)

    if not items:
        raise RuntimeError("Anuvaad INDB workbook parsed 0 valid items")
    return items, "2024.1"


def build_cofid2021() -> Tuple[List[Dict[str, Any]], str]:
    gov_page = "https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid"
    html = fetch_bytes(gov_page, timeout=30).decode("utf-8", errors="replace")
    matches = re.findall(r'href="([^"]+\.xlsx)"', html, flags=re.IGNORECASE)
    if not matches:
        raise RuntimeError("No .xlsx download link found on GOV.UK CoFID page")
    xlsx_url = urllib.parse.urljoin(gov_page, matches[0])
    xlsx_bytes = fetch_bytes(xlsx_url, timeout=45)

    sheets = read_xlsx_workbook(xlsx_bytes)
    sheet_names = list(sheets.keys())
    prox_name = next((s for s in sheet_names if "proximate" in s.lower()), None)
    inorg_name = next((s for s in sheet_names if "inorganic" in s.lower()), None)
    if not prox_name:
        raise RuntimeError("CoFID workbook missing Proximates sheet")

    def read_sheet_map(sheet_name: str) -> Tuple[List[str], List[Tuple[Any, ...]]]:
        rows = sheets[sheet_name]
        header_idx = 0
        for idx, r in enumerate(rows[:10]):
            joined = " ".join(str(c or "").lower() for c in r)
            if "food code" in joined and "food name" in joined:
                header_idx = idx
                break
        headers = [str(c or "") for c in rows[header_idx]]
        data_rows = rows[header_idx + 1 :]
        return headers, data_rows

    inorg_map: Dict[str, Tuple[float, float]] = {}
    if inorg_name:
        i_headers, i_rows = read_sheet_map(inorg_name)
        ic_code = find_col(i_headers, "food code")
        if ic_code is None:
            ic_code = 0
        ic_na = find_col(i_headers, "sodium (mg)", "sodium")
        ic_k = find_col(i_headers, "potassium (mg)", "potassium")
        for r in i_rows:
            code = str(r[ic_code] or "").strip() if ic_code < len(r) else ""
            if not code or code.lower() == "food code" or code.lower() == "na":
                continue
            na = parse_num(r[ic_na]) if ic_na is not None and ic_na < len(r) else 0.0
            k = parse_num(r[ic_k]) if ic_k is not None and ic_k < len(r) else 0.0
            inorg_map[code] = (na, k)

    p_headers, p_rows = read_sheet_map(prox_name)
    pc_code = find_col(p_headers, "food code")
    if pc_code is None:
        pc_code = 0
    pc_name = find_col(p_headers, "food name")
    pc_group = find_col(p_headers, "group")
    pc_kcal = find_col(p_headers, "energy (kcal)")
    pc_carb = find_col(p_headers, "carbohydrate (g)", "carbohydrate")
    pc_prot = find_col(p_headers, "protein (g)", "protein")
    pc_fat = find_col(p_headers, "fat (g)", "fat")
    pc_fib = find_col(p_headers, "aoac fibre (g)", "nsp fibre (g)", "fibre")

    if pc_code is None or pc_name is None or pc_kcal is None:
        raise RuntimeError("CoFID Proximates sheet missing expected columns")

    items: List[Dict[str, Any]] = []
    seen = set()
    for r in p_rows:
        if len(r) <= max(pc_code, pc_name):
            continue
        code = str(r[pc_code] or "").strip()
        name = str(r[pc_name] or "").strip()
        if not code or not name or code.lower() == "food code" or code in seen:
            continue
        seen.add(code)

        def cell(i: Optional[int]) -> Any:
            return r[i] if i is not None and i < len(r) else None

        na, k = inorg_map.get(code, (0.0, 0.0))
        state = infer_state(name, default="RAW")
        item = {
            "externalId": code,
            "name": name,
            "aliases": str(cell(pc_group) or "").strip(),
            "source": "CoFID",
            "state": state,
            "kcalPer100g": round1(parse_num(cell(pc_kcal))),
            "carbsPer100g": round1(parse_num(cell(pc_carb))),
            "proteinPer100g": round1(parse_num(cell(pc_prot))),
            "fatPer100g": round1(parse_num(cell(pc_fat))),
            "fibrePer100g": round1(parse_num(cell(pc_fib))),
            "sodiumMgPer100g": round1(na),
            "potassiumMgPer100g": round1(k),
            "defaultMeasureLabel": f"100 g {state.lower()}",
            "defaultMeasureGrams": 100.0,
        }
        if is_valid_item(item):
            items.append(item)

    if not items:
        raise RuntimeError("CoFID workbook parsed 0 valid items")
    return items, "2021.1"


def try_fetch_previous_pack(fallback_base_url: str, file_name: str) -> Optional[Tuple[bytes, Dict[str, Any]]]:
    if not fallback_base_url or not fallback_base_url.startswith("https://"):
        return None
    base = fallback_base_url.rstrip("/")
    try:
        manifest_bytes = fetch_bytes(f"{base}/datasets/datasets-manifest.json", timeout=10)
        manifest = json.loads(manifest_bytes.decode("utf-8"))
        entry = next((s for s in manifest.get("sources", []) if s.get("file") == file_name), None)
        if not entry:
            return None
        pack_bytes = fetch_bytes(f"{base}/datasets/{file_name}", timeout=20)
        if entry.get("sha256") and sha256_hex(pack_bytes) != str(entry["sha256"]).lower():
            return None
        return pack_bytes, entry
    except Exception:
        return None


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", required=True, help="Output directory for dataset JSON packs")
    parser.add_argument("--fallback-pages-url", default="", help="Previous GitHub Pages base URL")
    args = parser.parse_args()

    out_dir = pathlib.Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    specs = [
        (
            "IFCT 2017",
            "ifct2017.json",
            "https://www.nin.res.in/ebooks/IFCT2017.pdf",
            build_ifct2017,
        ),
        (
            "INDB",
            "indb2024.json",
            "https://www.anuvaad.org.in/indian-nutrient-databank/",
            build_indb2024,
        ),
        (
            "CoFID",
            "cofid2021.json",
            "https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid",
            build_cofid2021,
        ),
    ]

    manifest_sources: List[Dict[str, Any]] = []
    for source_id, file_name, attribution_url, builder in specs:
        try:
            items, version = builder()
            payload = {
                "sourceId": source_id,
                "version": version,
                "attributionUrl": attribution_url,
                "items": items,
            }
            pack_bytes = json.dumps(payload, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
            (out_dir / file_name).write_bytes(pack_bytes)
            sha = sha256_hex(pack_bytes)
            manifest_sources.append({
                "sourceId": source_id,
                "version": version,
                "file": file_name,
                "itemCount": len(items),
                "sha256": sha,
                "attributionUrl": attribution_url,
            })
            print(f"[OK] {source_id}: {len(items)} items -> {file_name} ({len(pack_bytes)} bytes)")
        except Exception as exc:
            print(f"[WARN] {source_id} build failed: {exc}", file=sys.stderr)
            prev = try_fetch_previous_pack(args.fallback_pages_url, file_name)
            if prev is not None:
                pack_bytes, entry = prev
                (out_dir / file_name).write_bytes(pack_bytes)
                manifest_sources.append(entry)
                print(f"[FALLBACK] Reused previously published {file_name}")

    manifest = {
        "generatedAtUtc": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC"),
        "sources": manifest_sources,
    }
    (out_dir / "datasets-manifest.json").write_text(
        json.dumps(manifest, indent=2, ensure_ascii=False),
        encoding="utf-8",
    )
    print(f"Wrote datasets-manifest.json with {len(manifest_sources)} source(s).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
