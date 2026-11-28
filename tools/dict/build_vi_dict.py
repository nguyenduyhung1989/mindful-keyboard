#!/usr/bin/env python3
"""Build the MindfulKey Vietnamese main dictionary (main_vi.dict) from Leipzig corpora.

Pipeline (pure Python standard library, plus one call to the Java dicttool):

    Leipzig *.tar.gz  ->  sentences  ->  tokens + counts + next-word counts
                      ->  vi_wordlist.combined  ->  dicttool_aosp.jar makedict  ->  main_vi.dict

Run it with an isolated interpreter so a stray module next to the corpora cannot be imported:

    python -I -X utf8 build_vi_dict.py \
        --corpus-dir  <folder holding the downloaded vie_*_1M.tar.gz files> \
        --dicttool    <path to dicttool_aosp.jar from Helium314/aosp-dictionaries> \
        --out-dir     tools/dict/out

Inputs
    --corpus-dir   Folder with the Leipzig Corpora Collection tarballs (untrusted data; they are only
                   streamed, never extracted to disk, and only the "-sentences.txt" member is read).
    --corpora      Corpus names to use for building (default: the three below). Each name is the
                   tarball name without ".tar.gz".
    --dicttool     Path to dicttool_aosp.jar. Needs a JDK on PATH or JAVA_HOME set.
Outputs (in --out-dir)
    vi_wordlist.combined   AOSP ".combined" wordlist (words + next-word "bigram=" lines).
    main_vi.dict           Compiled binary dictionary (format version 202, written by dicttool).
    main_vi_phrases.dict   Only if --phrases N > 0: same plus N two-syllable phrase entries that
                           contain a space (EXPERIMENTAL, see README).
    build_stats.json       Counts and parameters of this build.
Main tuning arguments (defaults are what produced the shipped file)
    --min-count-vi      minimum corpus count for a token that looks like a Vietnamese syllable
    --min-count-other   minimum count for English words, names, acronyms (anything else)
    --min-count-single  minimum count for single-letter tokens (mostly initials, so strict)
    --max-bigrams       next-word entries kept per word (best first)
    --min-pair-count    minimum count of a word pair before it may become a next-word entry
    --min-lift          a next word is stored only if P(next|prev) >= min-lift * P(next)
    --stripped-diff / --stripped-max-f
                        drop accent-less spellings ("nguoi") of much commoner accented words
Kept tokens contain only A-Z, a-z and the precomposed Vietnamese letters (including d-stroke and
all tone marks). Tokens with digits, other scripts, URLs, e-mails, hyphens or apostrophes inside are
dropped, and a dropped token breaks the next-word chain (so "nam 2022 tai" gives no nam->tai pair).

Notes on the AOSP static format that this script relies on (verified, see README):
    * Next words are written in corpus order: for each word the best next word gets the top level and
      every following one the highest level whose native score stays below the previous one (see
      place_bigram). Very common targets that cannot be placed below the previous one are skipped.
    * A bigram's stored probability is a 4-bit level relative to the *target word's* unigram
      probability u:  level = floor((f - (1 + u + step/2)) / step), step = (255 - u) / 16.5.
      At run time the native code scores the pair as u + int((level + 1) * step). A bigram f that is
      not above u therefore collapses to level 0 and the ordering is lost, so f is computed here
      from the wanted order, not copied from a count.
    * dicttool_aosp.jar (2017) writes format 202, which has no beginning-of-sentence entry, so
      sentence-start prediction cannot be shipped in this file.
"""

import argparse
import hashlib
import json
import math
import os
import re
import subprocess
import sys
import tarfile
import unicodedata
from collections import Counter, defaultdict

DEFAULT_CORPORA = ["vie_news_2022_1M", "vie_news_2020_1M", "vie_wikipedia_2021_1M"]

# --------------------------------------------------------------------------------------------
# Character classes
# --------------------------------------------------------------------------------------------
VI_LOWER = (
    "àáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵđ"
)
VI_UPPER = VI_LOWER.upper()
LETTERS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ" + VI_LOWER + VI_UPPER
TOKEN_RE = re.compile("[" + re.escape(LETTERS) + "]+")  # used with fullmatch

# Rough Vietnamese syllable shape. Only used to pick a count threshold, never to reject a word.
_V = "aeiouyàáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵ"
SYLLABLE_RE = re.compile(
    r"(?:ngh|ng|nh|ch|gh|gi|kh|ph|th|tr|qu|[bcdđghklmnpqrstvx])?"
    r"[" + _V + r"]+(?:ch|ng|nh|[cmnpt])?"
)

ASCII_ONLY_RE = re.compile(r"[A-Za-z]+")


def is_edge_punct(ch):
    """Characters that may surround a word and are not part of it (punctuation, symbols, quotes)."""
    cat = unicodedata.category(ch)
    return cat[0] in ("P", "S") or ch in " ​﻿"


class Chunker:
    """Splits a sentence on whitespace and classifies each chunk; results are memoised.

    A chunk is usable if, after removing punctuation at both ends, it is made only of LETTERS.
    Each usable chunk reports whether punctuation was stripped before/after it; that punctuation
    breaks the next-word chain. An unusable chunk (digits, URL, hyphenated, other scripts...) also
    breaks the chain.
    """

    def __init__(self):
        self.memo = {}

    def classify(self, chunk):
        hit = self.memo.get(chunk)
        if hit is not None:
            return hit
        start, end = 0, len(chunk)
        while start < end and is_edge_punct(chunk[start]):
            start += 1
        while end > start and is_edge_punct(chunk[end - 1]):
            end -= 1
        core = chunk[start:end]
        if core and TOKEN_RE.fullmatch(core) and len(core) <= 30 and not re.search(r"(.)\1\1", core):
            res = (core, start > 0, end < len(chunk))
        else:
            res = (None, False, False)
        self.memo[chunk] = res
        return res


def iter_sentences(tar_path):
    """Yield sentences from the '-sentences.txt' member of a Leipzig tarball (streamed)."""
    with tarfile.open(tar_path, "r|gz") as tf:
        for member in tf:
            if member.isfile() and member.name.endswith("-sentences.txt"):
                handle = tf.extractfile(member)
                for raw in handle:
                    parts = raw.decode("utf-8", "replace").rstrip("\r\n").split("\t", 1)
                    if len(parts) == 2:
                        yield unicodedata.normalize("NFC", parts[1])
                return
    raise RuntimeError("no -sentences.txt member in " + tar_path)


def sentence_hash(sentence):
    norm = " ".join(sentence.lower().split())
    return hashlib.blake2b(norm.encode("utf-8"), digest_size=8).digest()


def is_title(core):
    return len(core) > 0 and core[0].isupper() and core[1:].islower()


def has_lower(sentence):
    return any(c.islower() for c in sentence)


def tokenize(chunker, sentence):
    """Return list of (core, break_before, break_after) or None for unusable chunks."""
    out = []
    for chunk in sentence.split():
        core, pre, post = chunker.classify(chunk)
        out.append((core, pre, post) if core is not None else None)
    return out


# --------------------------------------------------------------------------------------------
# Counting
# --------------------------------------------------------------------------------------------
def pass1(corpus_paths, chunker):
    """Count total occurrences per lowercase key and case votes per surface form."""
    totals = Counter()
    votes = defaultdict(Counter)
    seen = set()
    stats = {"sentences": 0, "duplicates": 0, "caps_sentences": 0, "tokens": 0, "per_corpus": {}}
    for path in corpus_paths:
        n_before = stats["sentences"]
        for sent in iter_sentences(path):
            h = sentence_hash(sent)
            if h in seen:
                stats["duplicates"] += 1
                continue
            seen.add(h)
            stats["sentences"] += 1
            caps_only = not has_lower(sent)
            if caps_only:
                stats["caps_sentences"] += 1
            for i, tok in enumerate(tokenize(chunker, sent)):
                if tok is None:
                    continue
                core = tok[0]
                key = core.lower()
                totals[key] += 1
                stats["tokens"] += 1
                # Sentence-initial words are capitalised by grammar, and all-caps headlines say
                # nothing about the normal spelling, so neither may vote for a capitalisation.
                if i == 0 or caps_only:
                    continue
                votes[key][core] += 1
        stats["per_corpus"][os.path.basename(path)] = stats["sentences"] - n_before
        print("  pass 1: %s done, %d unique sentences so far" % (os.path.basename(path), stats["sentences"]),
              flush=True)
    return totals, votes, stats


def pass2(corpus_paths, chunker, key_to_id):
    """Count adjacent pairs (ids a,b) among kept words; pair id = a * V + b."""
    v = len(key_to_id)
    pairs = Counter()
    seen = set()
    for path in corpus_paths:
        for sent in iter_sentences(path):
            h = sentence_hash(sent)
            if h in seen:
                continue
            seen.add(h)
            prev_id = -1
            for tok in tokenize(chunker, sent):
                if tok is None:
                    prev_id = -1
                    continue
                core, pre, post = tok
                cur = key_to_id.get(core.lower(), -1)
                if pre:
                    prev_id = -1
                if prev_id >= 0 and cur >= 0:
                    pairs[prev_id * v + cur] += 1
                prev_id = -1 if post else cur
        print("  pass 2: %s done, %d distinct pairs so far" % (os.path.basename(path), len(pairs)),
              flush=True)
    return pairs


# --------------------------------------------------------------------------------------------
# Word selection and probabilities
# --------------------------------------------------------------------------------------------
def best_surface(key, votes):
    counter = votes.get(key)
    if not counter:
        return key  # only seen sentence-initially or in headlines: fall back to lower case
    (top, top_n), = counter.most_common(1)
    if len(top) > 1 and top.isupper():
        others = [(s, n) for s, n in counter.most_common() if not s.isupper()]
        if others and others[0][1] >= 0.3 * top_n:
            return others[0][0]
    return top


def strip_marks(word):
    """Remove all tone and vowel marks (and map d-stroke to d): 'người' -> 'nguoi'."""
    word = word.replace("đ", "d")
    return "".join(c for c in unicodedata.normalize("NFD", word) if not unicodedata.combining(c))


def drop_unaccented_typos(kept, f_of, args):
    """Find plain-ASCII words that are just the accent-less spelling of a far commoner word.

    Web text often drops the marks ("nguoi", "khong"). If such a spelling stayed in the
    dictionary, a typed "nguoi" would count as an exact, correct word and could outrank "người".
    A spelling is dropped when its f is below --stripped-max-f and the best accented spelling
    has an f at least --stripped-diff higher. Genuine common toneless syllables (la, ma, an...)
    have a high f of their own and survive. Set --stripped-diff 0 to disable.
    """
    if args.stripped_diff <= 0:
        return set()
    best = {}
    for k, f in f_of.items():
        plain = strip_marks(k)
        if plain != k and f > best.get(plain, -1):
            best[plain] = f
    return {k for k, f in f_of.items()
            if k in best and f < args.stripped_max_f and best[k] - f >= args.stripped_diff}


def threshold_for(key, surface, args):
    """Minimum corpus count for a word. Returns None if the word can never be kept.

    Only a lower-case token shaped like a Vietnamese syllable gets the low threshold; names,
    acronyms and foreign words need more evidence. Single capital letters (initials) are dropped.
    """
    if len(key) == 1:
        return args.min_count_single if surface.islower() else None
    if surface.islower() and SYLLABLE_RE.fullmatch(key):
        return args.min_count_vi
    return args.min_count_other


def unigram_f(count, cmin, cmax):
    """Log-scale a count onto 15..254 (values below 15 are special in the AOSP format)."""
    span = max(math.log(cmax) - math.log(cmin), 1.0)
    return 15 + int(round((math.log(count) - math.log(cmin)) / span * (254 - 15)))


def bigram_level(u, f):
    """Replicates the dicttool encoder: the 4-bit level stored for bigram value f."""
    step = (255 - u) / 16.5
    return max(0, min(int((f - (1 + u + step / 2)) / step), 15))


def native_bigram_score(u, level):
    """Score the native code gives a next word: u + int((level + 1) * (255 - u) / 16.5)."""
    return u + int((level + 1) * ((255 - u) / 16.5))


def place_bigram(u, prev_score):
    """Choose (bigram f, resulting score) for a target with unigram f u.

    Picks the highest level whose native score is strictly below prev_score (None = no limit), so
    the next words come out in corpus order. Returns None if no level fits, which happens for very
    common targets (u near 255) that would outrank the previous next word whatever we write.
    """
    for level in range(15, -1, -1):
        score = native_bigram_score(u, level)
        if prev_score is not None and score >= prev_score:
            continue
        fs = [f for f in range(256) if bigram_level(u, f) == level]
        if fs:
            return fs[len(fs) // 2], score
    return None


# --------------------------------------------------------------------------------------------
# Output
# --------------------------------------------------------------------------------------------
def write_combined(path, header, words, bigrams, extra_words=None):
    """words: list of (surface, f); bigrams: surface -> list of (target surface, f)."""
    with open(path, "w", encoding="utf-8", newline="\n") as out:
        out.write(header + "\n")
        for surface, f in words:
            out.write(" word=%s,f=%d\n" % (surface, f))
            for target, bf in bigrams.get(surface, []):
                out.write("  bigram=%s,f=%d\n" % (target, bf))
        for surface, f in extra_words or []:
            out.write(" word=%s,f=%d\n" % (surface, f))


def compile_dict(java, jar, combined, dict_path):
    cmd = [java, "-jar", jar, "makedict", "-s", combined, "-d", dict_path]
    res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if res.returncode != 0 or not os.path.exists(dict_path):
        sys.stderr.write(res.stdout[-2000:] + res.stderr[-2000:])
        raise SystemExit("dicttool failed for " + combined)


def find_java():
    home = os.environ.get("JAVA_HOME")
    if home:
        for name in ("java.exe", "java"):
            cand = os.path.join(home, "bin", name)
            if os.path.exists(cand):
                return cand
    return "java"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--corpus-dir", required=True)
    ap.add_argument("--corpora", nargs="+", default=DEFAULT_CORPORA)
    ap.add_argument("--dicttool", required=True)
    ap.add_argument("--out-dir", required=True)
    ap.add_argument("--min-count-vi", type=int, default=10)
    ap.add_argument("--min-count-other", type=int, default=25)
    ap.add_argument("--min-count-single", type=int, default=500)
    ap.add_argument("--max-bigrams", type=int, default=10)
    ap.add_argument("--min-pair-count", type=int, default=3)
    ap.add_argument("--min-lift", type=float, default=1.5,
                    help="keep a next word only if P(next|prev) is this many times P(next)")
    ap.add_argument("--stripped-diff", type=int, default=80,
                    help="drop accent-less spellings whose f is this much below the accented one (0 = off)")
    ap.add_argument("--stripped-max-f", type=int, default=100)
    ap.add_argument("--phrases", type=int, default=0,
                    help="also build main_vi_phrases.dict with this many two-syllable phrase entries")
    ap.add_argument("--min-phrase-count", type=int, default=60)
    ap.add_argument("--min-phrase-pmi", type=float, default=6.0)
    ap.add_argument("--date", type=int, default=1795000000,
                    help="dictionary header date (fixed by default so builds are reproducible)")
    ap.add_argument("--dict-version", type=int, default=100)
    args = ap.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)
    paths = [os.path.join(args.corpus_dir, name + ".tar.gz") for name in args.corpora]
    for p in paths:
        if not os.path.exists(p):
            raise SystemExit("missing corpus file: " + p)

    chunker = Chunker()
    print("pass 1: counting words", flush=True)
    totals, votes, stats = pass1(paths, chunker)

    floor = min(args.min_count_vi, args.min_count_other, args.min_count_single)
    surface = {}
    kept = {}
    for k, c in totals.items():
        if c < floor:
            continue
        surf = best_surface(k, votes)
        need = threshold_for(k, surf, args)
        if need is not None and c >= need:
            kept[k] = c
            surface[k] = surf
    print("kept %d of %d token types" % (len(kept), len(totals)), flush=True)
    cmin, cmax = min(kept.values()), max(kept.values())
    f_of = {k: unigram_f(c, cmin, cmax) for k, c in kept.items()}
    dropped = drop_unaccented_typos(kept, f_of, args)
    print("dropped %d accent-less spellings of much commoner accented words, e.g. %s"
          % (len(dropped), " ".join(sorted(dropped, key=lambda k: -totals[k])[:25])), flush=True)
    for k in dropped:
        del kept[k]
        del f_of[k]
    keys = sorted(kept, key=lambda k: (-kept[k], k))
    key_to_id = {k: i for i, k in enumerate(keys)}

    print("pass 2: counting next words", flush=True)
    pairs = pass2(paths, chunker, key_to_id)
    v = len(keys)
    nexts = defaultdict(list)
    for pid, count in pairs.items():
        if count >= args.min_pair_count:
            nexts[pid // v].append((count, pid % v))

    bigrams = {}
    n_bigrams = 0
    total_tokens = sum(kept.values())
    for a, lst in nexts.items():
        lst.sort(key=lambda t: (-t[0], t[1]))
        entries = []
        prev_score = None
        for count, b in lst:
            if len(entries) >= args.max_bigrams:
                break
            # Lift = P(next | prev) / P(next). Pairs that are merely two common words side by side
            # (lift near 1) say nothing about the previous word, so they are not stored.
            lift = (count / kept[keys[a]]) / (kept[keys[b]] / total_tokens)
            if lift < args.min_lift:
                continue
            placed = place_bigram(f_of[keys[b]], prev_score)
            if placed is None:
                continue
            bigram_f, prev_score = placed
            entries.append((surface[keys[b]], bigram_f))
        if entries:
            bigrams[surface[keys[a]]] = entries
            n_bigrams += len(entries)

    words = [(surface[k], f_of[k]) for k in keys]
    header = "dictionary=main:vi,locale=vi,description=Vietnamese (MindfulKey),date=%d,version=%d" % (
        args.date, args.dict_version)
    combined = os.path.join(args.out_dir, "vi_wordlist.combined")
    write_combined(combined, header, words, bigrams)
    dict_path = os.path.join(args.out_dir, "main_vi.dict")
    compile_dict(find_java(), args.dicttool, combined, dict_path)

    n_phrases = 0
    if args.phrases > 0:
        total_tokens = sum(kept.values())
        cands = []
        for pid, count in pairs.items():
            if count < args.min_phrase_count:
                continue
            a, b = divmod(pid, v)
            if len(keys[a]) < 2 or len(keys[b]) < 2:
                continue
            pmi = math.log2(count * total_tokens / (kept[keys[a]] * kept[keys[b]]))
            if pmi >= args.min_phrase_pmi:
                cands.append((count, a, b))
        cands.sort(key=lambda t: (-t[0], t[1], t[2]))
        extra = []
        for count, a, b in cands[: args.phrases]:
            extra.append(("%s %s" % (surface[keys[a]], surface[keys[b]]), unigram_f(count, cmin, cmax)))
        n_phrases = len(extra)
        pcombined = os.path.join(args.out_dir, "vi_wordlist_phrases.combined")
        write_combined(pcombined, header, words, bigrams, extra)
        compile_dict(find_java(), args.dicttool, pcombined, os.path.join(args.out_dir, "main_vi_phrases.dict"))
        os.remove(pcombined)

    info = {
        "corpora": args.corpora,
        "unique_sentences": stats["sentences"],
        "duplicate_sentences_skipped": stats["duplicates"],
        "all_caps_sentences": stats["caps_sentences"],
        "per_corpus_unique_sentences": stats["per_corpus"],
        "valid_tokens": stats["tokens"],
        "token_types_seen": len(totals),
        "accentless_spellings_dropped": len(dropped),
        "words_kept": len(words),
        "words_with_next_words": len(bigrams),
        "next_word_entries": n_bigrams,
        "phrase_entries": n_phrases,
        "phrase_examples": [w for w, _ in extra[:40]] if args.phrases > 0 else [],
        "dict_bytes": os.path.getsize(dict_path),
        "combined_bytes": os.path.getsize(combined),
        "parameters": {k: getattr(args, k.replace("-", "_")) for k in
                       ("min-count-vi", "min-count-other", "min-count-single", "max-bigrams",
                        "min-pair-count", "min-lift", "stripped-diff", "stripped-max-f", "phrases",
                        "min-phrase-count", "min-phrase-pmi", "date", "dict-version")},
    }
    with open(os.path.join(args.out_dir, "build_stats.json"), "w", encoding="utf-8", newline="\n") as fh:
        json.dump(info, fh, indent=2, ensure_ascii=False)
        fh.write("\n")
    print(json.dumps(info, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
