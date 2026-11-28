# Vietnamese main dictionary (`main_vi.dict`)

This folder builds the Vietnamese main dictionary used by the MindfulKey keyboard (a HeliBoard /
AOSP LatinIME fork). The dictionary has 19,151 words and 85,330 next-word
("bigram") entries. The next-word entries drive next-word prediction and give a small boost to
suggestions while typing.

| File | What it is |
|---|---|
| `build_vi_dict.py` | One reproducible script: Leipzig corpora to `.combined` wordlist to `.dict`. Python standard library only. |
| `eval_vi_dict.py` | Extra (not required by the brief): held-out coverage and next-word evaluation, used for the quality report. |
| `out/vi_wordlist.combined` | Generated wordlist (AOSP `.combined` format). |
| `out/main_vi.dict` | Generated binary dictionary. This is the file to ship. |
| `out/main_vi_phrases.dict` | Extra, only made with `--phrases`: EXPERIMENTAL variant with 11,293 extra entries that contain a space (for example `Việt Nam`). Not verified on a device. |
| `out/build_stats.json` | Extra: counts and parameters of the build that produced the files above. |

## Result of the current build

| | This build | Experimental dict in aosp-dictionaries |
|---|---|---|
| Words | 19,151 | 11,755 |
| Next-word entries | 85,330 (up to 10 per word, 16,937 words have some) | about 3 per word, ordering lost (see below) |
| `.dict` size | 425,960 bytes | 128,328 bytes |
| Token coverage, 300 held-out sentences | 98.55% | 95.66% |
| Real next word among the first 3 / 5 next words (simulated native ranking) | 27.30% / 32.81% | 13.43% / 13.43% |

`main_vi_phrases.dict` is 540,477 bytes. All files are far below the 15 MB limit.

## Sources

Corpora come from the Leipzig Corpora Collection (Wortschatz Leipzig, Universitat Leipzig),
Vietnamese section, https://wortschatz.uni-leipzig.de/en/download/Vietnamese . Files are fetched
from `https://downloads.wortschatz-leipzig.de/corpora/<name>.tar.gz`.

| Corpus (tarball name) | Use | Sentences | Download size |
|---|---|---|---|
| `vie_news_2022_1M` (news, build date 2023-03-23) | build | 1,000,000 (999,264 after duplicate removal) | 231 MB |
| `vie_news_2020_1M` (news) | build | 1,000,000 (997,602 after duplicate removal) | 231 MB |
| `vie_wikipedia_2021_1M` (Wikipedia) | build | 1,000,000 (999,576 after duplicate removal) | 217 MB |
| `vie_mixed_2014_1M` (mixed web, 2014) | held-out evaluation only, never used for building | 1,000,000 | 306 MB |

Direct links: `https://downloads.wortschatz-leipzig.de/corpora/vie_news_2022_1M.tar.gz`,
`.../vie_news_2020_1M.tar.gz`, `.../vie_wikipedia_2021_1M.tar.gz`, `.../vie_mixed_2014_1M.tar.gz`.

The build reads 2,996,442 unique sentences with 70,067,214 usable tokens. The dictionary contains
word forms and counts derived from these sentences; no sentence text is stored in it.

### License and attribution

* The Leipzig Corpora Collection data is distributed under
  [Creative Commons Attribution 4.0 International (CC BY 4.0)](https://creativecommons.org/licenses/by/4.0/).
  This is the statement recorded by the aosp-dictionaries project for exactly these corpora
  (`wordlists/main_vi__experimental.source`: "source lists under CC BY 4.0"). The Leipzig web page
  itself sits behind a bot-check and could not be read automatically, so the license statement
  on that page was NOT re-verified here. Re-check it at
  https://wortschatz.uni-leipzig.de/en/usage before a public release.
* CC BY 4.0 requires attribution: credit the creator (Leipzig Corpora Collection, Universitat
  Leipzig), link the license, and say that the data was changed. Suggested notice for the app's
  "open source licenses" screen:

  > Vietnamese word list derived from the Leipzig Corpora Collection (Wortschatz Leipzig,
  > Universitat Leipzig), https://wortschatz.uni-leipzig.de , licensed under CC BY 4.0
  > (https://creativecommons.org/licenses/by/4.0/). The corpora were tokenised and reduced to word
  > frequencies and next-word statistics; changes were made.

* Standard citation requested by the collection (from memory, not re-verified): D. Goldhahn,
  T. Eckart, U. Quasthoff: "Building Large Monolingual Dictionaries at the Leipzig Corpora
  Collection: From 100 to 200 Languages", Proceedings of LREC 2012.
* The compiler `dicttool_aosp.jar` and the `.combined` format come from
  https://codeberg.org/Helium314/aosp-dictionaries (the jar itself is taken from
  https://github.com/remi0s/aosp-dictionary-tools). Commit used for this build:
  `ff0cd52be8d9530200fefe8b296c53d4f662091e`. Check the repository license (see its `LICENSE`
  file) before redistributing the jar; this repository does not contain the jar.
* The script and this README are part of the MindfulKey repository (GPL-3).

## How the experimental aosp-dictionaries file was made, and what differs here

`main_vi__experimental.dict` was built on 2023-09-16 with `scripts/wordlist.py` and
`scripts/wordlist_combined.py` from Leipzig word lists. Those scripts need a Hunspell dictionary
(spylls) to accept words, count sentence-initial words separately and write `bigram=` lines with
`f=1,2,3`. This build keeps the `.combined` format and the compiler but replaces the word
selection:

* No Hunspell. Words are chosen by count thresholds (see below), so English words common in
  Vietnamese text (`facebook`, `email`, `google`, `window`) and names (`Việt Nam`, `Hà Nội`) are kept.
* The most common capitalisation of each word is kept. Sentence-initial words never vote for a
  capitalisation, so `Việt`, `Hà`, `Nội` stay capitalised and `người` stays lower case.
* Next-word `f` values are computed, not set to 1,2,3. The AOSP static format stores a bigram as
  a 4-bit level relative to the target word's own `f` (`level = floor((f - (1 + u + step/2)) /
  step)`, `step = (255 - u) / 16.5`, `u` = target unigram `f`, verified by compiling probes with
  the jar). A bigram `f` that is not above `u` collapses to level 0, so the experimental file's
  `f=1,2,3` carry no ranking. The native code scores a pair as `u + int((level + 1) * step)`
  (`android/app/src/main/jni/src/dictionary/utils/probability_utils.h:40-51`). This script gives the
  most frequent next word the top level and each following one the highest level whose native
  score stays strictly below the previous word's. A very common target (large `u`) cannot be
  placed below the previous word, so it is skipped; pairs whose lift `P(next|prev) / P(next)` is
  below 1.5 are not stored at all. `eval_vi_dict.py` ranks the next words with this simulated
  native score, but this was not run on a device.

## Rebuild

Requirements: Python 3.9+ (standard library only), a JDK (JAVA_HOME or `java` on PATH),
`dicttool_aosp.jar`, and the corpus tarballs in one folder.

```
git clone https://codeberg.org/Helium314/aosp-dictionaries      # jar is in the repo root
mkdir corpora && cd corpora          # new empty folder: downloads are untrusted data
for n in vie_news_2022_1M vie_news_2020_1M vie_wikipedia_2021_1M vie_mixed_2014_1M; do
  curl -LO https://downloads.wortschatz-leipzig.de/corpora/$n.tar.gz; done
cd ..
python -I -X utf8 tools/dict/build_vi_dict.py --corpus-dir corpora \
    --dicttool aosp-dictionaries/dicttool_aosp.jar --out-dir tools/dict/out
python -I -X utf8 tools/dict/eval_vi_dict.py --heldout corpora/vie_mixed_2014_1M.tar.gz \
    --mine tools/dict/out/vi_wordlist.combined \
    --baseline aosp-dictionaries/wordlists/main_vi__experimental.combined
```

The build took about five minutes on the development machine; memory use was not measured (estimate: a few GB). The tarballs are streamed, never unpacked.
The same inputs and arguments give identical output (the header date is a fixed argument, not the
clock). Add `--phrases 20000` to the build command to also produce the experimental `main_vi_phrases.dict`.
The wordlist can also be recompiled by hand:
`java -jar dicttool_aosp.jar makedict -s tools/dict/out/vi_wordlist.combined -d main_vi.dict`.

## Selection rules (defaults)

* Token = whitespace-separated chunk with punctuation stripped from both ends; it must consist only
  of `A-Z a-z` and the precomposed Vietnamese letters (including `đ Đ` and all tone marks), at most
  30 letters, no letter repeated three times in a row. Anything with digits, other scripts, URLs,
  e-mail addresses, hyphens or apostrophes inside is dropped, and a dropped token or stripped
  punctuation breaks the next-word chain.
* Text is NFC-normalised first. Duplicate sentences across corpora are removed.
* Minimum count: 10 for lower-case syllable-shaped tokens, 25 for names, acronyms and foreign
  words, 500 for single lower-case letters; single capital letters are dropped.
* 177 accent-less spellings of much commoner words (`nguoi`, `khong`, `duong`) are dropped
  (`--stripped-diff 80`, `--stripped-max-f 100`). Otherwise a typed `nguoi` would be an exact
  correct word and could beat `người` once accent-insensitive matching works.
* `f` for words: log-scaled count mapped to 15..254. Up to 10 next words per word, each pair seen
  at least 3 times and with lift of at least 1.5.
* `--phrases N` adds N two-syllable phrases (pair count at least 60, PMI at least 6, both parts at
  least two letters) as entries containing a space. Examples: `Việt Nam`, `đầu tiên`, `thời gian`,
  `sử dụng`, `công ty`. This is experimental; see the K3a report for what is known.

## Known limits

* No sentence-start prediction: `dicttool_aosp.jar` writes format version 202, and the
  beginning-of-sentence entry is only supported from version 402
  (`android/app/src/main/jni/src/dictionary/header/header_policy.h:213`).
* Leipzig text is news and Wikipedia, so informal chat words (`nhé`, `ạ`, `vâng`) are present but
  rarer than in chat apps, and sentence-initial predictions would reflect news style.
* Old and new tone placement (`hòa` / `hoà`) are kept as separate words, as in the corpora.

## Bundled in the app (K3b)

* `android/app/src/main/assets/dicts/main_vi.dict` is a copy of `out/main_vi.dict` (words and next words).
  `out/main_vi_phrases.dict` is **not** shipped: on the emulator it gave no phrase completions
  ("tiếng" still shows no "tiếng việt") and made plain suggestions worse (`nguoi` suggested a cut-off "Ngườ").
* `android/app/src/main/assets/dicts/emoji_vi.dict` is the unmodified Vietnamese emoji dictionary from
  https://codeberg.org/Helium314/aosp-dictionaries (`emoji_cldr_signal_dictionaries/emoji_vi.dict`, 7,912 entries).
  Its data comes from Unicode CLDR (Unicode License V3, https://www.unicode.org/license.txt) and from
  Signal's emoji data (AGPL-3.0). The app is GPL-3.0, which can include AGPL-3.0 code.
* Both are extracted to `files/dicts/vi/` on first use (HeliBoard's asset dictionary mechanism, file names
  `<type>_<language>.dict`), so no download and no network permission is needed.
* Credits are listed in `android/README.md` (Leipzig Corpora CC BY 4.0; CLDR; Signal).
  To refresh `main_vi.dict`, rebuild with the script above and copy `out/main_vi.dict` over the asset.
