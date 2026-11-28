#!/usr/bin/env python3
"""
Downloads REAL, freely-licensed photos from Wikipedia / Wikimedia Commons and stores them in the app
so they work offline on the head unit:
  - app/src/main/assets/photos/models/<slug>.jpg   one photo per encyclopedia model (article lead image)
  - app/src/main/assets/photos/candidates/red_N.jpg   red Mazda6 (GH, 2008-2012) candidates, ranked by colour
  - app/src/main/assets/photos/credits.json            author + licence for every file (shown in the app)
Runs in GitHub Actions (the build machine has internet). Requires: requests, pillow.
"""
import io, json, os, re, sys, time, colorsys
import requests
from PIL import Image

UA = {"User-Agent": "Mazda6SmartSystem/3.0 (https://github.com/maki40832-bot/Mazda6-Smart-System)"}
ROOT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets")
OUT = os.path.join(ROOT, "photos")
os.makedirs(os.path.join(OUT, "models"), exist_ok=True)
credits = {}

def slug(s): return re.sub(r"[^a-z0-9]+", "_", s.lower()).strip("_")

def get(url, **params):
    for i in range(4):
        try:
            r = requests.get(url, params=params, headers=UA, timeout=30)
            if r.status_code == 200: return r
        except Exception as e:
            print("retry", url, e)
        time.sleep(2 + i * 3)
    return None

def strip_html(s): return re.sub(r"<[^>]+>", "", s or "").strip()

def file_info(titles, width):
    """Commons file metadata (url scaled to width, author, licence)."""
    r = get("https://commons.wikimedia.org/w/api.php", action="query", format="json", prop="imageinfo",
            iiprop="url|extmetadata|size", iiurlwidth=width, titles="|".join(titles))
    out = {}
    if not r: return out
    for p in r.json().get("query", {}).get("pages", {}).values():
        ii = (p.get("imageinfo") or [None])[0]
        if not ii: continue
        md = ii.get("extmetadata", {})
        out[p["title"]] = {
            "thumb": ii.get("thumburl") or ii.get("url"),
            "page": ii.get("descriptionurl"),
            "author": strip_html(md.get("Artist", {}).get("value", "")),
            "license": strip_html(md.get("LicenseShortName", {}).get("value", "")),
        }
    return out

def save_jpeg(data, path, max_w):
    im = Image.open(io.BytesIO(data)).convert("RGB")
    if im.width > max_w:
        im = im.resize((max_w, int(im.height * max_w / im.width)), Image.LANCZOS)
    im.save(path, "JPEG", quality=82, optimize=True, progressive=True)
    return im

def red_score(im):
    """Share of strongly red pixels (car paint) in the image."""
    small = im.resize((96, int(96 * im.height / im.width)))
    px = list(small.getdata()); red = 0
    for r, g, b in px:
        h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
        if (h < 0.035 or h > 0.95) and s > 0.5 and v > 0.25: red += 1
    return red / len(px)

# ---------- 1. encyclopedia model photos ----------
LOG = []
cred_path = os.path.join(OUT, "credits.json")
if os.path.exists(cred_path):
    credits.update(json.load(open(cred_path, encoding="utf-8")))
enc = json.load(open(os.path.join(ROOT, "encyclopedia.json"), encoding="utf-8"))
for m in enc["makers"]:
    for mo in m["models"]:
        wiki = mo["wiki"]; name = slug(wiki) + ".jpg"
        if os.path.exists(os.path.join(OUT, "models", name)):
            continue
        r = get("https://en.wikipedia.org/w/api.php", action="query", format="json", prop="pageimages",
                piprop="thumbnail|name", pithumbsize=500, redirects=1, titles=wiki)
        if not r:
            LOG.append(f"{wiki}: api failed"); continue
        pages = list(r.json().get("query", {}).get("pages", {}).values())
        p = pages[0] if pages else {}
        src = (p.get("thumbnail") or {}).get("source")
        if not src or ".svg" in src.lower():
            LOG.append(f"{wiki}: no free lead image"); continue
        time.sleep(0.4)
        img = get(src)
        if not img:
            LOG.append(f"{wiki}: download failed {src}"); continue
        try:
            save_jpeg(img.content, os.path.join(OUT, "models", name), 500)
        except Exception as e:
            LOG.append(f"{wiki}: bad image {e}"); continue
        ftitle = "File:" + p.get("pageimage", "")
        info = file_info([ftitle], 500).get(ftitle, {})
        credits["models/" + name] = {"file": ftitle, "page": info.get("page", ""), "author": info.get("author", ""),
                                     "license": info.get("license", "")}
        LOG.append(f"{wiki}: ok")
        time.sleep(0.4)
os.makedirs(os.path.join(os.path.dirname(__file__), "out"), exist_ok=True)
open(os.path.join(os.path.dirname(__file__), "out", "fetch_log.txt"), "w").write("\n".join(LOG))
print("\n".join(LOG))

# ---------- 3. background road photos (candidates; one is picked by hand) ----------
if not os.path.isdir(os.path.join(OUT, "bg")):
    os.makedirs(os.path.join(OUT, "bg_candidates"), exist_ok=True)
    seen = []
    for q in ["Wadi Rum road", "desert road sunset", "Oman road mountains", "desert highway dusk",
              "road through desert evening", "Jebel Akhdar road"]:
        r = get("https://commons.wikimedia.org/w/api.php", action="query", format="json", list="search",
                srnamespace=6, srlimit=20, srsearch=q)
        if not r: continue
        for h in r.json().get("query", {}).get("search", []):
            if h["title"] not in seen and re.search(r"\.jpe?g$", h["title"], re.I): seen.append(h["title"])
    n = 0
    for i in range(0, len(seen), 25):
        infos = file_info(seen[i:i + 25], 1280)
        for t, info in infos.items():
            if n >= 16 or not info.get("thumb"): continue
            img = get(info["thumb"])
            if not img: continue
            try:
                im = Image.open(io.BytesIO(img.content)).convert("RGB")
                if im.width < im.height * 1.3: continue
                n += 1
                name = f"bg_candidates/bg_{n}.jpg"
                save_jpeg(img.content, os.path.join(OUT, name), 1280)
                credits[name] = {"file": t, **{k: info[k] for k in ("page", "author", "license")}}
            except Exception:
                pass
            time.sleep(0.3)

json.dump(credits, open(os.path.join(OUT, "credits.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("models:", sum(1 for k in credits if k.startswith("models/")), "candidates:", sum(1 for k in credits if k.startswith("candidates/")))
