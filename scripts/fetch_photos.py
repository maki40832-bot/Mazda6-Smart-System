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
os.makedirs(os.path.join(OUT, "candidates"), exist_ok=True)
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
enc = json.load(open(os.path.join(ROOT, "encyclopedia.json"), encoding="utf-8"))
titles = []
for m in enc["makers"]:
    for mo in m["models"]: titles.append(mo["wiki"])
for i in range(0, len(titles), 20):
    batch = titles[i:i + 20]
    r = get("https://en.wikipedia.org/w/api.php", action="query", format="json", prop="pageimages",
            piprop="name", redirects=1, titles="|".join(batch))
    if not r: continue
    q = r.json().get("query", {})
    back = {n["to"]: n["from"] for n in q.get("redirects", [])}
    back.update({n["to"]: n["from"] for n in q.get("normalized", [])})
    names = {}
    for p in q.get("pages", {}).values():
        if "pageimage" in p:
            t = p["title"]; t = back.get(t, t); t = back.get(t, t)
            names["File:" + p["pageimage"]] = t
    infos = file_info(list(names), 520)
    for ftitle, wiki in names.items():
        info = infos.get(ftitle)
        if not info or not info["thumb"]: continue
        if info["thumb"].lower().endswith(".svg") or ".svg" in info["thumb"].lower(): continue
        img = get(info["thumb"])
        if not img: continue
        try:
            name = slug(wiki) + ".jpg"
            save_jpeg(img.content, os.path.join(OUT, "models", name), 520)
            credits["models/" + name] = {"file": ftitle, **{k: info[k] for k in ("page", "author", "license")}}
            print("model", wiki, "->", name)
        except Exception as e:
            print("skip", wiki, e)

# ---------- 2. red Mazda6 GH candidates ----------
found = set()
for q in ["Mazda6 GH red", "Mazda 6 GH red sedan", "red Mazda6 2009", "red Mazda6 2008 sedan", "Mazda Atenza GH red",
          "Mazda6 GH sedan", "Mazda 6 2010 red", "Mazda6 2nd generation red"]:
    r = get("https://commons.wikimedia.org/w/api.php", action="query", format="json", list="search",
            srnamespace=6, srlimit=50, srsearch=q)
    if not r: continue
    for h in r.json().get("query", {}).get("search", []):
        t = h["title"]
        if re.search(r"mazda.?6|atenza", t, re.I) and re.search(r"\.(jpe?g|png)$", t, re.I) \
           and not re.search(r"GG|GJ|GL|interior|engine|badge|logo|dashboard|rear|wagon|estate|kombi|combi|hatch|sport.?wagon", t, re.I):
            found.add(t)
print("candidates:", len(found))
scored = []
found = sorted(found)
for i in range(0, len(found), 25):
    infos = file_info(found[i:i + 25], 900)
    for t, info in infos.items():
        img = get(info["thumb"]) if info.get("thumb") else None
        if not img: continue
        try:
            im = Image.open(io.BytesIO(img.content)).convert("RGB")
            if im.width < im.height: continue  # landscape only
            scored.append((red_score(im), t, info, img.content))
        except Exception:
            pass
scored.sort(key=lambda x: -x[0])
for n, (score, t, info, data) in enumerate(scored[:8], 1):
    name = f"candidates/red_{n}.jpg"
    save_jpeg(data, os.path.join(OUT, name), 900)
    credits[name] = {"file": t, "score": round(score, 3), **{k: info[k] for k in ("page", "author", "license")}}
    print("candidate", n, round(score, 3), t)

json.dump(credits, open(os.path.join(OUT, "credits.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("models:", sum(1 for k in credits if k.startswith("models/")), "candidates:", sum(1 for k in credits if k.startswith("candidates/")))
