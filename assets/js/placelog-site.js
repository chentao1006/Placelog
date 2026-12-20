(() => {
    const one = selector => document.querySelector(selector);
    const all = selector => document.querySelectorAll(selector);

    function display(code, t) {
        const guides = document.getElementById('nav-guides');
        const guideLocales = {
          'zh-Hans': ['zh', '使用指南'], 'zh-Hant': ['zh', '使用指南'],
          'ja': ['ja', '使い方'], 'de': ['de', 'Anleitungen'], 'fr': ['fr', 'Guides'],
          'en': ['en', 'Guides'], 'es': ['en', 'Guías (EN)'],
          'pt': ['en', 'Guias (EN)'], 'ko': ['en', '가이드 (EN)']
        };
        if (guides) {
          const [path, name] = guideLocales[code] ?? guideLocales.en;
          guides.href = '/' + path + '/guides/';
          guides.textContent = name;
        }
        const folder = 'assets/screenshots/' + t.media;
        document.title = t.name + ' · ' + t.subtitle;
        one('meta[name=description]').content = t.promo;
        one('meta[name=keywords]').content = t.f.map(([title]) => title).join(', ');
        for (const node of all('[data-copy]')) node.textContent = t[node.dataset.copy];
        const text = (sel, value) => all(sel).forEach(el => el.textContent = value);
        text('a[href="#features"], #features h2', t.features);
        text('a[href="privacy.html"]', t.privacy);
        text('.hero-title', t.headline);
        text('.hero-subtitle', t.promo);
        text('.dynamic-download', t.download);
        all('a[href*="id6848995583"]').forEach(link => {
            link.title = 'App Store';
            link.setAttribute('aria-label', link.title);
        });
        text('.modal-title', t.scan);
        text('.modal-subtitle', t.browser);
        text('.tip-content > div:first-child', t.browser + ' ···');
        text('.tip-content > div:nth-child(2)', t.download);
        text('.tip-sub', t.close);
        text('.modal-btn[href$="45"]', t.download + ' APK');
        text('.btn-android-download .small', 'Android');
        text('.btn-android-download .big', t.download + ' APK');
        text('footer p:first-child', t.name);
        text('footer p:nth-child(2)', t.subtitle);
        text('footer a[href*="github.com"]', 'GitHub / ' + t.support);
        text('main section:last-child h2', t.download + ' · ' + t.name);
        text('main section:last-child > p', t.privacyText);
        one('#desktop-qr-modal').setAttribute('aria-label', t.scan);
        one('.modal-close').setAttribute('aria-label', t.close);
        one('.logo img').alt = t.name;
        all('.qr-download,.modal-qr').forEach(img => img.alt = t.scan);
        all('#features .card').forEach((card,i) => {
            card.querySelector('h3').textContent = t.f[i][0];
            card.querySelector('p').textContent = t.f[i][1];
        });
        all('#screenshot-slider img').forEach((img,i) => {
            img.alt = t.name + ' · ' + t.f[[0,2,3,2,2,1][i]][0];
            const src = folder + '/' + img.dataset.scene + '.jpg';
            if (img.getAttribute('src') === src) return;

            // Browsers can keep painting the previous language until the new image loads.
            img.style.opacity = '0';
            img.fetchPriority = img.classList.contains('active') ? 'high' : 'auto';
            img.onload = () => {
                if (img.currentSrc === img.src) img.style.opacity = '';
            };
            img.src = src;
        });
    }

    placelogMountLocale(one('#locale'), display);
})();
