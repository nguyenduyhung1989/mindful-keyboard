#!/usr/bin/env python3
"""Evaluate a Vietnamese .combined wordlist against held-out Leipzig sentences.

    python -I -X utf8 eval_vi_dict.py --heldout <vie_mixed_2014_1M.tar.gz> \
        --mine tools/dict/out/vi_wordlist.combined \
        --baseline <aosp-dictionaries>/wordlists/main_vi__experimental.combined \
        [--sample 300] [--seed 42] [--lookup "người tiếng cảm"] [--top 50]

The held-out corpus must NOT be one of the corpora used by build_vi_dict.py. Both wordlists are
scored with the same tokenizer (the one from build_vi_dict.py), so the numbers are comparable.
Next words are ranked by the simulated native score, see read_combined().
Reported: token and type coverage on the sampled sentences, next-word hit rate (is the real next
word among the first 3 / 5 listed next words of the previous word), the top words, and the top
next words for chosen words. Output is Markdown on stdout.
"""

import argparse
import importlib.util
import os
import random
import sys


def load_builder():
    here = os.path.dirname(os.path.abspath(__file__))
    spec = importlib.util.spec_from_file_location("build_vi_dict", os.path.join(here, "build_vi_dict.py"))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def read_combined(path, builder):
    """Return (words: ordered list of (word, f)), (nexts: lowercase word -> next words).

    The next words are ordered the way the native code will rank them, not as written in the
    file: score = u + int((level + 1) * (255 - u) / 16.5), where u is the target word's f and
    level is the 4-bit level the compiler stores for the bigram f (probability_utils.h:40-51).
    """
    words, raw, cur = [], {}, None
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            line = line.rstrip("\n")
            if line.startswith("  bigram=") and cur is not None:
                target, _, bf = line[len("  bigram="):].partition(",f=")
                raw[cur].append((target, int(bf.split(",")[0])))
            elif line.startswith(" word="):
                body = line[len(" word="):]
                w, _, rest = body.partition(",f=")
                f = int(rest.split(",")[0])
                words.append((w, f))
                cur = w.lower()
                raw.setdefault(cur, [])
    unigram = {w.lower(): f for w, f in words}
    nexts = {}
    for word, entries in raw.items():
        scored = []
        for target, bf in entries:
            u = unigram.get(target.lower(), 0)
            step = (255 - u) / 16.5
            scored.append((u + int((builder.bigram_level(u, bf) + 1) * step), target))
        scored.sort(key=lambda t: -t[0])  # stable: ties keep file order
        nexts[word] = [t for _, t in scored]
    return words, nexts


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--heldout", required=True)
    ap.add_argument("--mine", required=True)
    ap.add_argument("--baseline", required=True)
    ap.add_argument("--sample", type=int, default=300)
    ap.add_argument("--seed", type=int, default=42)
    ap.add_argument("--pool", type=int, default=100000, help="sample from the first N sentences")
    ap.add_argument("--lookup", default="người tiếng cảm xin không chúng thời Việt đi làm")
    ap.add_argument("--top", type=int, default=50)
    args = ap.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")

    b = load_builder()
    chunker = b.Chunker()
    pool = []
    for i, sent in enumerate(b.iter_sentences(args.heldout)):
        if i >= args.pool:
            break
        if len(sent.split()) >= 6:
            pool.append(sent)
    rnd = random.Random(args.seed)
    sample = rnd.sample(pool, args.sample)

    lists = {"mine": read_combined(args.mine, b), "baseline": read_combined(args.baseline, b)}
    print("# Held-out evaluation\n")
    print("Held-out corpus: `%s`, %d random sentences (seed %d) from the first %d with >= 6 words.\n"
          % (os.path.basename(args.heldout), args.sample, args.seed, args.pool))

    toks = []  # per sentence: list of (key or None)
    for sent in sample:
        seq = []
        for tok in b.tokenize(chunker, sent):
            if tok is None:
                seq.append(None)
            else:
                core, pre, post = tok
                if pre:
                    seq.append(None)
                seq.append(core.lower())
                if post:
                    seq.append(None)
        toks.append(seq)
    all_tokens = [t for seq in toks for t in seq if t]
    print("Usable tokens in the sample: %d (%d types)\n" % (len(all_tokens), len(set(all_tokens))))

    print("| list | entries | token coverage | type coverage | next-word hit @3 | @5 |")
    print("|---|---|---|---|---|---|")
    for name in ("mine", "baseline"):
        words, nexts = lists[name]
        wset = {w.lower() for w, _ in words}
        tok_hit = sum(1 for t in all_tokens if t in wset)
        types = set(all_tokens)
        type_hit = sum(1 for t in types if t in wset)
        pairs = h3 = h5 = 0
        for seq in toks:
            for a, c in zip(seq, seq[1:]):
                if a and c and a in wset:
                    pairs += 1
                    lst = [x.lower() for x in nexts.get(a, [])]
                    h3 += c in lst[:3]
                    h5 += c in lst[:5]
        print("| %s | %d | %.2f%% | %.2f%% | %.2f%% | %.2f%% |" % (
            name, len(words), 100.0 * tok_hit / len(all_tokens), 100.0 * type_hit / len(types),
            100.0 * h3 / max(pairs, 1), 100.0 * h5 / max(pairs, 1)))
    print("\nNext-word hit rates are over adjacent word pairs whose first word is in the list.\n")

    words, nexts = lists["mine"]
    wset = {w.lower() for w, _ in words}
    oov = {}
    for t in all_tokens:
        if t not in wset:
            oov[t] = oov.get(t, 0) + 1
    print("Most frequent held-out tokens missing from my list: " +
          ", ".join("%s (%d)" % kv for kv in sorted(oov.items(), key=lambda kv: -kv[1])[:20]) + "\n")

    print("## Top %d words (by f)\n" % args.top)
    ranked = sorted(words, key=lambda wf: -wf[1])[: args.top]
    print(", ".join("%s (%d)" % wf for wf in ranked) + "\n")

    print("## Next words\n")
    print("| word | mine (top 5) | experimental (top 3) |")
    print("|---|---|---|")
    for w in args.lookup.split():
        mine = nexts.get(w.lower(), [])[:5]
        base = lists["baseline"][1].get(w.lower(), [])[:3]
        print("| %s | %s | %s |" % (w, " / ".join(mine) or "-", " / ".join(base) or "-"))


if __name__ == "__main__":
    main()
