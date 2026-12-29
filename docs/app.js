(function () {
  'use strict';

  const REPO_API = 'https://api.github.com/repos/Leandromeda/rumo/releases/latest';
  const FALLBACK_URL = 'https://github.com/Leandromeda/rumo/releases/latest';

  /* ---------- Theme Management (respects system preference by default) ---------- */
  const htmlEl = document.documentElement;
  const themeToggle = document.getElementById('theme-toggle');
  const themeIcon = document.getElementById('theme-icon');

  function resolveInitialTheme() {
    const saved = localStorage.getItem('rumo-web-theme');
    if (saved === 'light' || saved === 'dark') return saved;
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }

  function applyTheme(theme) {
    htmlEl.setAttribute('data-theme', theme);
    if (themeIcon) {
      themeIcon.textContent = theme === 'dark' ? '☀' : '☾';
    }
  }

  applyTheme(resolveInitialTheme());

  if (themeToggle) {
    themeToggle.addEventListener('click', () => {
      const next = htmlEl.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
      localStorage.setItem('rumo-web-theme', next);
      applyTheme(next);
    });
  }

  /* ---------- Interactive Phone Tabs ---------- */
  const phoneTabs = document.querySelectorAll('.phone-tab');
  const phonePanels = document.querySelectorAll('.phone-panel');

  phoneTabs.forEach((tab) => {
    tab.addEventListener('click', () => {
      const targetId = tab.getAttribute('data-panel');
      phoneTabs.forEach((t) => {
        const active = t === tab;
        t.classList.toggle('is-active', active);
        t.setAttribute('aria-selected', String(active));
      });
      phonePanels.forEach((panel) => {
        panel.classList.toggle('is-active', panel.id === targetId);
      });
    });
  });

  /* ---------- Interactive Exact-Cent Split Simulator ---------- */
  const simInput = document.getElementById('sim-amount');
  const peoplePills = document.querySelectorAll('.people-pill');
  const simRows = document.getElementById('sim-rows');
  const simTotalCheck = document.getElementById('sim-total-check');
  const simNote = document.getElementById('sim-note');

  const sampleNames = ['Leandro', 'Ana', 'Pedro', 'Marina', 'Lucas', 'Camila'];
  let peopleCount = 3;

  function formatBrl(cents) {
    return (cents / 100).toLocaleString('pt-BR', {
      style: 'currency',
      currency: 'BRL'
    });
  }

  function parseCurrencyToCents(raw) {
    const cleaned = String(raw || '')
      .trim()
      .replace(/[R$\s]/g, '');
    if (!cleaned) return 0;

    let normalized = cleaned;
    if (cleaned.includes(',') && cleaned.includes('.')) {
      normalized = cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')
        ? cleaned.replace(/\./g, '').replace(',', '.')
        : cleaned.replace(/,/g, '');
    } else if (cleaned.includes(',')) {
      normalized = cleaned.replace(',', '.');
    } else if (/^\d{1,3}(\.\d{3})+$/.test(cleaned)) {
      normalized = cleaned.replace(/\./g, '');
    }

    const value = Number(normalized);
    if (!Number.isFinite(value) || value <= 0 || value > 99999999) return 0;
    return Math.round(value * 100);
  }

  function renderSplitSimulation() {
    if (!simRows || !simTotalCheck || !simNote) return;
    const totalCents = parseCurrencyToCents(simInput ? simInput.value : '100,00');

    if (totalCents <= 0) {
      simTotalCheck.textContent = 'Digite um valor válido';
      simRows.innerHTML = '';
      simNote.textContent = 'Exemplo: 100,00 ou 250,50.';
      return;
    }

    const base = Math.floor(totalCents / peopleCount);
    const remainder = totalCents % peopleCount;

    let sumCheck = 0;
    const fragments = [];
    for (let i = 0; i < peopleCount; i++) {
      const share = base + (i < remainder ? 1 : 0);
      sumCheck += share;
      const badge = i < remainder && remainder > 0 ? ' (+1 cent.)' : '';
      fragments.push(
        `<div class="sim-row"><span>${sampleNames[i]}${badge}</span><strong class="tnum">${formatBrl(share)}</strong></div>`
      );
    }

    simRows.innerHTML = fragments.join('');
    simTotalCheck.textContent = `Soma exata: ${formatBrl(sumCheck)}`;
    simNote.textContent = remainder > 0
      ? `Divisão indivisível: ${remainder} ${remainder === 1 ? 'centavo distribuído' : 'centavos distribuídos'} deterministicamente para a soma fechar 100%.`
      : 'Divisão exata sem sobra de centavos.';
  }

  if (simInput) {
    simInput.addEventListener('input', renderSplitSimulation);
  }

  peoplePills.forEach((pill) => {
    pill.addEventListener('click', () => {
      peopleCount = Number(pill.getAttribute('data-count')) || 3;
      peoplePills.forEach((p) => p.classList.toggle('is-active', p === pill));
      renderSplitSimulation();
    });
  });

  renderSplitSimulation();

  /* ---------- Live Latest GitHub Release Hydration ---------- */
  async function loadLatestRelease() {
    const versionLabel = document.getElementById('release-version-label');
    const downloadBtns = [
      document.getElementById('download-apk-btn'),
      document.getElementById('header-download-btn'),
      document.getElementById('footer-download-btn')
    ].filter(Boolean);

    try {
      const response = await fetch(REPO_API, {
        headers: { Accept: 'application/vnd.github+json' }
      });
      if (!response.ok) return;
      const data = await response.json();
      const tag = data.tag_name || '';
      const assets = Array.isArray(data.assets) ? data.assets : [];
      const apk = assets.find((a) => typeof a.name === 'string' && a.name.toLowerCase().endsWith('.apk'));

      const targetUrl = (apk && apk.browser_download_url) || data.html_url || FALLBACK_URL;
      const sizeMb = apk && apk.size ? `${(apk.size / (1024 * 1024)).toFixed(1).replace('.', ',')} MB` : '';

      downloadBtns.forEach((btn) => {
        btn.href = targetUrl;
      });

      const primaryBtn = document.getElementById('download-apk-btn');
      if (primaryBtn && tag) {
        primaryBtn.textContent = `Baixar Rumo ${tag} (APK)`;
      }

      if (versionLabel && tag) {
        versionLabel.textContent = sizeMb
          ? `Última versão: ${tag} · ${sizeMb}`
          : `Última versão: ${tag}`;
      }
    } catch (_) {
      // Keep graceful fallback links to /releases/latest
    }
  }

  loadLatestRelease();

  /* ---------- Subtle Scroll Reveal ---------- */
  const revealEls = document.querySelectorAll('.reveal');
  if ('IntersectionObserver' in window) {
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible');
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12 }
    );
    revealEls.forEach((el) => observer.observe(el));
  } else {
    revealEls.forEach((el) => el.classList.add('is-visible'));
  }
})();
