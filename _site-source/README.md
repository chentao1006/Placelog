# Placelog homepage publishing

Edit the shared layout at `_site-source/homepage.html` and the existing copy in `assets/js/placelog-locales.js`. Then run:

```sh
python3 scripts/generate-homepages.py
python3 scripts/generate-homepages.py --check
```

Commit the template, translation changes, generated homepages and sitemap together. Do not edit generated pages directly.
The Android release script updates the APK version in the template and runs the generator.

The root URL is the canonical Simplified Chinese homepage and the language fallback.
`/zh/` is a static alias; the other eight languages have their own canonical homepage.
Old `/?lang=...` links still work. The guide URLs and translations are maintained independently.
