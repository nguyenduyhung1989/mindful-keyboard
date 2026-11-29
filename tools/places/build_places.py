"""Build the bundled shop, brand and place name list for the keyboard (offline data, built once on a dev machine).

Usage (the pbf and the NSI file are downloaded by hand, see tools/places/README.md):
    <venv>/python -I tools/places/build_places.py --pbf vietnam-latest.osm.pbf --nsi nsi.json \
        --out android/app/src/main/assets/places/places_vi.tsv

Needs pyosmium (pip install osmium) in a virtual environment. Reads two inputs:
  1. an OpenStreetMap extract (ODbL): the `name` and `brand` of shops, amenities, hotels, attractions, ...
  2. name-suggestion-index dist/nsi.json (BSD-3-Clause): canonical spelling of brands, and the brands valid in Vietnam.
Output: one line per name, "name<TAB>locations", best first (chains with many locations first), UTF-8, LF.
"""
import argparse
import json
import os
import pickle
import re
import sys
import unicodedata
from collections import Counter, defaultdict

import osmium

# tags that make an object a place people write the name of; value None = any value except the ones in IGNORED
SHOP_IGNORED = {"no", "vacant", "yes", "unknown"}
AMENITIES = {
    "restaurant", "cafe", "fast_food", "food_court", "bar", "pub", "ice_cream", "bank", "atm", "pharmacy", "fuel",
    "marketplace", "cinema", "theatre", "clinic", "hospital", "doctors", "dentist", "school", "university", "college",
    "kindergarten", "library", "post_office", "bus_station", "charging_station", "car_wash", "car_rental",
    "arts_centre", "community_centre", "nightclub", "veterinary", "language_school", "driving_school",
}
TOURISM = {"hotel", "hostel", "guest_house", "motel", "resort", "attraction", "museum", "gallery", "theme_park",
           "zoo", "aquarium", "apartment", "camp_site", "viewpoint"}
LEISURE = {"park", "fitness_centre", "sports_centre", "stadium", "water_park", "swimming_pool", "garden",
           "golf_course", "amusement_arcade", "marina", "resort", "dance"}
PLACES = {"city", "town", "suburb"}
OFFICES = {"company", "government", "insurance", "telecommunication", "ngo", "estate_agent", "travel_agent"}
HISTORIC = {"monument", "castle", "memorial", "archaeological_site", "ruins", "temple", "citywalls"}
OTHER = {("railway", "station"), ("aeroway", "aerodrome"), ("aeroway", "terminal"), ("building", "retail"),
         ("landuse", "retail"), ("man_made", "tower"), ("natural", "peak"), ("natural", "bay"),
         ("natural", "beach"), ("natural", "cave_entrance")}

# names that only say what kind of place it is
GENERIC = {
    "cua hang", "quan", "quan an", "quan ca phe", "ca phe", "cafe", "coffee", "nha hang", "ngan hang", "nha thuoc",
    "hieu thuoc", "truong hoc", "benh vien", "cho", "sieu thi", "tap hoa", "tiem tap hoa", "khach san", "nha nghi",
    "tram xang", "cay xang", "phong kham", "van phong", "cong ty", "cong vien", "nha van hoa", "buu dien",
    "restaurant", "shop", "store", "bank", "hotel", "pharmacy", "market", "school", "hospital", "supermarket",
    "bar", "pub", "karaoke", "spa", "salon", "gym", "atm", "bus station", "gas station", "convenience store",
    "mini mart", "minimart", "tiem", "xe may", "sua chua xe", "rua xe", "tiem cat toc", "tiem thuoc tay",
    "sua xe", "homestay", "com", "bun", "pho", "banh mi", "nha", "tra sua", "pho bo", "bia hoi", "com tam", "com chay",
    "quan chay", "can tin", "vuon hoa", "phong cho thue", "nha tro", "fuel station", "petrol station", "gas station",
    "com binh dan", "bun bo hue", "hotel", "guest house", "dai ly", "van phong", "toa nha", "khu pho", "nha nghi",
}
# names that start with a word that only says what kind of place it is, or that are no shops: schools, wards, ATMs, ...
DROP_PREFIXES = (
    "truong ", "to dan pho", "nha van hoa", "dai liet si", "to quoc", "tram y te", "atm ", "diem ", "phong ",
    "nha tro", "ubnd", "uy ban", "cay xang", "cua hang", "tiem ", "quan ", "sua ", "rua ", "ban ", "khu pho", "xa ",
    "phuong ", "thon ", "ap ", "chi nhanh", "van phong", "trung tam y te", "cong ty ", "cong an", "benh xa",
)
DROP_SUFFIXES = (" atm", " cdm", " crm", " pgd", " express")
ADDRESS = re.compile(
    r"(\d+\s*/\s*\d+|\bsố\s*\d|\bso\s*\d|\bngõ\b|\bngách\b|\bhẻm\b|\bkm\s*\d|\bqlo?\s*\d|http|www\.|@|\.com\b|\.vn\b|;|,|\|)",
    re.IGNORECASE)
BRANCH_SPLIT = re.compile(r"\s+[-–—]\s+|\s*\(.*$")
MAX_LEN = 40
CURATED_BONUS = 30
MIN_LEN = 3


def fold(text):
    """Lower case without tone and shape marks: 'Phúc Long' -> 'phuc long'."""
    decomposed = unicodedata.normalize("NFD", text.replace("đ", "d").replace("Đ", "D"))
    return "".join(c for c in decomposed if unicodedata.category(c) != "Mn").lower()


def is_latin(char):
    return unicodedata.name(char, "").startswith("LATIN")


def has_marks(text):
    return fold(text).lower() != text.lower()


def norm(text):
    return re.sub(r"\s+", " ", unicodedata.normalize("NFC", text)).strip(" -–—.,'\"*")


def clean(raw):
    """The usable form of a raw name, or None for junk (numbers, addresses, lower case scraps, too long or short)."""
    name = norm(raw)
    name = norm(BRANCH_SPLIT.sub("", name))  # "Circle K - Nguyen Trai", "Highlands (Vincom)" -> the brand part
    if not (MIN_LEN <= len(name) <= MAX_LEN):
        return None
    letters = [c for c in name if c.isalpha()]
    if len(letters) < 2 or ADDRESS.search(name):
        return None
    if not any(c.isupper() for c in name):
        return None  # all lower case scraps
    if name[0].isdigit() and len(name.split()) > 1 and name.split()[0].isdigit():
        return None  # "123 Nguyen Trai" style
    folded = fold(name)
    if folded in GENERIC or folded.startswith(DROP_PREFIXES) or folded.endswith(DROP_SUFFIXES):
        return None
    if any(not is_latin(c) for c in letters):
        return None  # Chinese, Korean, ... spellings
    first = next(c for c in name if c.isalpha())
    if not first.isupper() and not name[0].isdigit():
        return None  # "rạp chiếu phim CGV": starts with a lower case word
    words = name.split()
    if len(words) > 6:
        return None
    if len(words) >= 3 and any(a.islower() and b.isupper() for w in words for a, b in zip(w, w[1:])):
        return None  # two names glued together: "Phuc Long Coffee & TeaPho Quang"
    return name


def tidy_case(name):
    """ALL CAPS names get normal capitals, short words (ABC, KFC, BIDV) stay upper case."""
    letters = [c for c in name if c.isalpha()]
    if len(letters) < 5 or not all(c.isupper() for c in letters):
        return name
    words = name.split(" ")
    if len(words) < 2 and len(letters) < 7:
        return name
    return " ".join(w if len(w) <= 3 else w[:1] + w[1:].lower() for w in words)


def case_quality(name):
    """Higher is the nicer spelling to show: mixed case beats all caps beats all lower case."""
    letters = [c for c in name if c.isalpha()]
    if all(c.isupper() for c in letters):
        return 1
    return 2


class Collector(osmium.SimpleHandler):
    """Counts the raw names per (names of one object, category, has wikidata); cleaning happens later, see tally()."""

    def __init__(self):
        super().__init__()
        self.combos = Counter()
        self.objects = 0

    def category(self, tags):
        shop = tags.get("shop")
        if shop and shop not in SHOP_IGNORED:
            return "shop"
        amenity = tags.get("amenity")
        if amenity in AMENITIES:
            return "amenity"
        if tags.get("tourism") in TOURISM:
            return "tourism"
        if tags.get("leisure") in LEISURE:
            return "leisure"
        if tags.get("office") in OFFICES:
            return "office"
        if tags.get("place") in PLACES:
            return "place"
        if tags.get("historic") in HISTORIC:
            return "historic"
        for key, value in OTHER:
            if tags.get(key) == value:
                return "other"
        return None

    def handle(self, tags):
        category = self.category(tags)
        if category is None:
            return
        self.objects += 1
        raws = tuple(sorted({tags[t] for t in ("name", "brand", "name:vi") if t in tags and tags[t]}))
        if raws:
            self.combos[(raws, category, "wikidata" in tags or "wikipedia" in tags)] += 1

    def node(self, n):
        if n.tags:
            self.handle(n.tags)

    def way(self, w):
        if w.tags:
            self.handle(w.tags)

    def relation(self, r):
        if r.tags:
            self.handle(r.tags)


class Tally:
    def __init__(self):
        self.count = Counter()  # folded key -> objects
        self.spelling = defaultdict(Counter)  # folded key -> spelling -> objects
        self.rich = Counter()  # folded key -> objects with wikidata/wikipedia
        self.kind = defaultdict(Counter)  # folded key -> category -> objects


def tally(combos):
    """Applies clean() to the raw names and counts the objects per folded name."""
    result = Tally()
    for (raws, category, has_wiki), objects in combos.items():
        seen = set()
        for raw in raws:
            name = clean(raw)
            if name is None:
                continue
            key = fold(name)
            if key in seen:
                continue
            seen.add(key)
            result.count[key] += objects
            result.spelling[key][name] += objects
            result.kind[key][category] += objects
            if has_wiki:
                result.rich[key] += objects
    return result


def load_nsi(path):
    """Canonical brand spellings. Returns (canonical: folded key -> display name, vietnam: set of folded keys)."""
    with open(path, encoding="utf-8") as f:
        data = json.load(f)["nsi"]
    canonical = {}
    vietnam = set()
    for path_key, group in data.items():
        if not path_key.startswith("brands/"):
            continue  # skip transit routes, flags, operators, networks
        for item in group.get("items", []):
            tags = item.get("tags", {})
            display = clean(tags.get("brand") or item.get("displayName") or "")
            if display is None:
                continue
            keys = {fold(display)}
            for extra in item.get("matchNames", []):
                keys.add(extra.lower())
            for key in keys:
                canonical.setdefault(key, display)
            if "vn" in item.get("locationSet", {}).get("include", []):
                vietnam.add(fold(display))
    return canonical, vietnam


def load_curated(path):
    """Hand written well-known names with the right spelling, one per line ('#' starts a comment)."""
    names = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.split("#", 1)[0].strip()
            if line:
                names.append(norm(line))
    return names


def build(collector, canonical, vietnam, curated, max_singles, max_bytes):
    rows = []  # (sort tuple, display, count)
    for key, count in collector.count.items():
        display = canonical.get(key)
        if display is None:
            spellings = collector.spelling[key]
            total = sum(spellings.values())
            # mappers often leave the tone marks out ("Phuc Long"): a spelling with marks wins when it is not a rare typo
            marked = [s for s in spellings if has_marks(s) and spellings[s] * 10 >= total]
            pool = marked or list(spellings)
            display = max(pool, key=lambda s: (case_quality(s), spellings[s], s))
            display = tidy_case(display)
        kinds = collector.kind[key]
        shopish = kinds.get("shop", 0) + kinds.get("amenity", 0) + kinds.get("tourism", 0)
        priority = collector.rich[key] * 3 + (1 if len(display.split()) > 1 else 0) + (1 if shopish else 0)
        rows.append((count, priority, display, key))
    for key in vietnam:
        if key not in collector.count:
            rows.append((1, 5, canonical[key], key))  # a Vietnam brand with no mapped location yet
    present = {r[3] for r in rows}
    for name in curated:
        key = fold(name)
        if key not in present:
            rows.append((3, 6, name, key))  # well known, but not (or hardly) mapped
        present.add(key)
    curated_spelling = {fold(n): n for n in curated}
    # a hand written name wins over the mapped spelling and ranks as if it had CURATED_BONUS more locations
    rows = [(count + (CURATED_BONUS if key in curated_spelling else 0), priority, curated_spelling.get(key, display), key)
            for count, priority, display, key in rows]
    chains = [r for r in rows if r[0] >= 2]
    singles = [r for r in rows if r[0] < 2]
    singles.sort(key=lambda r: (-r[1], r[2]))
    chosen = chains + singles[:max_singles]
    chosen.sort(key=lambda r: (-r[0], -r[1], r[2]))
    out, size = [], 0
    for count, _priority, display, _key in chosen:
        line = f"{display}\t{count}\n"
        if size + len(line.encode("utf-8")) > max_bytes:
            break
        out.append(line)
        size += len(line.encode("utf-8"))
    return out, len(chains), len(singles)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--pbf", required=True)
    parser.add_argument("--nsi", required=True)
    parser.add_argument("--curated", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "curated_vi.txt"))
    parser.add_argument("--cache", help="keep the counted names here, so that tuning the filters needs no new read of the pbf")
    parser.add_argument("--out", required=True)
    parser.add_argument("--max-singles", type=int, default=40000)
    parser.add_argument("--max-bytes", type=int, default=2_500_000)
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")

    canonical, vietnam = load_nsi(args.nsi)
    if args.cache and os.path.exists(args.cache):
        with open(args.cache, "rb") as f:
            combos, objects = pickle.load(f)
    else:
        collector = Collector()
        collector.apply_file(args.pbf)  # takes a few minutes for Vietnam
        combos, objects = collector.combos, collector.objects
        if args.cache:
            with open(args.cache, "wb") as f:
                pickle.dump((combos, objects), f)
    collector = tally(combos)
    lines, chains, singles = build(collector, canonical, vietnam, load_curated(args.curated), args.max_singles, args.max_bytes)
    with open(args.out, "w", encoding="utf-8", newline="\n") as f:
        f.writelines(lines)
    print(f"objects with a usable tag: {objects}, distinct names: {len(collector.count)}")
    print(f"chains (2+ locations): {chains}, single names: {singles}, NSI Vietnam brands: {len(vietnam)}")
    print(f"written {len(lines)} names, {sum(len(l.encode('utf-8')) for l in lines)} bytes to {args.out}")


if __name__ == "__main__":
    main()
