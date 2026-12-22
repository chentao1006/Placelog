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
Only the default entry chooses a language: a supported legacy query takes precedence over the last manually picked language, then the browser’s language preferences, then Simplified Chinese. Locale URLs never redirect by language. The guide URLs and translations are maintained independently.
