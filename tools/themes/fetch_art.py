"""Fetch public-domain (CC0) paintings for the MindfulKey picture themes.

Sources: the Art Institute of Chicago API and the Metropolitan Museum
Collection API only. A work is accepted only when the API response itself
says it is public domain.

Usage (run from the repo root):
  python -I tools/themes/fetch_art.py fetch [--force] [--only ID[,ID...]]
  python -I tools/themes/fetch_art.py check
"""

from __future__ import annotations

import argparse
import csv
import json
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass
from io import BytesIO
from math import ceil
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont, ImageStat

sys.stdout.reconfigure(encoding="utf-8")
sys.stderr.reconfigure(encoding="utf-8")

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
WANTED_TSV = HERE / "art_wanted.tsv"
ART_DIR = ROOT / "android" / "app" / "src" / "main" / "assets" / "themes" / "art"
CREDITS_TSV = ART_DIR / "CREDITS.tsv"
CONTACT_SHEET = ROOT / "docs" / "runs" / "T2" / "contact-sheet.jpg"

MAIN_W, MAIN_H = 1440, 960
THUMB_W, THUMB_H = 360, 240
MAIN_QUALITY = 78
THUMB_QUALITY = 70
MIN_QUALITY = 50
SIZE_BUDGET = 6_000_000  # bytes, all .webp files together
ALLOWED_LICENCES = {"CC0-1.0"}
LICENCE = "CC0-1.0"
CREDITS_HEADER = [
    "id", "title", "artist", "date", "museum", "object_url",
    "image_url", "licence", "avg_rgb", "avg_keys_rgb",
]
HEX_RE = re.compile(r"^#[0-9A-F]{6}$")

# Crop position for images taller than 3:2 (0.0 = top, 0.5 = centre, 1.0 = bottom).
CROP_Y: dict[str, float] = {}

# Percent of the source trimmed from (left, top, right, bottom) before the 3:2 crop, to cut off
# a dark scanner border or a pale paper margin that would otherwise show behind the keys.
INSET: dict[str, tuple[float, float, float, float]] = {
    "cypresses": (4.0, 0.0, 4.0, 0.0),
    "sainte_victoire": (0.0, 3.5, 0.0, 4.0),
    "shower_bridge": (9.0, 0.0, 8.5, 0.0),
}

AIC_SEARCH = (
    "https://api.artic.edu/api/v1/artworks/search?q={q}"
    "&fields=id,title,artist_display,date_display,image_id,is_public_domain,thumbnail&limit=10"
)
AIC_IMAGE = "https://www.artic.edu/iiif/2/{image_id}/full/1686,/0/default.jpg"
AIC_OBJECT = "https://www.artic.edu/artworks/{id}"
MET_SEARCH = "https://collectionapi.metmuseum.org/public/collection/v1.1/search?hasImages=true&q={q}&offset=0&limit=20"
MET_OBJECT = "https://collectionapi.metmuseum.org/public/collection/v1/objects/{id}"
MET_CANDIDATES = 20

HEADERS = {
    "AIC-User-Agent": "MindfulKey-theme-fetch (open-source keyboard)",
    "User-Agent": "MindfulKey-theme-fetch (open-source keyboard)",
}
MIN_INTERVAL_S = 0.22  # about 4.5 requests per second
_last_request = [0.0]

EXCLUDED_TITLE = re.compile(
    r"\b(study|studies|fragment|detail|copy|replica|facsimile|photograph|photo|reproduction|sketch)\b"
)
STOP_WORDS = {
    "the", "and", "with", "over", "from", "off", "for", "of", "on", "in",
    "at", "by", "an", "a", "painting", "print",
}


class ApiDown(Exception):
    """A museum API kept failing after the allowed retries."""


@dataclass(frozen=True)
class Wanted:
    id: str
    query: str
    artist: str
    prefer: str


@dataclass(frozen=True)
class Work:
    museum: str
    title: str
    artist: str
    date: str
    object_url: str
    image_url: str


def clean(text: str) -> str:
    """One line, no tabs or quotes, safe for the TSV file."""
    return re.sub(r'[\t\r\n"]+', " ", text).strip()


def fold(text: str) -> str:
    """Lower-case and strip accents, so 'Cezanne' matches 'Cézanne'."""
    decomposed = unicodedata.normalize("NFKD", text)
    return "".join(ch for ch in decomposed if not unicodedata.combining(ch)).lower()


def words(text: str) -> set[str]:
    return set(re.findall(r"[a-z]+", fold(text)))


def http_get(url: str) -> bytes | None:
    """GET with polite throttling and at most two retries. None on 404."""
    last_error = ""
    for attempt in range(3):
        wait = MIN_INTERVAL_S - (time.monotonic() - _last_request[0])
        if wait > 0:
            time.sleep(wait)
        _last_request[0] = time.monotonic()
        request = urllib.request.Request(url, headers=HEADERS)
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                return response.read()
        except urllib.error.HTTPError as exc:
            if exc.code == 404:
                return None
            last_error = f"HTTP {exc.code}"
        except (urllib.error.URLError, TimeoutError, OSError) as exc:
            last_error = str(exc)
        if attempt < 2:
            time.sleep(2 * (attempt + 1))
    raise ApiDown(f"{url} failed after 3 attempts: {last_error}")


def read_wanted() -> list[Wanted]:
    with WANTED_TSV.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh, delimiter="\t", quoting=csv.QUOTE_NONE)
        rows = [
            Wanted(
                r["id"].strip(),
                r["query"].strip(),
                r["artist_must_contain"].strip(),
                r["prefer"].strip(),
            )
            for r in reader
            if r.get("id")
        ]
    for row in rows:
        if row.prefer not in ("aic", "met"):
            raise ValueError(f"{row.id}: prefer must be aic or met, got {row.prefer!r}")
    return rows


def read_credits() -> dict[str, dict[str, str]]:
    if not CREDITS_TSV.exists():
        return {}
    with CREDITS_TSV.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh, delimiter="\t", quoting=csv.QUOTE_NONE)
        if reader.fieldnames != CREDITS_HEADER:
            raise ValueError(f"CREDITS.tsv header is {reader.fieldnames}, expected {CREDITS_HEADER}")
        return {row["id"]: row for row in reader}


def write_credits(rows: list[list[str]]) -> None:
    with CREDITS_TSV.open("w", encoding="utf-8", newline="") as fh:
        writer = csv.writer(fh, delimiter="\t", quoting=csv.QUOTE_NONE, lineterminator="\n")
        writer.writerow(CREDITS_HEADER)
        writer.writerows(rows)


def art_paths(row_id: str) -> tuple[Path, Path]:
    return ART_DIR / f"{row_id}.webp", ART_DIR / f"{row_id}_thumb.webp"


def title_matches(query: str, text: str) -> bool:
    """At least 75% of the query's meaningful words appear in the title text."""
    needed = {w for w in words(query) if len(w) >= 3 and w not in STOP_WORDS}
    if not needed:
        return False
    found = needed & words(text)
    return len(found) >= ceil(0.75 * len(needed))


def artist_matches(needle: str, artist_text: str) -> bool:
    haystack = fold(artist_text)
    return any(fold(alt).strip() in haystack for alt in needle.split("|") if alt.strip())


def accept(row: Wanted, title: str, meta_text: str, artist_text: str) -> bool:
    if not artist_matches(row.artist, artist_text):
        return False
    if EXCLUDED_TITLE.search(fold(title)):
        return False
    return title_matches(row.query, f"{title} {meta_text}")


def search_aic(row: Wanted) -> Work | None:
    raw = http_get(AIC_SEARCH.format(q=urllib.parse.quote(row.query)))
    if raw is None:
        return None
    for hit in json.loads(raw).get("data") or []:
        if hit.get("is_public_domain") is not True or not hit.get("image_id"):
            continue
        title = hit.get("title") or ""
        artist = (hit.get("artist_display") or "").split("\n")[0]
        if not accept(row, title, "", artist):
            continue
        return Work(
            museum="Art Institute of Chicago",
            title=clean(title),
            artist=clean(artist),
            date=clean(hit.get("date_display") or ""),
            object_url=AIC_OBJECT.format(id=hit["id"]),
            image_url=AIC_IMAGE.format(image_id=hit["image_id"]),
        )
    return None


def search_met(row: Wanted) -> Work | None:
    raw = http_get(MET_SEARCH.format(q=urllib.parse.quote(row.query)))
    if raw is None:
        return None
    for object_id in (json.loads(raw).get("objectIDs") or [])[:MET_CANDIDATES]:
        raw_obj = http_get(MET_OBJECT.format(id=object_id))
        if raw_obj is None:
            continue
        obj = json.loads(raw_obj)
        if obj.get("isPublicDomain") is not True or not obj.get("primaryImage"):
            continue
        title = obj.get("title") or ""
        artist = obj.get("artistDisplayName") or ""
        culture = obj.get("culture") or ""
        meta_text = f"{obj.get('objectName') or ''} {obj.get('classification') or ''}"
        if not accept(row, title, meta_text, f"{artist} {culture}"):
            continue
        return Work(
            museum="The Met",
            title=clean(title),
            artist=clean(artist or culture or "Unknown"),
            date=clean(obj.get("objectDate") or ""),
            object_url=obj.get("objectURL") or "",
            image_url=obj["primaryImage"],
        )
    return None


def find_work(row: Wanted) -> Work | None:
    order = ("aic", "met") if row.prefer == "aic" else ("met", "aic")
    for museum in order:
        work = search_aic(row) if museum == "aic" else search_met(row)
        if work is not None:
            return work
    return None


def trim_inset(img: Image.Image, inset: tuple[float, float, float, float]) -> Image.Image:
    """Cut inset = (left, top, right, bottom) percent off the sides of the image."""
    left, top, right, bottom = inset
    w, h = img.size
    box = (round(w * left / 100), round(h * top / 100), w - round(w * right / 100), h - round(h * bottom / 100))
    return img.crop(box)


def crop_3x2(img: Image.Image, cy: float, inset: tuple[float, float, float, float] = (0, 0, 0, 0)) -> Image.Image:
    """Trim the inset, crop to 3:2 (centre by default, cy for tall images), then resize to 1440x960."""
    rgb = trim_inset(img.convert("RGB"), inset)
    w, h = rgb.size
    if w / h > 1.5:
        new_w = round(h * 1.5)
        x0 = (w - new_w) // 2
        box = (x0, 0, x0 + new_w, h)
    else:
        new_h = round(w / 1.5)
        y0 = round((h - new_h) * cy)
        box = (0, y0, w, y0 + new_h)
    return rgb.crop(box).resize((MAIN_W, MAIN_H), Image.LANCZOS)


def hex_mean(img: Image.Image) -> str:
    r, g, b = (round(v) for v in ImageStat.Stat(img).mean[:3])
    return f"#{r:02X}{g:02X}{b:02X}"


def average_colours(main: Image.Image) -> tuple[str, str]:
    keys = main.crop((0, MAIN_H // 3, MAIN_W, MAIN_H))
    return hex_mean(main), hex_mean(keys)


def webp_total_bytes() -> int:
    return sum(p.stat().st_size for p in ART_DIR.glob("*.webp"))


def write_images(fresh: list[tuple[str, Image.Image]]) -> bool:
    """Save main and thumbnail webp files; lower quality (never size) until under budget."""
    if not fresh:
        return True
    quality = MAIN_QUALITY
    while True:
        drop = MAIN_QUALITY - quality
        for row_id, main in fresh:
            main_path, thumb_path = art_paths(row_id)
            main.save(main_path, "WEBP", quality=quality, method=6)
            thumb = main.resize((THUMB_W, THUMB_H), Image.LANCZOS)
            thumb.save(thumb_path, "WEBP", quality=max(MIN_QUALITY, THUMB_QUALITY - drop), method=6)
        total = webp_total_bytes()
        if total <= SIZE_BUDGET:
            print(f"encoded at quality {quality}, total {total / 1e6:.2f} MB")
            return True
        if quality - 4 < MIN_QUALITY:
            print(f"ERROR: still {total / 1e6:.2f} MB at minimum quality", file=sys.stderr)
            return False
        quality -= 4
        print(f"total {total / 1e6:.2f} MB is over budget, retrying at quality {quality}")


def write_contact_sheet(ids: list[str]) -> None:
    cols, pad, label_h = 6, 12, 30
    cell_h = THUMB_H + label_h
    nrows = ceil(len(ids) / cols)
    sheet = Image.new("RGB", (cols * (THUMB_W + pad) + pad, nrows * (cell_h + pad) + pad), (240, 240, 240))
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.load_default(size=20)
    for idx, row_id in enumerate(ids):
        _, thumb_path = art_paths(row_id)
        with Image.open(thumb_path) as thumb:
            tile = thumb.convert("RGB")
        x = pad + (idx % cols) * (THUMB_W + pad)
        y = pad + (idx // cols) * (cell_h + pad)
        sheet.paste(tile, (x, y))
        draw.text((x, y + THUMB_H + 6), row_id, fill=(20, 20, 20), font=font)
    CONTACT_SHEET.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(CONTACT_SHEET, "JPEG", quality=85)
    print(f"contact sheet: {CONTACT_SHEET}")


def cmd_fetch(force: bool, only: set[str] | None = None) -> int:
    rows = read_wanted()
    if only is not None:
        unknown = only - {row.id for row in rows}
        if unknown:
            print(f"ERROR: not in art_wanted.tsv: {', '.join(sorted(unknown))}", file=sys.stderr)
            return 1
    ART_DIR.mkdir(parents=True, exist_ok=True)
    previous = read_credits()
    credits: dict[str, list[str]] = {}
    fresh: list[tuple[str, Image.Image]] = []
    skipped: list[str] = []

    for row in rows:
        main_path, thumb_path = art_paths(row.id)
        if only is not None and row.id not in only and row.id not in previous:
            continue  # --only never adds a work that is not already in CREDITS.tsv
        refetch = force if only is None else row.id in only  # --only re-fetches exactly the listed ids
        if not refetch and main_path.exists() and thumb_path.exists() and row.id in previous:
            credits[row.id] = [previous[row.id][col] for col in CREDITS_HEADER]
            print(f"[{row.id}] exists, kept")
            continue
        work = find_work(row)
        if work is None:
            skipped.append(row.id)
            print(f"[{row.id}] SKIPPED: no public-domain match in either museum")
            continue
        raw = http_get(work.image_url)
        if raw is None:
            raise ApiDown(f"image not found: {work.image_url}")
        cy = CROP_Y.get(row.id, 0.5)
        with Image.open(BytesIO(raw)) as src:
            main = crop_3x2(src, cy, INSET.get(row.id, (0, 0, 0, 0)))
        avg, avg_keys = average_colours(main)
        credits[row.id] = [
            row.id, work.title, work.artist, work.date, work.museum,
            work.object_url, work.image_url, LICENCE, avg, avg_keys,
        ]
        fresh.append((row.id, main))
        print(f"[{row.id}] {work.museum}: {work.title} | {work.artist} | {work.object_url} | crop_y={cy}")

    if not write_images(fresh):
        return 1
    ordered = [credits[row.id] for row in rows if row.id in credits]
    write_credits(ordered)
    print(f"credits: {CREDITS_TSV} ({len(ordered)} rows)")
    if skipped:
        print(f"skipped: {', '.join(skipped)}")
    write_contact_sheet([row[0] for row in ordered])
    return 0


def cmd_check() -> int:
    problems: list[str] = []
    try:
        credits = read_credits()
    except ValueError as exc:
        print(f"FAIL: {exc}")
        return 1
    if not CREDITS_TSV.exists():
        problems.append("CREDITS.tsv is missing")

    for row_id, row in credits.items():
        main_path, thumb_path = art_paths(row_id)
        if row.get("licence") not in ALLOWED_LICENCES:
            problems.append(f"{row_id}: licence {row.get('licence')!r} is not in {sorted(ALLOWED_LICENCES)}")
        if not main_path.exists():
            problems.append(f"{row_id}: CREDITS row but no file {main_path.name}")
        if not thumb_path.exists():
            problems.append(f"{row_id}: thumbnail {thumb_path.name} is missing")
        for col in ("avg_rgb", "avg_keys_rgb"):
            if not HEX_RE.match(row.get(col) or ""):
                problems.append(f"{row_id}: {col} {row.get(col)!r} is not #RRGGBB")

    webps = sorted(ART_DIR.glob("*.webp"))
    for path in webps:
        if path.name.endswith("_thumb.webp"):
            base = path.name[: -len("_thumb.webp")]
            if base not in credits:
                problems.append(f"{path.name}: thumbnail without a CREDITS row")
        elif path.stem not in credits:
            problems.append(f"{path.name}: no CREDITS row")

    total = webp_total_bytes()
    if total > SIZE_BUDGET:
        problems.append(f"total .webp size {total} bytes is over the {SIZE_BUDGET} byte budget")

    if problems:
        for problem in problems:
            print(f"FAIL: {problem}")
        print(f"check failed: {len(problems)} problem(s)")
        return 1
    print(f"OK: {len(credits)} works, {len(webps)} .webp files, total {total / 1e6:.2f} MB (budget 6 MB)")
    return 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="command", required=True)
    fetch_parser = sub.add_parser("fetch", help="search, download, crop, compress, write credits")
    fetch_parser.add_argument("--force", action="store_true", help="re-fetch works whose files exist")
    fetch_parser.add_argument("--only", help="comma-separated ids: re-fetch just these, keep every other work as it is")
    sub.add_parser("check", help="validate the art folder and CREDITS.tsv")
    args = parser.parse_args(argv)
    try:
        if args.command == "fetch":
            only = {i.strip() for i in args.only.split(",") if i.strip()} if args.only else None
            return cmd_fetch(force=args.force, only=only)
        return cmd_check()
    except ApiDown as exc:
        print(f"ERROR: museum API unavailable: {exc}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
