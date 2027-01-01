#!/usr/bin/env python3
"""Generate the localized Placelog blog, article pages and sitemap entries."""
import argparse
from html import escape
import json
import hashlib
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
ORIGIN = "https://placelog.ct106.com"
data = json.loads((ROOT / "_site-source/blog.json").read_text(encoding="utf-8"))
locales = data["locales"]
CSS_VERSION = hashlib.sha256((ROOT / "blog/blog.css").read_bytes()).hexdigest()[:12]
articles = sorted(data["articles"], key=lambda a: (a["date"], a["slug"]), reverse=True)
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--check", action="store_true")
args = parser.parse_args()
stale = []

def write(path, content):
    target = ROOT / path
    if target.exists() and target.read_text(encoding="utf-8") == content:
        return
    if args.check:
        stale.append(str(path))
    else:
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")

def link(slug, article=None):
    return f"/blog/{slug}/" + (article["slug"] + "/" if article else "")

def blog_nav(slug, article):
    home_path = ROOT / ("index.html" if slug == "zh" else f"{slug}/index.html")
    raw = home_path.read_text(encoding="utf-8")
    header = re.search(r'<header class="header">.*?</nav></header>', raw, re.S)
    if not header:
        raise ValueError(f"Missing homepage navigation: {slug}")
    home = "/" if slug == "zh" else f"/{slug}/"
    output = header[0].replace('href="#features"', f'href="{home}#features"').replace('href="#download"', f'href="{home}#download"')
    output = output.replace(f'href="{link(slug)}"', f'href="{link(slug)}" aria-current="{"location" if article else "page"}"')
    locales_by_lang = {loc["lang"]: key for key,loc in locales.items()}
    def language_item(match):
        tag = match.group(2)
        target = locales_by_lang[tag]
        if article and target not in article["locales"]:
            return ""
        return f'<li><a href="{link(target,article)}" data-site-locale="{tag}"' + match.group(3) + '</li>'
    output = re.sub(r'<li><a href="([^"]+)" data-site-locale="([^"]+)"(.*?)</li>', language_item, output)
    return output

NAV_SCRIPT = """<script>
(() => {
  const menu = document.querySelector('details.locale');
  document.addEventListener('pointerdown', e => { if (menu.open && !menu.contains(e.target)) menu.open = false; }, true);
  document.addEventListener('click', e => {
    if (!menu.contains(e.target)) menu.open = false;
    const link = e.target.closest('[data-site-locale]');
    if (link) {
      try { localStorage.setItem('placelog-manual-language-v2', link.dataset.siteLocale); } catch {}
      menu.open = false;
    }
  });
  document.addEventListener('keydown', e => { if (e.key === 'Escape' && menu.open) { menu.open = false; menu.querySelector('summary').focus(); } });
  window.addEventListener('pageshow', () => { menu.open = false; });
})();
</script>"""

def download_cta(slug, loc):
    # Reuse the actual homepage's official localized store badges and versioned direct APK link.
    # This avoids a separate translation/asset/version table drifting out of sync.
    home = ROOT / ("index.html" if slug == "zh" else f"{slug}/index.html")
    html = home.read_text(encoding="utf-8")
    matches = re.findall(r'(<div class="badges">.*?</div>)\s*(<a class="apk"[^>]*>.*?</a>)', html, re.S)
    if not matches or len(set(matches)) != 1:
        raise ValueError(f"Missing or ambiguous homepage badges/APK for {slug}")
    badges, apk = matches[0]
    # Set actual display dimensions in HTML as well as CSS. Store source assets
    # are hundreds of pixels across and must never render at intrinsic size.
    def size_badge(match):
        width, height = map(int, match.groups())
        return f'width="{round(width * 40 / height)}" height="40" style="display:block;height:40px;width:auto;max-width:100%"'
    badges = re.sub(r'width="(\d+)" height="(\d+)"', size_badge, badges)
    badges = badges.replace('<div class="badges">', '<div class="badges" style="display:flex;flex-wrap:wrap;align-items:center;gap:12px">')
    apk = apk.replace('<a class="apk"', '<a class="apk" style="display:inline-flex;align-items:center;justify-content:center;min-height:40px;padding:0 12px;border:1px solid #14766a;border-radius:7px;color:#14766a;font-size:14px;font-weight:650;text-decoration:none"')
    badges = badges[:-6] + apk + '</div>'
    return (f'<aside class="blog-download" style="box-sizing:border-box;width:100%;border:1px solid #cedfd9;border-radius:16px;background:#e5f2ee"><h2>{escape(loc["downloadHeading"])}</h2>'
            f'<p>{escape(loc["downloadDescription"])}</p>{badges}</aside>')


def validate_excerpt(slug, item):
    excerpt = item["excerpt"]
    if slug in ("zh", "zh-hant"):
        length = len(re.findall(r"[\u3400-\u9fff]", excerpt))
    elif slug in ("ja", "ko"):
        length = len(re.sub(r"[\s\W]", "", excerpt))
    else:
        length = len(re.findall(r"\b\w+(?:[’'-]\w+)*\b", excerpt))
    minimum = 200 if slug in ("zh", "zh-hant", "ja", "ko") else 150
    if length < minimum:
        raise ValueError(f"Blog excerpt for {slug} has {length}, expected at least {minimum}")
    return excerpt


def render(slug, article=None):
    loc = locales[slug]
    current = article["locales"][slug] if article else None
    translated = article["locales"] if article else locales
    path = link(slug, article)
    home = "/" if slug == "zh" else f"/{slug}/"
    title = current["title"] + " | " + loc["brand"] if current else loc["seoTitle"]
    desc = current["summary"] if current else loc["description"]
    alternates = "\n".join(f'<link rel="alternate" hreflang="{locales[s]["lang"]}" href="{ORIGIN}{link(s,article)}">' for s in translated)
    fallback = "zh" if "zh" in translated else next(iter(translated))
    alternates += f'\n<link rel="alternate" hreflang="x-default" href="{ORIGIN}{link(fallback,article)}">'
    guide_path = f"/{slug}/guides/"
    canonical = ORIGIN + path
    blog_url = ORIGIN + link(slug)
    brand_url = ORIGIN + home
    image_url = ORIGIN + "/assets/brand/placelog-share-icon.jpg"
    organization = {
        "@type": "Organization",
        "name": loc["brand"],
        "url": brand_url,
        "logo": {"@type": "ImageObject", "url": image_url, "width": 512, "height": 512},
    }
    crumbs = [(loc["brand"], brand_url), (loc["blog"], blog_url)]
    if article:
        crumbs.append((current["title"], canonical))
    breadcrumbs = {
        "@type": "BreadcrumbList",
        "itemListElement": [
            {"@type": "ListItem", "position": position, "name": name, "item": url}
            for position, (name, url) in enumerate(crumbs, 1)
        ],
    }
    og_alternates = "\n".join(
        f'<meta property="og:locale:alternate" content="{locales[s]["og"]}">'
        for s in translated if s != slug
    )
    article_meta = f'<meta property="article:published_time" content="{article["date"]}">' if article else ""
    if article and article.get("modified"):
        article_meta += f'\n<meta property="article:modified_time" content="{article["modified"]}">'
    date = f'<time datetime="{article["date"]}">{article["date"]}</time>' if article else ""
    if article:
        body = '<article class="blog-article">' + "".join(f'<section><h2>{escape(section["heading"])}</h2><p>{escape(section["body"])}</p></section>' for section in current["sections"]) + "</article>"
        body += f'<p class="guide-related"><a href="{guide_path}">{escape(loc["related"])} →</a> · <a href="{link(slug)}">{escape(loc["blog"])}</a></p>'
        body += download_cta(slug, loc)
        schema = {
            "@type": "BlogPosting", "@id": canonical + "#article", "url": canonical,
            "headline": current["title"], "description": desc, "datePublished": article["date"],
            "inLanguage": loc["lang"], "mainEntityOfPage": {"@type": "WebPage", "@id": canonical},
            "author": {"@type": "Organization", "name": loc["brand"], "url": brand_url},
            "publisher": organization,
            "isPartOf": {"@type": "Blog", "@id": blog_url + "#blog", "name": loc["blog"], "url": blog_url},
            "image": {"@type": "ImageObject", "url": image_url, "width": 512, "height": 512},
        }
        if article.get("modified"):
            schema["dateModified"] = article["modified"]
    else:
        body = '<div class="blog-list">' + "".join(f'<article><time datetime="{a["date"]}">{a["date"]}</time><h2><a href="{link(slug,a)}">{escape(a["locales"][slug]["title"])}</a></h2><p>{escape(validate_excerpt(slug,a["locales"][slug]))}</p></article>' for a in articles if slug in a["locales"]) + "</div>"
        schema = {
            "@type": "Blog", "@id": blog_url + "#blog", "name": title,
            "description": desc, "url": canonical, "inLanguage": loc["lang"],
            "publisher": organization,
            "blogPost": [{"@type": "BlogPosting", "@id": ORIGIN + link(slug, a) + "#article",
                          "url": ORIGIN + link(slug, a), "headline": a["locales"][slug]["title"],
                          "datePublished": a["date"], "inLanguage": loc["lang"]}
                         for a in articles if slug in a["locales"]],
        }
    structured = json.dumps({"@context": "https://schema.org", "@graph": [schema, breadcrumbs]}, ensure_ascii=False).replace("<","\\u003c")
    return f"""<!doctype html>
<html lang="{loc["lang"]}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{escape(title)}</title>
<meta name="description" content="{escape(desc)}">
<meta name="robots" content="index, follow, max-image-preview:large">
<link rel="canonical" href="{ORIGIN}{path}">
{alternates}
<meta property="og:type" content="{'article' if article else 'website'}">
<meta property="og:title" content="{escape(title)}">
<meta property="og:description" content="{escape(desc)}">
<meta property="og:url" content="{ORIGIN}{path}">
<meta property="og:locale" content="{loc["og"]}">
{og_alternates}
<meta property="og:site_name" content="{escape(loc["brand"])}">
{article_meta}
<meta property="og:image" content="{ORIGIN}/assets/brand/placelog-share-icon.jpg">
<meta property="og:image:width" content="512">
<meta property="og:image:height" content="512">
<meta property="og:image:alt" content="{escape(loc["brand"])}">
<meta name="twitter:card" content="summary">
<meta name="twitter:title" content="{escape(title)}">
<meta name="twitter:description" content="{escape(desc)}">
<meta name="twitter:image" content="{ORIGIN}/assets/brand/placelog-share-icon.jpg">
<meta name="twitter:image:alt" content="{escape(loc["brand"])}">
<link rel="icon" href="/favicon.ico">
<link rel="stylesheet" href="/blog/blog.css?v={CSS_VERSION}">
<script type="application/ld+json">{structured}</script>
</head>
<body>
{blog_nav(slug, article)}
<main class="blog-main{' article-page' if article else ''}">
<header class="blog-header">{f'<span class="blog-date">{date}</span>' if date else ''}<h1>{escape(current["title"] if current else loc["blog"])}</h1><p class="guide-lead">{escape(desc)}</p></header>
{body}
</main><footer class="footer"><div class="wrap"><a href="{home}">{escape(loc["brand"])}</a><small>© 2027 Placelog</small></div></footer>
{NAV_SCRIPT}
</body></html>
"""

for slug, loc in locales.items():
    write(f"blog/{slug}/index.html", render(slug))
    for article in articles:
        if slug in article["locales"]:
            write(f"blog/{slug}/{article['slug']}/index.html", render(slug, article))
    # Guide and documentation pages are independent, hand-authored sources.
    for p in (ROOT / slug).glob("*/index.html"):
        if p.parent.name not in ("guides", "location-timeline", "find-places-from-photos"):
            continue
        old = p.read_text(encoding="utf-8")
        blog = f'<a href="{link(slug)}">{escape(loc["blog"])}</a>'
        updated = re.sub(r'<a href="/blog/[^"]+/">.*?</a>', '', old)
        updated = re.sub(r'(<nav class="guide-nav"[^>]*>.*?)(<a class="guide-store-badge")', lambda m: m[1] + blog + m[2], updated, count=1, flags=re.S)
        if blog not in updated:
            raise ValueError(f"Could not add blog navigation to {p}")
        write(p.relative_to(ROOT), updated)
write("blog/index.html", '<!doctype html>\n<html lang="zh-Hans"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>地方客博客</title><meta name="robots" content="noindex"><link rel="canonical" href="https://placelog.ct106.com/blog/zh/"><meta http-equiv="refresh" content="0; url=/blog/zh/"></head><body><a href="/blog/zh/">地方客博客</a></body></html>\n')
p = ROOT / "sitemap.xml"
sitemap = re.sub(r"(?s)  <!-- localized blog -->.*?  <!-- end localized blog -->\n", "", p.read_text(encoding="utf-8"))
entries = "".join(f'  <url><loc>{ORIGIN}{link(slug)}</loc><lastmod>{max(a["date"] for a in articles if slug in a["locales"])}</lastmod></url>\n' for slug in locales)
entries += "".join(f'  <url><loc>{ORIGIN}{link(slug,a)}</loc><lastmod>{a["date"]}</lastmod></url>\n' for a in articles for slug in a["locales"])
marker = "  <!-- localized homepages -->"
assert marker in sitemap
write("sitemap.xml", sitemap.replace(marker, "  <!-- localized blog -->\n" + entries + "  <!-- end localized blog -->\n" + marker))
if stale:
    parser.exit(1, "Regenerate: " + ", ".join(stale) + "\n")
