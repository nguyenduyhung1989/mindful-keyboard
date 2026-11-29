# Shop, brand and place names (offline list for the suggestion strip)

The keyboard offers names like "Highlands Coffee" or "Phúc Long" when the word being typed starts with a capital letter
(Vietnamese subtype). The list is built once on a dev machine and bundled in the app:
`android/app/src/main/assets/places/places_vi.tsv`. The keyboard never uses the network for this.

## Data sources and licences (checked at the source)

| Source | What is taken | Licence | Checked from |
|---|---|---|---|
| OpenStreetMap, Vietnam extract by Geofabrik (`https://download.geofabrik.de/asia/vietnam-latest.osm.pbf`) | `name`, `name:vi` and `brand` of shops, amenities (restaurant, cafe, bank, pharmacy, fuel, school, hospital, ...), hotels, attractions, parks, companies, cities | ODbL 1.0, attribution "© OpenStreetMap contributors" | The Geofabrik page `download.geofabrik.de/asia/vietnam.html` says "License: ODbL 1.0"; attribution wording from the OSM Foundation attribution guidelines |
| name-suggestion-index 9.x (`name-suggestion-index` on npm, `dist/nsi.json`) | Canonical spelling of brands under `brands/*`, and the brands whose location set includes `vn` | BSD 3-Clause (`LICENSE.md` in the repository, `"license": "BSD-3-Clause"` in `package.json`): the copyright notice must be kept in binary form | The repository `LICENSE.md` |
| `curated_vi.txt` (this folder) | About 200 well-known names with the right tone marks | Written by hand for this project (names are facts), GPL-3.0 like the rest | - |

The derived list `places_vi.tsv` is a derivative database of OpenStreetMap, so it stays under ODbL 1.0; the app is open
source and says so in Settings > About > Licences ("Shop and place names: © OpenStreetMap contributors, ODbL 1.0; brand
names from name-suggestion-index: BSD 3-Clause").

Worldwide brands from name-suggestion-index are only used for their spelling when the same name is also mapped in the
Vietnam extract, so no foreign chains that do not exist in Vietnam end up in the list.

## Rebuild

Needs Python 3 and pyosmium in a virtual environment (outside the repo, together with the downloads):

```
python -m venv work/venv
work/venv/Scripts/python -m pip install osmium
curl -L -o work/vietnam-latest.osm.pbf https://download.geofabrik.de/asia/vietnam-latest.osm.pbf
curl -L -o work/nsi.json https://cdn.jsdelivr.net/npm/name-suggestion-index/dist/nsi.json
work/venv/Scripts/python -I tools/places/build_places.py --pbf work/vietnam-latest.osm.pbf --nsi work/nsi.json \
    --cache work/combos.pkl --out android/app/src/main/assets/places/places_vi.tsv
```

Do not commit the raw extract (about 330 MB). Reading the extract takes about 7 minutes; `--cache` keeps the counted
names so that changing the filters only takes seconds.

## What the script does

1. Reads every node, way and relation with a shop/amenity/tourism/leisure/office/place/historic tag and takes its
   `name`, `name:vi` and `brand`.
2. Cleans: drops pure numbers, addresses (`12/3`, `số 5`, `ngõ`, e-mail, links), names longer than 40 characters or with
   more than 6 words, names that start with a lower case word, non-Latin spellings, names that only say what the place is
   ("Quán cà phê", "Cửa hàng"), schools, wards, ATMs and similar.
   A branch suffix is cut ("Circle K - Nguyễn Trãi" gives "Circle K").
3. Merges spellings that differ only in case or tone marks. The spelling with tone marks wins unless it is a rare
   typo; ALL CAPS names are written in normal capitals (short words such as ABC, KFC stay).
4. Counts the locations per name. Keeps every chain (2 or more locations) and the best single names (well-known and
   multi-word ones first) up to a size cap, sorted by locations, best first. Hand written names win over the mapped spelling.

File format: UTF-8, LF, one line per name, `name<TAB>locations`, best first.

## How the keyboard uses it

`latin/places/PlaceNames.kt`: loaded on a background thread the first time it is needed (never on the typing path),
looked up by the typed word without case and tone marks. A name matches when its first word, or the name without spaces,
starts with the typed word. Rank is the order in the file (chains first).
