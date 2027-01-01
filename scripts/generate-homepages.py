#!/usr/bin/env python3
"""Generate the default and nine localized Placelog homepages; no dependencies."""
import argparse
import html
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent.parent
ORIGIN = "https://placelog.ct106.com"
ROUTES = {
    "zh-Hans": ("zh", "使用指南", "zh_CN"),
    "zh-Hant": ("zh-hant", "使用指南", "zh_TW"),
    "en": ("en", "Guides", "en_US"),
    "ja": ("ja", "使い方", "ja_JP"),
    "ko": ("ko", "가이드", "ko_KR"),
    "de": ("de", "Anleitungen", "de_DE"),
    "fr": ("fr", "Guides", "fr_FR"),
    "es": ("es", "Guías", "es_ES"),
    "pt": ("pt", "Guias", "pt_BR"),
}
SHARE_COPY = {'zh-Hans': ('地方客 – 自动记录生活足迹', '自动记录每日去过的地点和出行轨迹，地图与时间线回顾，照片补记与旅行规划。'),
 'zh-Hant': ('地方客 – 自動記錄生活足跡', '自動記錄每日到訪地點與移動軌跡，地圖與時間軸回顧、照片補記與旅行規劃。'),
 'en': ('Placelog – Your days on a map',
        'Automatically log places, routes and stop durations. Revisit days on a map, import old visits from photos and '
        'plan trips.'),
 'ja': ('Placelog – 毎日の足あとを自動記録', '訪れた場所や移動ルート、滞在時間を自動記録。地図で振り返り、写真から訪問を追加し、旅行を計画。'),
 'ko': ('Placelog – 일상의 발자취 자동 기록', '방문 장소, 이동 경로와 체류 시간을 자동 기록하고 지도에서 돌아보세요. 사진에서 방문을 추가하고 여행을 계획하세요.'),
 'de': ('Placelog – Dein Standorttagebuch',
        'Orte, Wege und Aufenthaltszeiten automatisch erfassen, Tage auf einer Karte ansehen, frühere Besuche aus '
        'Fotos ergänzen und Reisen planen.'),
 'fr': ('Placelog – Vos journées sur une carte',
        'Enregistrez automatiquement lieux, trajets et durées de visite. Retrouvez vos journées, complétez vos visites '
        'à partir de photos et planifiez vos voyages.'),
 'es': ('Placelog – Tus días en un mapa',
        'Registra lugares, rutas y tiempos de estancia automáticamente. Revive tus días, recupera visitas de fotos y '
        'planifica viajes.'),
 'pt': ('Placelog – Seus dias no mapa',
        'Registre lugares, trajetos e tempos de permanência automaticamente. Reveja dias, adicione visitas a partir de '
        'fotos e planeje viagens.')}
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--check", action="store_true", help="check that generated files are current")
args = parser.parse_args()
template = (ROOT / "_site-source/homepage.html").read_text(encoding="utf-8")
blog_locales = json.loads((ROOT / "_site-source/blog.json").read_text(encoding="utf-8"))["locales"]
translations = (ROOT / "assets/js/placelog-locales.js").read_text(encoding="utf-8")
locales = json.loads(translations.split("const placelogLocales = ", 1)[1].split("\n};", 1)[0] + "\n}")
assert set(locales) == set(ROUTES)
stale = []


def write(path, content):
    target = ROOT / path
    if target.exists() and target.read_text(encoding="utf-8") == content:
        return
    if args.check:
        stale.append(path)
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(content, encoding="utf-8")


def esc(value):
    return html.escape(value, quote=True)


def homepage(code):
    return "/" if code == "zh-Hans" else f"/{ROUTES[code][0]}/"


def render(code, path):
    t = locales[code]
    slug, guide, og_locale = ROUTES[code]
    canonical = ORIGIN + homepage(code)
    alternates = [f'<link rel="alternate" hreflang="{tag}" href="{ORIGIN}{homepage(tag)}">' for tag in ROUTES]
    alternates.append(f'<link rel="alternate" hreflang="x-default" href="{ORIGIN}/">')
    og_alternates = [f'<meta property="og:locale:alternate" content="{locale}">' for tag, (_, _, locale) in ROUTES.items() if tag != code]
    def shot(number):
        asset = f"/assets/screenshots/{t['media']}/{number}.jpg"
        assert (ROOT / asset.lstrip("/")).is_file(), asset
        return asset
    structured = {
        "@context": "https://schema.org",
        "@type": "MobileApplication",
        "name": t["name"],
        "alternateName": "Placelog",
        "url": canonical,
        "inLanguage": code,
        "description": t["seoDescription"],
        "image": ORIGIN + "/assets/brand/placelog-icon.png",
        "applicationCategory": "LifestyleApplication",
        "operatingSystem": ["iOS", "Android"],
        "screenshot": [ORIGIN + shot(i) for i in ("01", "06", "05", "03")],
        "sameAs": ["https://apps.apple.com/app/id6848995583", "https://play.google.com/store/apps/details?id=com.ct106.placelog"],
        "downloadUrl": ["https://apps.apple.com/app/id6848995583", "https://play.google.com/store/apps/details?id=com.ct106.placelog", ORIGIN + "/download/placelog.apk"],
    }
    links = []
    for tag, (locale_slug, _, _) in ROUTES.items():
        active = ' aria-current="page"' if tag == code else ''
        links.append(f'<li><a href="/{locale_slug}/" data-site-locale="{tag}" hreflang="{tag}" lang="{tag}"{active}>{esc(locales[tag]["label"])}</a></li>')
    menu = f'<details class="locale"><summary aria-label="{esc(t["language"])}: {esc(t["label"])}"><svg class="language-globe" aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9.5"/><ellipse cx="12" cy="12" rx="4.5" ry="9.5"/><path d="M2.5 12h19"/></svg><span>{esc(t["label"])}</span></summary><ul>' + "".join(links) + '</ul></details>'
    cards = []
    for i, ((title, body), number) in enumerate(zip(t["f"], ("01", "06", "05", "03")), 1):
        cards.append(f'<article class="feature"><div><div class="number" aria-hidden="true">{i:02d}</div><h3>{esc(title)}</h3><p>{esc(body)}</p></div><img src="{shot(number)}" alt="{esc(title)}" width="667" height="1450" loading="lazy" decoding="async"></article>')
    guide_cards = []
    for guide_slug in ("location-timeline", "find-places-from-photos"):
        url = f"/{slug}/{guide_slug}/"
        guide_html = (ROOT / url.lstrip("/") / "index.html").read_text(encoding="utf-8")
        heading = re.search(r"<h1>(.*?)</h1>", guide_html, re.S)
        if not heading:
            raise ValueError(f"Missing guide heading: {url}")
        guide_cards.append(f'<a class="guide-link" href="{url}">{esc(html.unescape(heading[1]))}<span aria-hidden="true">→</span></a>')
    localized_badges = {
        'zh-Hans': ('zh-cn', 109, '从 App Store 下载', '去 Google Play 商店下载'),
        'zh-Hant': ('zh-tw', 109, '從 App Store 下載', 'Google Play 立即下載'),
        'de': ('de-de', 120, 'Im App Store laden', 'Jetzt bei Google Play'),
        'es': ('es-es', 120, 'Descargar en el App Store', 'Disponible en Google Play'),
        'fr': ('fr-fr', 127, 'Télécharger dans l’App Store', 'Disponible sur Google Play'),
        'ja': ('ja-jp', 109, 'App Storeからダウンロード', 'Google Playで手に入れよう'),
        'ko': ('ko-kr', 130, 'App Store에서 다운로드하기', 'Google Play에서 다운로드하기'),
        'pt': ('pt-br', 120, 'Baixar na App Store', 'Disponível no Google Play'),
    }
    if code in localized_badges:
        badge_locale, apple_w, apple_alt, play_alt = localized_badges[code]
        apple_file, apple_h = f'app-store-{badge_locale}.svg', 40
        play_file, play_w, play_h = f'google-play-{badge_locale}.png', 646, 192
    else:
        apple_file, apple_w, apple_h, apple_alt = 'app-store.png', 600, 178, 'Download on the App Store'
        play_file, play_w, play_h, play_alt = 'google-play.png', 817, 242, 'Get it on Google Play'
    badges = f'<div class="badges"><a href="https://apps.apple.com/app/id6848995583"><img src="/assets/badges/{apple_file}" width="{apple_w}" height="{apple_h}" alt="{apple_alt}"></a><a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="/assets/badges/{play_file}" width="{play_w}" height="{play_h}" alt="{play_alt}"></a></div>'
    mapping = {tag.lower(): "/"+parts[0]+"/" for tag, parts in ROUTES.items()}
    bridge = f"""    <script>
    (() => {{
        const key = 'placelog-manual-language-v2';
        const languageMenu = () => document.querySelector('details.locale');
        document.addEventListener('pointerdown', event => {{
            const menu = languageMenu();
            if (menu?.open && !menu.contains(event.target)) menu.open = false;
        }}, true);
        document.addEventListener('click', event => {{
            const menu = languageMenu();
            if (!menu) return;
            if (!menu.contains(event.target)) menu.open = false;
            const link = event.target.closest('.locale [data-site-locale]');
            if (link) {{
                try {{ localStorage.setItem(key, link.dataset.siteLocale); }} catch {{}}
                menu.open = false;
            }}
        }});
        document.addEventListener('keydown', event => {{
            const menu = languageMenu();
            if (event.key === 'Escape' && menu?.open) {{ menu.open = false; menu.querySelector('summary').focus(); }}
        }});
        window.addEventListener('pageshow', () => {{ const menu = languageMenu(); if (menu) menu.open = false; }});
        // Redirect only the default entry. Explicit locale URLs are fixed.
        if (location.pathname !== '/' && location.pathname !== '/index.html') return;
        const url = new URL(location.href);
        const paths = {json.dumps(mapping, ensure_ascii=True)};
        function supported(value) {{
            const input = (value || '').trim().toLowerCase().replace(/_/g, '-');
            const parts = input.split('-');
            const code = parts[0] === 'zh'
                ? (parts.includes('hans') ? 'zh-hans' : parts.includes('hant') || parts.some(p => ['tw', 'hk', 'mo'].includes(p)) ? 'zh-hant' : 'zh-hans')
                : parts[0];
            return Object.prototype.hasOwnProperty.call(paths, code) ? code : '';
        }}
        let selected = '';
        try {{ selected = supported(localStorage.getItem(key)); }} catch {{}}
        const legacy = supported(url.searchParams.get('lang'));
        const system = [...(navigator.languages || []), navigator.language].map(supported).find(Boolean);
        const code = legacy || selected || system || 'zh-hans';
        if (!legacy && code === 'zh-hans' && url.pathname === '/') return;
        if (legacy) url.searchParams.delete('lang');
        url.pathname = (legacy || code !== 'zh-hans') ? paths[code] : '/';
        if (url.href !== location.href) location.replace(url.href);
    }})();
    </script>
"""
    values = {key: esc(value) for key, value in t.items() if isinstance(value, str)}
    values.update(
        lang=code, canonical=canonical, alternates="\n".join(alternates),
        shareTitle=esc(SHARE_COPY[code][0]), shareDescription=esc(SHARE_COPY[code][1]),
        ogLocale=og_locale, ogAlternates="\n".join(og_alternates),
        structured=json.dumps(structured, ensure_ascii=False, indent=2).replace("<", "\\u003c"),
        home=path, guidePath=f"/{slug}/guides/", guideLabel=esc(guide), blogPath=f"/blog/{slug}/", blogLabel=esc(blog_locales[slug]["blog"]), localeMenu=menu,
        shot01=shot("01"), shot04=shot("05"), feature0Title=esc(t["f"][0][0]),
        feature2Title=esc(t["f"][2][0]), featureCards="\n".join(cards),
        guideCards="\n".join(guide_cards), badges=badges, languageScript=bridge,
    )
    return re.sub(r"\{\{([A-Za-z0-9]+)\}\}", lambda m: values[m[1]], template)


write("index.html", render("zh-Hans", "/"))
for code, (slug, _, _) in ROUTES.items():
    write(f"{slug}/index.html", render(code, f"/{slug}/"))

# Preserve the existing guide/site entries; update only the generated homepage block.
sitemap_path = ROOT / "sitemap.xml"
sitemap = sitemap_path.read_text(encoding="utf-8")
sitemap = re.sub(r'(?s)  <!-- localized homepages -->.*?  <!-- end localized homepages -->\n', "", sitemap)
assert sitemap.count("</urlset>") == 1
sitemap = re.sub(r"(https://placelog.ct106.com/</loc>\s*<lastmod>)[^<]+", r"\g<1>2026-12-24", sitemap)
entries = "".join(f"  <url><loc>{ORIGIN}{homepage(code)}</loc><lastmod>2026-12-24</lastmod></url>\n" for code in ROUTES if code != "zh-Hans")
write("sitemap.xml", sitemap.replace("</urlset>", "  <!-- localized homepages -->\n" + entries + "  <!-- end localized homepages -->\n</urlset>"))

if stale:
    parser.exit(1, "Regenerate: " + ", ".join(stale) + "\n")
