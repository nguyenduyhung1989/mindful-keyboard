"""List translatable resource names missing in values-vi and placeholder mismatches.

Usage: python -I tools/i18n/check_vi.py
Covers <string>, <plurals> and <string-array>. Skips donottranslate*.xml, gesture_data.xml
and anything marked translatable="false".
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(ROOT, "android", "app", "src", "main", "res")
SKIP_FILES = ("donottranslate", "gesture_data")
GESTURE_DATA = ("gesture_data_", "background_gathering", "background_gesture_data_links")
ARG = re.compile(r"%(?:(\d+)\$)?([sdfxXc])|%%")
MARKUP = re.compile(r"&lt;[^&]*?&gt;|<ns\d+:g")


def load(folder):
    out = {}
    d = os.path.join(RES, folder)
    if not os.path.isdir(d):
        return out
    for fn in sorted(os.listdir(d)):
        if not fn.endswith(".xml") or fn.startswith(SKIP_FILES):
            continue
        path = os.path.join(d, fn)
        try:
            tree = ET.parse(path)
        except ET.ParseError as e:
            print("PARSE ERROR", path, e)
            sys.exit(2)
        for el in tree.getroot():
            if el.tag not in ("string", "plurals", "string-array"):
                continue
            if el.get("translatable") == "false":
                continue
            name = el.get("name")
            if name.startswith(GESTURE_DATA):
                continue  # HeliBoard gesture data collection, not shipped to MindfulKey users
            if el.tag == "string":
                out[(el.tag, name)] = [raw_text(el)]
            elif el.tag == "plurals":
                out[(el.tag, name)] = [raw_text(i) for i in el if i.tag == "item"]
            else:
                out[(el.tag, name)] = [raw_text(i) for i in el if i.tag == "item"]
    return out


def raw_text(el):
    return ET.tostring(el, encoding="unicode", method="xml").split(">", 1)[1].rsplit("</", 1)[0]


def phs(text):
    """Placeholders as a sorted list: numbered args, %%, \n, and escaped html tags."""
    out = []
    auto = 0
    for m in ARG.finditer(text):
        if m.group(0) == "%%":
            out.append("%%")
        elif m.group(1):
            out.append("%s$" % m.group(1) + m.group(2))
        else:
            auto += 1
            out.append("%d$%s" % (auto, m.group(2)))
    out += ["tag:" + t for t in MARKUP.findall(text)]
    return sorted(out)


def lint_vi_files():
    """Escape problems in the raw text of values-vi: em dash, unescaped apostrophe or quote, @ or ? at the start."""
    bs = chr(92)
    bad = []
    d = os.path.join(RES, "values-vi")
    body = re.compile(r"<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", re.S)
    for fn in sorted(os.listdir(d)):
        if not fn.endswith(".xml"):
            continue
        text = open(os.path.join(d, fn), encoding="utf-8").read()
        for m in body.finditer(text):
            name, val = m.group(1), m.group(2)
            if chr(0x2014) in val:
                bad.append((fn, name, "em dash"))
            if val.startswith('"'):
                continue  # a quoted string may hold apostrophes
            if re.search("(?<!" + re.escape(bs) + ")'", val):
                bad.append((fn, name, "unescaped apostrophe"))
            if re.search("(?<!" + re.escape(bs) + ')"', val):
                bad.append((fn, name, "unescaped double quote"))
            if val[:1] in ("@", "?"):
                bad.append((fn, name, "starts with @ or ?"))
    return bad


def main():
    base, vi = load("values"), load("values-vi")
    missing = [k for k in base if k not in vi]
    print("missing in vi:")
    for k in missing:
        print("  ", k[0], k[1])
    broken = [k for k, v in vi.items() if k in base and any(chr(10) in x.strip() for x in v)]
    print("vi values with a real line break (use backslash-n instead):")
    for k in broken:
        print("  ", k[0], k[1])
    lint = lint_vi_files()
    print("escape or style problems:")
    for fn, name, why in lint:
        print("  ", fn, name, why)
    mism = []
    for k, bvals in base.items():
        if k not in vi:
            continue
        vvals = vi[k]
        if k[0] == "plurals":
            # only compare against the base 'other' item; vi may have fewer items
            b = phs(bvals[-1])
            ok = all(phs(v) == b or phs(v) == phs(bvals[0]) for v in vvals)
            if not ok:
                mism.append(k)
        else:
            if len(bvals) != len(vvals):
                mism.append(k)
            elif any(phs(b) != phs(v) for b, v in zip(bvals, vvals)):
                mism.append(k)
    print("placeholder mismatches:")
    for k in mism:
        print("  ", k[0], k[1])
    print("MISSING COUNT:", len(missing))
    print("MISMATCH COUNT:", len(mism))
    print("LINT COUNT:", len(lint))
    return 1 if missing or mism or lint or broken else 0


if __name__ == "__main__":
    sys.exit(main())
