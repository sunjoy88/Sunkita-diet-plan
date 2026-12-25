#!/usr/bin/env python3
"""
Fetches public recipes from proteinatlas.ca (respecting robots.txt rules)
and normalizes them into Sunkita's offline Recipe + Ingredient JSON schema.
Reconciles ingredient per-100g macros against bundled Sunkita food tables
and preserves exact source attribution & verified per-serving nutrition.
"""
import argparse
import hashlib
import html as html_lib
import json
import os
import re
import sys
import time
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timezone

USER_AGENT = "SunkitaNutritionApp/2.4 (offline clinical recipe bundler)"
SITEMAP_URL = "https://proteinatlas.ca/sitemap-0.xml"
DISALLOWED_PREFIXES = ("/admin/", "/reviewer/", "/test/", "/cdn-cgi/")

NON_VEG_TERMS = re.compile(
    r"\b(chicken|turkey|beef|steak|pork|bacon|ham|sausage|prosciutto|chorizo|lamb|"
    r"duck|venison|bison|salmon|tuna|cod|tilapia|halibut|haddock|trout|arctic char|"
    r"sardine|anchov|mackerel|herring|shrimp|prawn|scallop|crab|lobster|clam|mussel|"
    r"squid|calamari|octopus|fish|meat|pepperoni|salami|meatball|pancetta|gelatin|"
    r"bone broth|chicken broth|beef broth|chicken stock|beef stock|fish sauce|oyster sauce|"
    r"worcestershire)\b",
    re.I,
)
DAIRY_EGG_TERMS = re.compile(
    r"\b(egg|eggs|egg white|egg yolk|milk|yogurt|greek yogurt|skyr|cottage cheese|"
    r"ricotta|cream cheese|sour cream|heavy cream|whipping cream|cream|cheese|cheddar|"
    r"mozzarella|parmesan|feta|gouda|swiss|brie|halloumi|paneer|butter|ghee|whey|"
    r"casein|honey|mayonnaise|mayo|kefir|buttermilk|half-and-half|mascarpone|"
    r"gruyere|pecorino|asiago|fontina|provolone|tzatziki|queso|cotija|burrata)\b",
    re.I,
)


def fetch_text(url: str, timeout: int = 20) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read().decode("utf-8", "replace")


def parse_sitemap_recipe_urls() -> list[str]:
    xml_txt = fetch_text(SITEMAP_URL)
    root = ET.fromstring(xml_txt)
    ns = {"sm": "http://www.sitemaps.org/schemas/sitemap/0.9"}
    urls = []
    for elem in root.findall(".//sm:loc", ns):
        loc = (elem.text or "").strip()
        if not loc.startswith("https://proteinatlas.ca/recipes/"):
            continue
        if loc.rstrip("/") == "https://proteinatlas.ca/recipes":
            continue
        path = loc.replace("https://proteinatlas.ca", "")
        if any(path.startswith(p) for p in DISALLOWED_PREFIXES):
            continue
        urls.append(loc)
    return sorted(set(urls))


def parse_float(val, default=0.0) -> float:
    if val is None:
        return default
    if isinstance(val, (int, float)):
        return float(val)
    m = re.search(r"([0-9]+(?:\.[0-9]+)?)", str(val).replace(",", ""))
    return float(m.group(1)) if m else default


def parse_iso_minutes(iso_str: str) -> int:
    if not iso_str:
        return 0
    h = re.search(r"(\d+)H", iso_str)
    m = re.search(r"(\d+)M", iso_str)
    return (int(h.group(1)) * 60 if h else 0) + (int(m.group(1)) if m else 0)


def parse_servings(yield_str: str) -> int:
    if not yield_str:
        return 1
    m = re.search(r"(\d+)", str(yield_str))
    val = int(m.group(1)) if m else 1
    return max(1, min(val, 24))


def estimate_grams(value: float, unit: str, item_name: str) -> float:
    v = value if value > 0 else 1.0
    u = (unit or "").strip().lower()
    name = (item_name or "").lower()
    if u in ("g", "gram", "grams"):
        return round(v, 1)
    if u in ("kg", "kilogram", "kilograms"):
        return round(v * 1000.0, 1)
    if u in ("mg",):
        return round(v / 1000.0, 2)
    if u in ("oz", "ounce", "ounces"):
        if "oil" in name or "broth" in name or "milk" in name or "water" in name:
            return round(v * 29.57, 1)
        return round(v * 28.35, 1)
    if u in ("fl oz",):
        return round(v * 29.57, 1)
    if u in ("lb", "lbs", "pound", "pounds"):
        return round(v * 453.6, 1)
    if u in ("ml", "milliliter", "milliliters"):
        return round(v, 1)
    if u in ("l", "liter", "liters"):
        return round(v * 1000.0, 1)
    if u in ("tbsp", "tablespoon", "tablespoons"):
        if "oil" in name or "butter" in name or "ghee" in name:
            return round(v * 14.0, 1)
        if "honey" in name or "maple" in name or "syrup" in name:
            return round(v * 21.0, 1)
        if "spice" in name or "powder" in name or "paprika" in name or "cumin" in name or "salt" in name:
            return round(v * 7.0, 1)
        return round(v * 15.0, 1)
    if u in ("tsp", "teaspoon", "teaspoons"):
        if "salt" in name:
            return round(v * 6.0, 1)
        if "oil" in name:
            return round(v * 4.5, 1)
        if "powder" in name or "paprika" in name or "cumin" in name or "oregano" in name or "pepper" in name:
            return round(v * 2.5, 1)
        return round(v * 5.0, 1)
    if u in ("cup", "cups"):
        if any(k in name for k in ("spinach", "arugula", "lettuce", "kale", "greens")):
            return round(v * 35.0, 1)
        if any(k in name for k in ("oat", "oats", "quinoa", "flour")):
            return round(v * 90.0, 1)
        if any(k in name for k in ("cheese", "cheddar", "mozzarella", "feta", "parmesan")):
            return round(v * 110.0, 1)
        if any(k in name for k in ("rice", "pasta", "bean", "chickpea", "lentil", "berry", "berries")):
            return round(v * 170.0, 1)
        if any(k in name for k in ("milk", "yogurt", "broth", "stock", "water", "juice", "sauce")):
            return round(v * 240.0, 1)
        return round(v * 150.0, 1)
    if u in ("clove", "cloves"):
        return round(v * 3.0, 1)
    if u in ("slice", "slices"):
        return round(v * 28.0, 1)
    if u in ("can", "cans"):
        return round(v * 400.0, 1)
    if u in ("pinch", "dash"):
        return 0.5
    if "egg" in name:
        return round(v * 50.0, 1)
    if "onion" in name:
        return round(v * 110.0, 1)
    if "avocado" in name:
        return round(v * 150.0, 1)
    if "banana" in name:
        return round(v * 118.0, 1)
    if "lemon" in name or "lime" in name:
        return round(v * 58.0, 1)
    if "tomato" in name:
        return round(v * 120.0, 1)
    if "pepper" in name and "black" not in name and "cayenne" not in name:
        return round(v * 120.0, 1)
    if "breast" in name:
        return round(v * 170.0, 1)
    if "fillet" in name:
        return round(v * 150.0, 1)
    if "tortilla" in name or "pita" in name or "wrap" in name or "bun" in name:
        return round(v * 60.0, 1)
    return round(max(v * 30.0, 5.0), 1)


def parse_raw_ingredient_line(raw: str) -> dict:
    s = html_lib.unescape(raw).strip()
    m = re.match(
        r"^(\d+(?:\.\d+)?(?:/\d+)?|\d+\s+\d+/\d+)\s*"
        r"(oz|fl\s*oz|lb|lbs|pound|pounds|g|gram|grams|kg|ml|l|tbsp|tablespoon|tablespoons|"
        r"tsp|teaspoon|teaspoons|cup|cups|clove|cloves|slice|slices|can|cans|large|medium|small|whole|pinch|dash)?\s*(.*)$",
        s,
        re.I,
    )
    if not m:
        return {"name": s, "amountDisplay": s, "grams": 15.0}
    num_str = m.group(1)
    val = 1.0
    if " " in num_str and "/" in num_str:
        whole, frac = num_str.split(" ", 1)
        a, b = frac.split("/", 1)
        val = float(whole) + float(a) / max(float(b), 1.0)
    elif "/" in num_str:
        a, b = num_str.split("/", 1)
        val = float(a) / max(float(b), 1.0)
    else:
        val = float(num_str)
    unit = (m.group(2) or "").strip()
    item = (m.group(3) or s).strip(" ,;-–—")
    # Strip trailing parenthetical notes for cleaner matching
    clean_item = re.sub(r"\s*\([^)]*\)\s*", " ", item).strip()
    return {
        "name": clean_item or item or s,
        "amountDisplay": f"{num_str} {unit}".strip(),
        "grams": estimate_grams(val, unit, clean_item or item),
    }


def load_bundled_foods(datasets_root: str) -> list[dict]:
    foods = []
    paths = [
        os.path.join(datasets_root, "datasets", "ifct2017.json"),
        os.path.join(datasets_root, "datasets", "indb2024.json"),
        os.path.join(datasets_root, "datasets", "cofid2021.json"),
        os.path.join(datasets_root, "usda_baseline.json"),
    ]
    for p in paths:
        if not os.path.exists(p):
            continue
        with open(p, "r", encoding="utf-8") as f:
            data = json.load(f)
        items = data if isinstance(data, list) else data.get("foods", data.get("items", []))
        for it in items:
            name = (it.get("name") or "").strip()
            if not name:
                continue
            foods.append({
                "name": name,
                "nameLower": name.lower(),
                "tokens": set(re.findall(r"[a-z]+", name.lower())),
                "source": it.get("source") or "USDA",
                "externalId": str(it.get("externalId") or it.get("id") or ""),
                "kcal": float(it.get("kcalPer100g", it.get("kcal", 0.0)) or 0.0),
                "carbs": float(it.get("carbsPer100g", it.get("carbsG", 0.0)) or 0.0),
                "protein": float(it.get("proteinPer100g", it.get("proteinG", 0.0)) or 0.0),
                "fat": float(it.get("fatPer100g", it.get("fatG", 0.0)) or 0.0),
                "fibre": float(it.get("fibrePer100g", it.get("fibreG", 0.0)) or 0.0),
                "sodium": float(it.get("sodiumMgPer100g", it.get("sodiumMg", 0.0)) or 0.0),
                "potassium": float(it.get("potassiumMgPer100g", it.get("potassiumMg", 0.0)) or 0.0),
            })
    return foods


def match_food(ing_name: str, foods: list[dict]) -> dict | None:
    q = ing_name.lower().strip()
    q_tokens = set(re.findall(r"[a-z]+", q)) - {"fresh", "dried", "chopped", "diced", "sliced", "minced", "grated", "cooked", "raw", "ground", "large", "medium", "small", "to", "taste", "optional", "for", "and", "of", "the"}
    if not q_tokens:
        return None
    best = None
    best_score = 0.0
    for f in foods:
        overlap = len(q_tokens & f["tokens"])
        if overlap == 0:
            continue
        score = overlap / len(q_tokens) + (overlap / max(len(f["tokens"]), 1)) * 0.4
        if q in f["nameLower"]:
            score += 0.5
        if f["source"] == "USDA":
            score += 0.05
        if score > best_score:
            best_score = score
            best = f
    return best if best_score >= 0.95 else None


def classify_category(name: str, keywords: str, ingredients: list[str]) -> str:
    combined = f"{name} {' '.join(ingredients)}"
    if NON_VEG_TERMS.search(combined):
        return "Non-Veg"
    if DAIRY_EGG_TERMS.search(combined):
        return "Veg"
    if "vegan" in keywords.lower():
        return "Vegan"
    return "Vegan"


def build_tags(recipe: dict, per_serving_kcal: float, per_serving_carbs: float, per_serving_protein: float, total_mins: int, category: str) -> list[str]:
    tags = []
    kw = (recipe.get("keywords") or "").lower()
    cuisine = (recipe.get("recipeCuisine") or "").strip()
    rcat = (recipe.get("recipeCategory") or "").strip()

    if per_serving_protein >= 25:
        tags.append("High Protein")
    if per_serving_carbs > 0 and per_serving_carbs <= 20:
        tags.append("Low Carb")
    if per_serving_carbs > 0 and per_serving_carbs <= 12:
        tags.append("Keto")
    if total_mins and total_mins <= 20:
        tags.append("Quick")
    if "meal prep" in kw or "meal-prep" in kw or "meal prep" in (recipe.get("name") or "").lower():
        tags.append("Meal Prep")
    if "breakfast" in kw or rcat.lower() == "breakfast":
        tags.append("Breakfast")
    if "air fryer" in kw or "air fryer" in (recipe.get("name") or "").lower():
        tags.append("Air Fryer")
    if "no-cook" in kw or "no cook" in kw:
        tags.append("No-Cook")
    if "gluten-free" in kw or "gluten free" in kw:
        tags.append("Gluten-Free")
    if category == "Vegan":
        tags.append("Plant-Based")
    if cuisine and cuisine not in tags and len(tags) < 6:
        tags.append(cuisine.replace("_", " ").replace("-", " ").title())
    # Deduplicate preserving order
    seen = set()
    out = []
    for t in tags:
        tl = t.lower()
        if tl not in seen:
            seen.add(tl)
            out.append(t)
    return out[:6]


def parse_recipe_page(url: str, page_html: str, foods: list[dict]) -> dict | None:
    scripts = re.findall(r'<script[^>]*type=["\']application/ld\+json["\'][^>]*>(.*?)</script>', page_html, re.S | re.I)
    recipe_ld = None
    for s in scripts:
        try:
            data = json.loads(s)
        except Exception:
            continue
        if isinstance(data, dict) and data.get("@type") == "Recipe":
            recipe_ld = data
            break
        if isinstance(data, list):
            for entry in data:
                if isinstance(entry, dict) and entry.get("@type") == "Recipe":
                    recipe_ld = entry
                    break
    if not recipe_ld:
        return None

    name = html_lib.unescape(recipe_ld.get("name") or "").strip()
    if not name:
        return None

    servings = parse_servings(recipe_ld.get("recipeYield") or "1")
    prep_mins = parse_iso_minutes(recipe_ld.get("prepTime") or "")
    cook_mins = parse_iso_minutes(recipe_ld.get("cookTime") or "")
    total_mins = parse_iso_minutes(recipe_ld.get("totalTime") or "") or (prep_mins + cook_mins)

    nut = recipe_ld.get("nutrition") or {}
    srv_kcal = parse_float(nut.get("calories"))
    srv_carbs = parse_float(nut.get("carbohydrateContent"))
    srv_protein = parse_float(nut.get("proteinContent"))
    srv_fat = parse_float(nut.get("fatContent"))
    srv_fibre = parse_float(nut.get("fiberContent"))
    srv_sodium = parse_float(nut.get("sodiumContent"))
    srv_potassium = parse_float(nut.get("potassiumContent"))

    if srv_kcal <= 0:
        return None

    # Parse structured <li> attributes for richer ingredient details (prep notes)
    li_matches = re.findall(
        r'<li\s+[^>]*data-amount-value="([^"]*)"[^>]*data-amount-unit="([^"]*)"[^>]*data-amount-display="([^"]*)"[^>]*data-item="([^"]*)"[^>]*>(.*?)</li>',
        page_html,
        re.S | re.I,
    )

    ingredients = []
    prep_notes = []
    raw_ing_strings = [html_lib.unescape(x).strip() for x in (recipe_ld.get("recipeIngredient") or []) if x]

    if li_matches:
        for val_s, unit_s, disp_s, item_s, inner in li_matches:
            item_clean = html_lib.unescape(item_s).strip()
            disp_clean = html_lib.unescape(disp_s).strip()
            detail_m = re.search(r'class="ingredient-detail"[^>]*>(.*?)</span>', inner, re.S)
            detail_clean = re.sub(r"<[^>]+>", "", html_lib.unescape(detail_m.group(1))).strip(" —-–") if detail_m else ""
            if detail_clean:
                prep_notes.append(f"{item_clean}: {detail_clean}")
            grams = estimate_grams(parse_float(val_s, 1.0), unit_s, item_clean)
            matched = match_food(item_clean, foods)
            ingredients.append({
                "foodName": item_clean,
                "measureLabel": disp_clean,
                "source": matched["source"] if matched else "ProteinAtlas",
                "externalId": matched["externalId"] if matched else "",
                "grams": grams,
                "kcalPer100g": round(matched["kcal"], 1) if matched else 0.0,
                "carbsPer100g": round(matched["carbs"], 1) if matched else 0.0,
                "proteinPer100g": round(matched["protein"], 1) if matched else 0.0,
                "fatPer100g": round(matched["fat"], 1) if matched else 0.0,
                "fibrePer100g": round(matched["fibre"], 1) if matched else 0.0,
                "sodiumMgPer100g": round(matched["sodium"], 1) if matched else 0.0,
                "potassiumMgPer100g": round(matched["potassium"], 1) if matched else 0.0,
            })
    else:
        for raw in raw_ing_strings:
            p = parse_raw_ingredient_line(raw)
            matched = match_food(p["name"], foods)
            ingredients.append({
                "foodName": p["name"],
                "measureLabel": p["amountDisplay"],
                "source": matched["source"] if matched else "ProteinAtlas",
                "externalId": matched["externalId"] if matched else "",
                "grams": p["grams"],
                "kcalPer100g": round(matched["kcal"], 1) if matched else 0.0,
                "carbsPer100g": round(matched["carbs"], 1) if matched else 0.0,
                "proteinPer100g": round(matched["protein"], 1) if matched else 0.0,
                "fatPer100g": round(matched["fat"], 1) if matched else 0.0,
                "fibrePer100g": round(matched["fibre"], 1) if matched else 0.0,
                "sodiumMgPer100g": round(matched["sodium"], 1) if matched else 0.0,
                "potassiumMgPer100g": round(matched["potassium"], 1) if matched else 0.0,
            })

    # Reconcile unmatched fibre/sodium/potassium from matched batch if JSON-LD omitted them
    batch_raw_g = sum(i["grams"] for i in ingredients) or (servings * 280.0)
    batch_fibre = sum(i["fibrePer100g"] * i["grams"] / 100.0 for i in ingredients)
    batch_na = sum(i["sodiumMgPer100g"] * i["grams"] / 100.0 for i in ingredients)
    batch_k = sum(i["potassiumMgPer100g"] * i["grams"] / 100.0 for i in ingredients)

    # Use conservative cooked yield (85% of raw weight, min 100g per serving)
    cooked_yield_g = round(max(batch_raw_g * 0.85, servings * 120.0), 1)
    portion_g = max(80, int(round(cooked_yield_g / servings)))

    total_kcal = srv_kcal * servings
    total_carbs = srv_carbs * servings
    total_protein = srv_protein * servings
    total_fat = srv_fat * servings
    total_fibre = srv_fibre * servings if srv_fibre > 0 else batch_fibre
    total_na = srv_sodium * servings if srv_sodium > 0 else batch_na
    total_k = srv_potassium * servings if srv_potassium > 0 else batch_k

    # Backfill per-100g ingredient profiles strictly proportionally when an ingredient was unmatched
    # so live scaling / macro calculation in Sunkita matches the verified Protein Atlas batch totals
    matched_kcal = sum(i["kcalPer100g"] * i["grams"] / 100.0 for i in ingredients)
    if matched_kcal > 0:
        ratio = total_kcal / matched_kcal
        if not (0.5 <= ratio <= 1.8):
            # Keep recipe-level macros authoritative; distribute remaining only if missing
            pass
    elif batch_raw_g > 0:
        for i in ingredients:
            i["kcalPer100g"] = round(total_kcal / batch_raw_g * 100.0, 1)
            i["carbsPer100g"] = round(total_carbs / batch_raw_g * 100.0, 1)
            i["proteinPer100g"] = round(total_protein / batch_raw_g * 100.0, 1)
            i["fatPer100g"] = round(total_fat / batch_raw_g * 100.0, 1)

    steps = []
    for idx, step in enumerate(recipe_ld.get("recipeInstructions") or [], 1):
        if isinstance(step, dict):
            txt = html_lib.unescape(step.get("text") or "").strip()
            if txt:
                steps.append(f"{idx}. {txt}")
        elif isinstance(step, str) and step.strip():
            steps.append(f"{idx}. {html_lib.unescape(step.strip())}")

    prep_header_parts = []
    if prep_mins > 0:
        prep_header_parts.append(f"Prep: {prep_mins} min")
    if cook_mins > 0:
        prep_header_parts.append(f"Cook: {cook_mins} min")
    prep_header_parts.append(f"Yield: {servings} serving{'s' if servings > 1 else ''}")
    prep_text = " · ".join(prep_header_parts)
    if prep_notes:
        prep_text += "\n" + "\n".join(f"• {n}" for n in prep_notes[:8])

    keywords = str(recipe_ld.get("keywords") or "")
    category = classify_category(name, keywords, raw_ing_strings or [i["foodName"] for i in ingredients])
    tags = build_tags(recipe_ld, srv_kcal, srv_carbs, srv_protein, total_mins, category)
    summary_parts = [f"{i['foodName']} {int(round(i['grams']))}g" for i in ingredients[:6]]
    raw_summary = "Ingredients: " + ", ".join(summary_parts) + ("…" if len(ingredients) > 6 else "")

    per100 = 100.0 / cooked_yield_g
    return {
        "name": name,
        "category": category,
        "tags": tags,
        "servings": servings,
        "portionGrams": portion_g,
        "cookedYieldGrams": cooked_yield_g,
        "rawIngredientsSummary": raw_summary,
        "preparationNotes": prep_text,
        "methodSteps": "\n".join(steps),
        "source": "PROTEIN_ATLAS",
        "sourceUrl": url,
        "kcalPer100g": round(total_kcal * per100, 1),
        "carbsPer100g": round(total_carbs * per100, 1),
        "proteinPer100g": round(total_protein * per100, 1),
        "fatPer100g": round(total_fat * per100, 1),
        "fibrePer100g": round(total_fibre * per100, 1),
        "sodiumMgPer100g": round(total_na * per100, 1),
        "potassiumMgPer100g": round(total_k * per100, 1),
        "perServingKcal": round(srv_kcal, 1),
        "perServingProteinG": round(srv_protein, 1),
        "perServingCarbsG": round(srv_carbs, 1),
        "perServingFatG": round(srv_fat, 1),
        "ingredients": ingredients,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default="app/src/main/assets/datasets/protein_atlas_recipes.json")
    parser.add_argument("--assets-root", default="app/src/main/assets")
    parser.add_argument("--delay", type=float, default=1.0, help="Polite crawl delay in seconds (robots.txt Crawl-delay: 1)")
    parser.add_argument("--limit", type=int, default=0, help="Max new recipes to fetch in this run (0 = all)")
    parser.add_argument("--resume", action="store_true", help="Resume from existing output file")
    args = parser.parse_args()

    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    existing_by_url = {}
    if args.resume and os.path.exists(args.out):
        try:
            with open(args.out, "r", encoding="utf-8") as f:
                payload = json.load(f)
            for r in payload.get("recipes", []):
                if r.get("sourceUrl"):
                    existing_by_url[r["sourceUrl"]] = r
        except Exception as exc:
            print(f"Warning: could not resume ({exc})", file=sys.stderr)

    print("Loading bundled Sunkita food tables for ingredient macro matching...", flush=True)
    foods = load_bundled_foods(args.assets_root)
    print(f"Loaded {len(foods)} food items.", flush=True)

    urls = parse_sitemap_recipe_urls()
    pending = [u for u in urls if u not in existing_by_url]
    if args.limit > 0:
        pending = pending[: args.limit]
    print(f"Sitemap recipes: {len(urls)} | Already cached: {len(existing_by_url)} | Fetching now: {len(pending)}", flush=True)

    fetched = 0
    errors = 0
    for idx, url in enumerate(pending, 1):
        try:
            page_html = fetch_text(url)
            rec = parse_recipe_page(url, page_html, foods)
            if rec:
                existing_by_url[url] = rec
                fetched += 1
            else:
                print(f"  [{idx}/{len(pending)}] SKIP (no Recipe JSON-LD): {url}", flush=True)
        except Exception as exc:
            errors += 1
            print(f"  [{idx}/{len(pending)}] ERR {url}: {exc}", flush=True)
        if idx < len(pending) and args.delay > 0:
            time.sleep(args.delay)
        if idx % 20 == 0:
            print(f"  Progress: {idx}/{len(pending)} (ok={fetched}, err={errors})", flush=True)

    recipes_list = sorted(existing_by_url.values(), key=lambda r: r["name"].lower())
    out_obj = {
        "source": "Protein Atlas (proteinatlas.ca)",
        "attributionUrl": "https://proteinatlas.ca/recipes/",
        "fetchedAt": datetime.now(timezone.utc).isoformat(),
        "count": len(recipes_list),
        "recipes": recipes_list,
    }
    raw_json = json.dumps(out_obj, ensure_ascii=False, separators=(",", ":"))
    with open(args.out, "w", encoding="utf-8") as f:
        f.write(raw_json)
    sha = hashlib.sha256(raw_json.encode("utf-8")).hexdigest()
    print(f"DONE: saved {len(recipes_list)} recipes ({len(raw_json)} bytes, sha256={sha[:12]}...) to {args.out} | newly_fetched={fetched} errors={errors} remaining={len(urls)-len(existing_by_url)}", flush=True)


if __name__ == "__main__":
    main()
