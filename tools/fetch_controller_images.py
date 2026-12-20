#!/usr/bin/env python3
"""
Fetch real controller photos for PadPilot's picker from Wikimedia Commons, keeping only
freely licensed files (CC0 / CC BY / CC BY-SA / public domain) and recording attribution.

Usage (run from the padpilot/ folder):
    python3 tools/fetch_controller_images.py            # interactive: pick a photo per controller
    python3 tools/fetch_controller_images.py --auto     # take the first freely licensed match
    python3 tools/fetch_controller_images.py --only dualsense stadia
    python3 tools/fetch_controller_images.py --manual dualsense ~/Pictures/ds.png "Sony press image, used with permission"

Images go to app/src/main/assets/controllers/<id>.jpg and credits to CREDITS.txt there,
which the app shows under Power tools → Image credits. CC BY / BY-SA licenses require that
attribution, so keep CREDITS.txt in sync if you replace files by hand.

Manufacturer press images: only use --manual with images you have permission to ship in an
app. Press kits usually allow editorial use only, which doesn't cover bundling them in an app.
"""
import argparse
import json
import re
import shutil
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/controllers"
CREDITS = OUT / "CREDITS.txt"
UA = {"User-Agent": "PadPilot/0.1 (controller pairing app; image fetch script)"}
API = "https://commons.wikimedia.org/w/api.php"

# profile id -> Commons search queries (first that yields results wins)
QUERIES = {
    "dualsense": ["DualSense controller", "DualSense"],
    "dualshock4": ["DualShock 4 controller", "DualShock 4"],
    "dualshock3": ["DualShock 3"],
    "xbox": ["Xbox Series X controller", "Xbox Wireless Controller", "Xbox One S controller"],
    "switch-pro": ["Nintendo Switch Pro Controller"],
    "joycon": ["Joy-Con controllers"],
    "switch2": ["Nintendo Switch 2 Pro Controller", "Joy-Con 2"],
    "stadia": ["Stadia controller"],
    "8bitdo": ["8BitDo controller", "8BitDo SN30 Pro"],
    "gamesir": ["GameSir controller"],
    "shield": ["Nvidia Shield controller", "Shield TV controller"],
    "steam": ["Steam Controller Valve"],
}

FREE = re.compile(r"^(cc0|cc[- ]by(-sa)?[- ]?\d|cc[- ]by(-sa)?$|public domain|pd\b|pdm)", re.I)


def api(params, tries=5):
    url = API + "?" + urllib.parse.urlencode({**params, "format": "json", "formatversion": 2})
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=30) as r:
                data = json.load(r)
            err = data.get("error")
            if err and "busy" in err.get("code", "") and i < tries - 1:
                wait = 10 * (i + 1)
                print(f"  Commons search busy, waiting {wait}s…")
                time.sleep(wait)
                continue
            if err:
                raise RuntimeError(f"Commons API error: {err.get('code')}: {err.get('info')}")
            return data
        except urllib.error.HTTPError as e:
            if e.code == 429 and i < tries - 1:
                wait = 10 * (i + 1)
                print(f"  rate limited, waiting {wait}s…")
                time.sleep(wait)
                continue
            raise


def strip_html(s):
    return re.sub(r"<[^>]+>", "", s or "").strip()


def candidates(query, limit=8):
    data = api({
        "action": "query", "generator": "search", "gsrsearch": f"filetype:bitmap {query}",
        "gsrnamespace": 6, "gsrlimit": limit, "prop": "imageinfo",
        "iiprop": "url|extmetadata|size", "iiurlwidth": 800,
    })
    out = []
    for p in sorted(data.get("query", {}).get("pages", []), key=lambda p: p.get("index", 0)):
        ii = (p.get("imageinfo") or [{}])[0]
        meta = ii.get("extmetadata", {})
        lic = strip_html(meta.get("LicenseShortName", {}).get("value", ""))
        if not FREE.search(lic):
            continue
        out.append({
            "title": p["title"],
            "license": lic,
            "artist": strip_html(meta.get("Artist", {}).get("value", "unknown")) or "unknown",
            "thumb": ii.get("thumburl") or ii.get("url"),
            "page": ii.get("descriptionurl", ""),
        })
    return out


def write_credit(pid, line):
    OUT.mkdir(parents=True, exist_ok=True)
    lines = CREDITS.read_text().splitlines() if CREDITS.exists() else []
    lines = [l for l in lines if not l.startswith(f"{pid}:")]
    lines.append(f"{pid}: {line}")
    CREDITS.write_text("\n".join(lines) + "\n")


def remove_old(pid):
    for ext in ("webp", "png", "jpg", "jpeg"):
        (OUT / f"{pid}.{ext}").unlink(missing_ok=True)


def fetch(pid, auto):
    print(f"\n== {pid}")
    found = []
    for q in QUERIES[pid]:
        found = candidates(q)
        time.sleep(2)
        if found:
            break
    if not found:
        print("  no freely licensed photo found; the app keeps its drawing for this one")
        return
    for i, c in enumerate(found):
        print(f"  [{i}] {c['title']}\n      {c['license']} · {c['artist']}\n      {c['page']}")
    if auto:
        choice = 0
    else:
        ans = input("  pick a number (Enter = 0, s = skip): ").strip().lower()
        if ans == "s":
            return
        choice = int(ans or 0)
    c = found[choice]
    remove_old(pid)
    dest = OUT / f"{pid}.jpg"
    with urllib.request.urlopen(urllib.request.Request(c["thumb"], headers=UA), timeout=60) as r, open(dest, "wb") as f:
        shutil.copyfileobj(r, f)
    write_credit(pid, f"{c['title'].removeprefix('File:')} by {c['artist']}, {c['license']} ({c['page']})")
    print(f"  saved {dest.relative_to(ROOT)}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--auto", action="store_true")
    ap.add_argument("--only", nargs="*")
    ap.add_argument("--manual", nargs=3, metavar=("ID", "FILE", "CREDIT"))
    a = ap.parse_args()
    if a.manual:
        pid, src, credit = a.manual
        ext = Path(src).suffix.lower().lstrip(".")
        if ext not in ("webp", "png", "jpg", "jpeg"):
            sys.exit("image must be webp, png or jpg")
        remove_old(pid)
        OUT.mkdir(parents=True, exist_ok=True)
        shutil.copy(src, OUT / f"{pid}.{ext}")
        write_credit(pid, credit)
        print(f"saved {pid}.{ext}")
        return
    for pid in a.only or QUERIES:
        if pid not in QUERIES:
            print(f"unknown id {pid}; known: {', '.join(QUERIES)}")
            continue
        fetch(pid, a.auto)


if __name__ == "__main__":
    main()
