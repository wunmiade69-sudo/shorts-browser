(() => {
  'use strict';
  const $ = (selector, root = document) => root.querySelector(selector);
  const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));
  const ENGINE_KEY = 'shorts-browser-search-engine-v1';
  const THEME_KEY = 'shorts-browser-theme-v1';
  const RECENTS_KEY = 'shorts-browser-recent-sites-v1';
  const SEARCH_HISTORY_KEY = 'shorts-browser-search-history-v1';
  const GUIDE_KEY = 'shorts-browser-guide-done-v2';
  let toastTimer = null;

  function toast(message) {
    const el = $('#toast');
    if (!el) return;
    el.textContent = message;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2600);
  }

  function validEngine(value) {
    return ['google','bing','brave','duckduckgo','yahoo','ecosia','startpage','ask','yandex','aol','qwant','mojeek','wikipedia','youtube'].includes(value);
  }

  function loadPreferences() {
    let engine = 'google';
    let theme = 'dark';
    try {
      const storedEngine = localStorage.getItem(ENGINE_KEY);
      if (validEngine(storedEngine)) engine = storedEngine;
      theme = localStorage.getItem(THEME_KEY) === 'light' ? 'light' : 'dark';
    } catch (_) {}
    $('#settingsSearchEngine').value = engine;
    const trackerToggle = $('#blockKnownTrackers');
    if (trackerToggle) trackerToggle.checked = true;
    renderTrackerShield(true, 0);
    document.documentElement.dataset.theme = theme;
    document.body.classList.toggle('light', theme === 'light');
    setThemeIcon(theme);
  }

  function saveEngine(value) {
    const engine = validEngine(value) ? value : 'google';
    $('#settingsSearchEngine').value = engine;
    try { localStorage.setItem(ENGINE_KEY, engine); } catch (_) {}
    location.href = `shorts://setsearch?engine=${encodeURIComponent(engine)}`;
  }

  function setThemeIcon(theme) {
    $('meta[name="theme-color"]').content = theme === 'light' ? '#f5f2ec' : '#0f1115';
    const button = $('#themeSettingsButton');
    const reference = button.querySelector('use');
    if (reference) reference.setAttribute('href', theme === 'dark' ? '#icon-moon' : '#icon-sun');
    const label = button.querySelector('.theme-label');
    if (label) label.textContent = theme === 'dark' ? 'Light mode' : 'Dark mode';
    button.setAttribute('aria-label', theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme');
  }

  function setTheme() {
    const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
    document.documentElement.dataset.theme = next;
    document.body.classList.toggle('light', next === 'light');
    setThemeIcon(next);
    try { localStorage.setItem(THEME_KEY, next); } catch (_) {}
  }

  function showPanel(panelId) {
    $$('.panel').forEach(panel => panel.classList.toggle('active', panel.id === panelId));
    const settings = panelId === 'mePanel';
    document.body.classList.toggle('settings-view', settings);
    document.body.classList.remove('search-view');
    if (location.hash === '#search') history.replaceState({shortsPanel: panelId}, '', location.pathname + location.search);
    // Home and Settings are app destinations, not browser pages. Keep browser chrome hidden.
    location.href = 'shorts://screen?view=' + (settings ? 'settings' : 'browse');
    $$('.bottom-item[data-panel]').forEach(item => {
      const active = item.dataset.panel === panelId;
      item.classList.toggle('active', active);
      if (active) item.setAttribute('aria-current', 'page'); else item.removeAttribute('aria-current');
    });
    window.scrollTo({top: 0, behavior: 'smooth'});
  }

  function getSearchHistory() {
    try {
      const parsed = JSON.parse(localStorage.getItem(SEARCH_HISTORY_KEY) || '[]');
      return Array.isArray(parsed) ? parsed.filter(item => typeof item === 'string' && item.trim()).slice(0, 12) : [];
    } catch (_) { return []; }
  }

  function renderSearchHistory() {
    const list = $('#recentSearches');
    if (!list) return;
    const items = getSearchHistory();
    const clear = $('#clearSearches');
    if (clear) clear.hidden = items.length === 0;
    list.replaceChildren();
    if (!items.length) {
      const empty = document.createElement('p');
      empty.className = 'empty-state';
      empty.textContent = 'Your recent searches will appear here.';
      list.append(empty);
      return;
    }
    items.forEach(term => {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'search-history-item';
      const icon = document.createElement('span');
      icon.className = 'search-history-icon';
      icon.setAttribute('aria-hidden', 'true');
      icon.innerHTML = '<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true"><use href="#icon-search"></use></svg>';
      const label = document.createElement('span');
      label.className = 'search-history-copy';
      label.textContent = term;
      const arrow = document.createElement('span');
      arrow.className = 'search-history-arrow';
      arrow.setAttribute('aria-hidden', 'true');
      arrow.innerHTML = '<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true"><use href="#icon-chevron"></use></svg>';
      button.append(icon, label, arrow);
      button.addEventListener('click', () => submitSearch(term));
      list.append(button);
    });
  }

  function renderSearchSuggestions(rawQuery) {
    const panel = $('#searchSuggestions');
    if (!panel) return;
    const query = String(rawQuery || '').trim().toLocaleLowerCase();
    if (query.length < 2) { panel.replaceChildren(); panel.hidden = true; return; }
    const candidates = [...getSearchHistory(), ...getRecents().map(item => item.title || item.url)];
    const matches = [...new Set(candidates.filter(item => item.toLocaleLowerCase().includes(query)))].slice(0, 6);
    panel.replaceChildren();
    matches.forEach(term => {
      const button = document.createElement('button');
      button.type = 'button'; button.className = 'search-suggestion';
      const icon = document.createElement('span'); icon.className = 'search-suggestion-icon';
      icon.setAttribute('aria-hidden', 'true');
      icon.innerHTML = '<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true"><use href="#icon-search"></use></svg>';
      const label = document.createElement('span'); label.className = 'search-suggestion-label'; label.textContent = term;
      button.append(icon, label);
      button.addEventListener('click', () => { $('#searchQuery').value = term; submitSearch(term); });
      panel.append(button);
    });
    panel.hidden = matches.length === 0;
  }

  function saveSearchTerm(term) {
    const clean = String(term || '').trim().slice(0, 2048);
    if (!clean) return;
    try {
      const next = [clean, ...getSearchHistory().filter(item => item.toLowerCase() !== clean.toLowerCase())].slice(0, 12);
      localStorage.setItem(SEARCH_HISTORY_KEY, JSON.stringify(next));
    } catch (_) {}
    renderSearchHistory();
  }

  function submitSearch(term) {
    const query = String(term || '').trim();
    if (!query) { $('#searchQuery').focus(); return; }
    saveSearchTerm(query);
    location.href = 'shorts://search?q=' + encodeURIComponent(query);
  }

  function showSearchPanel(pushHistory = true, focusInput = true) {
    $$('.panel').forEach(panel => panel.classList.toggle('active', panel.id === 'searchPanel'));
    document.body.classList.remove('settings-view');
    document.body.classList.add('search-view');
    if (pushHistory && location.hash !== '#search') {
      history.pushState({shortsPanel: 'search'}, '', location.pathname + location.search + '#search');
    }
    $$('.bottom-item').forEach(item => { item.classList.remove('active'); item.removeAttribute('aria-current'); });
    location.href = 'shorts://screen?view=search';
    renderSearchHistory();
    const suggestions = $('#searchSuggestions');
    if (suggestions) { suggestions.replaceChildren(); suggestions.hidden = true; }
    window.scrollTo({top: 0, behavior: 'smooth'});
    if (focusInput) window.setTimeout(() => $('#searchQuery').focus(), 40);
  }

  function backToHome() {
    if (location.hash === '#search' && history.state && history.state.shortsPanel === 'search') {
      history.back();
      return;
    }
    if (location.hash === '#search') history.replaceState({shortsPanel: 'home'}, '', location.pathname + location.search);
    showPanel('browsePanel');
  }

  function getRecents() {
    try {
      const parsed = JSON.parse(localStorage.getItem(RECENTS_KEY) || '[]');
      return Array.isArray(parsed) ? parsed.filter(item => item && typeof item.url === 'string').slice(0, 8) : [];
    } catch (_) { return []; }
  }

  function saveRecent(url, title) {
    try {
      const entries = [{url, title: title || url} , ...getRecents().filter(item => item.url !== url)].slice(0, 8);
      localStorage.setItem(RECENTS_KEY, JSON.stringify(entries));
    } catch (_) {}
  }

  function renderRecents() {
    const list = $('#recentSites');
    const items = getRecents();
    list.replaceChildren();
    if (!items.length) {
      const empty = document.createElement('p');
      empty.className = 'empty-state';
      empty.textContent = 'Pages you visit will show up here.';
      list.append(empty);
      return;
    }
    items.forEach(item => {
      let host = item.url;
      try { host = new URL(item.url).hostname.replace(/^www\./, ''); } catch (_) {}
      const button = document.createElement('button');
      button.type = 'button'; button.className = 'recent-item';
      const icon = document.createElement('span'); icon.className = 'recent-favicon'; icon.innerHTML = '<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true"><use href="#icon-external"></use></svg>'; 
      const copy = document.createElement('span'); copy.className = 'recent-copy';
      const title = document.createElement('b'); title.textContent = item.title || host;
      const subtitle = document.createElement('small'); subtitle.textContent = host;
      copy.append(title, subtitle); button.append(icon, copy);
      button.addEventListener('click', () => location.href = `shorts://open?url=${encodeURIComponent(item.url)}`);
      list.append(button);
    });
  }

  $('#settingsSearchEngine').addEventListener('change', event => saveEngine(event.target.value));
  $('#searchForm').addEventListener('submit', event => { event.preventDefault(); submitSearch($('#searchQuery').value); });
  $('#searchQuery').addEventListener('input', event => renderSearchSuggestions(event.target.value));
  $('#searchQuery').addEventListener('keydown', event => { if (event.key === 'Escape') { $('#searchSuggestions').hidden = true; } });
  $('#searchBack').addEventListener('click', backToHome);
  $('#clearSearches').addEventListener('click', () => {
    try { localStorage.removeItem(SEARCH_HISTORY_KEY); } catch (_) {}
    renderSearchHistory();
    toast('Recent searches cleared.');
  });
  $('#themeSettingsButton').addEventListener('click', setTheme);
  for (const id of ['largeText', 'strongContrast', 'lessMotion']) {
    const input = $('#' + id);
    const key = 'shorts-appearance-' + id;
    try { input.checked = localStorage.getItem(key) === '1'; } catch (_) {}
    document.documentElement.classList.toggle(id, input.checked);
    input.addEventListener('change', () => {
      document.documentElement.classList.toggle(id, input.checked);
      try { localStorage.setItem(key, input.checked ? '1' : '0'); } catch (_) {}
    });
  }
  const settingsCards = $$('#mePanel .settings-card');
  $('#filterSettings').addEventListener('input', event => {
    const query = event.target.value.trim().toLowerCase();
    let count = 0;
    settingsCards.forEach(card => {
      card.hidden = !card.textContent.toLowerCase().includes(query);
      if (!card.hidden) count++;
    });
    $('#settingsCount').textContent = !query ? '' : count ? `${count} matching section${count === 1 ? '' : 's'}` : 'No matching settings. Try a different word.';
  });
  $$('[data-panel]').forEach(button => button.addEventListener('click', () => showPanel(button.dataset.panel)));
  $$('[data-action="open-library"]').forEach(button => button.addEventListener('click', () => { location.href = 'shorts://library'; }));
  $$('[data-action="open-downloads"]').forEach(button => button.addEventListener('click', () => { location.href = 'shorts://library?section=downloads'; }));
  $('#clearRecentSites').addEventListener('click', () => {
    try { localStorage.removeItem(RECENTS_KEY); } catch (_) {}
    renderRecents(); toast('Recently visited pages cleared.');
  });
  $('#clearHistoryButton').addEventListener('click', () => {
    try { localStorage.removeItem(RECENTS_KEY); } catch (_) {}
    renderRecents(); location.href = 'shorts://clearhistory';
  });
  $('#clearBrowserDataButton').addEventListener('click', () => { location.href = 'shorts://cleardata'; });
  $('#chooseDefaultBrowser').addEventListener('click', () => { location.href = 'shorts://defaultbrowser'; });
  $('#openSiteSettings').addEventListener('click', () => { location.href = 'shorts://sitesettings'; });
  $('#openDiagnostics').addEventListener('click', () => { location.href = 'shorts://diagnostics'; });
  $('#blockThirdPartyCookies').addEventListener('change', event => { location.href = 'shorts://cookiepolicy?block=' + (event.target.checked ? '1' : '0'); });
  $('#blockKnownTrackers').addEventListener('change', event => { const enabled = event.target.checked; const previous = ($('#trackerBlockedCount').textContent || '0').match(/^\d+/); renderTrackerShield(enabled, previous ? Number(previous[0]) : 0); location.href = 'shorts://trackerpolicy?block=' + (enabled ? '1' : '0'); });
  $('#wifiOnlyDownloads').addEventListener('change', event => { location.href = 'shorts://downloadpolicy?wifi=' + (event.target.checked ? '1' : '0'); });
  $('#openUpdates').addEventListener('click', () => { location.href = 'shorts://updates'; });
  $('#openVault').addEventListener('click', () => { location.href = 'shorts://vault'; });
  $('#openBackup').addEventListener('click', () => { location.href = 'shorts://backup'; });
  $('#openFullGuide').addEventListener('click', openGuide);
  $('#openPrivateBrowsing').addEventListener('click', () => { location.href = 'shorts://private'; });
  document.addEventListener('click', event => {
    const anchor = event.target.closest('a[href]');
    if (!anchor || anchor.target === '_blank' || event.defaultPrevented || event.button !== 0) return;
    const href = anchor.getAttribute('href') || '';
    if (href.startsWith('shorts://')) { event.preventDefault(); location.href = href; }
  });
  function setNativeRecents(encoded) {
    try {
      const parsed = typeof encoded === 'string' ? JSON.parse(encoded) : encoded;
      if (Array.isArray(parsed)) localStorage.setItem(RECENTS_KEY, JSON.stringify(parsed.filter(item => item && typeof item.url === 'string').slice(0, 8)));
    } catch (_) {}
    renderRecents();
  }
  function setNativeSearchEngine(engine) {
    if (!validEngine(engine)) return;
    try { localStorage.setItem(ENGINE_KEY, engine); } catch (_) {}
    $('#settingsSearchEngine').value = engine;
  }
  function setNativeCookiePolicy(block) {
    $('#blockThirdPartyCookies').checked = Boolean(block);
  }
  function renderTrackerShield(enabled, count) {
    const card = $('.privacy-shield-card');
    const status = $('#trackerShieldStatus');
    const countLabel = $('#trackerBlockedCount');
    const toggle = $('#blockKnownTrackers');
    if (toggle) toggle.checked = Boolean(enabled);
    if (card) card.classList.toggle('shield-paused', !enabled);
    if (status) {
      status.classList.toggle('paused', !enabled);
      const copy = status.querySelector('span');
      if (copy) copy.textContent = enabled ? 'Protection is active' : 'Tracker blocking is paused';
    }
    if (countLabel) countLabel.textContent = Math.max(0, Number(count) || 0) + ' this session';
  }
  function setNativeTrackerPolicy(enabled, count) { renderTrackerShield(Boolean(enabled), count); }
  function setNativeDownloadPolicy(wifiOnly) { $('#wifiOnlyDownloads').checked = Boolean(wifiOnly); }
  // Local-only first-run guide: never asks for a login or collects personal data.
  const topics = [
    {title: 'Browse and search', description: 'Tap Search the web on the home screen to open dedicated search. While browsing a website, use the browser bar to navigate and manage tabs.', icon: '#icon-search', accent: 'gold'},
    {title: 'Download files', description: 'Save supported files and check their progress in Downloads. Some websites restrict downloads; only save files you have permission to use.', icon: '#icon-download', accent: 'mint'},
    {title: 'Organize your library', description: 'Open the Library to sort, share, rename or remove downloaded files. Use the cleaner carefully; review what will be deleted.', icon: '#icon-book', accent: 'blue'},
    {title: 'Send and receive', description: 'Send files directly over local Wi-Fi. On the receiving phone, tap Receive over Wi-Fi, keep both phones on the same Wi-Fi or hotspot, tap Copy connection details, then use Paste receiver details on the sending phone. The receiver must approve incoming files. Use a trusted Wi-Fi network: local transfers are not encrypted in transit. Android sharing remains as a fallback.', icon: '#icon-transfer', accent: 'mint'},
    {title: 'Read the KJV Bible', description: 'Open the Christian Section for Genesis through Revelation (KJV), English hymns, original Yoruba hymns, C&S hymn links and church notes. Choose a book and chapter, adjust text size and save readings. The release build checks all 66 books before packaging the Bible. English and Yoruba hymnbooks are in their own sections; the C&S collection opens from its source website.', icon: '#icon-book', accent: 'gold'},
    {title: 'Read the Quran', description: 'Open the Muslim Section to read and bookmark all 114 Arabic surahs offline. This edition contains Arabic text; an English translation is not included.', icon: '#icon-book', accent: 'mint'},
    {title: 'Keep church and study notes', description: 'Record the date, time, church, location, service, speaker, Bible passage, theme and sermon notes. Search old notes later, and export a backup before changing phones. Backup files are not encrypted.', icon: '#icon-book', accent: 'blue'},
    {title: 'Protect your private files', description: 'Use Private Vault for protected files, with your PIN or fingerprint where supported. Do not uninstall or clear app data before checking backups and signing.', icon: '#icon-shield', accent: 'gold'}
  ];
  topics.push(
    {title: 'Edit photos and videos', description: 'Open Media Studio. Tap a photo preview to compare edits with the original. For video, drag the gold ends to trim, then preview your selection before exporting.', icon: '#icon-film', accent: 'gold'},
    {title: 'Draw an animation', description: 'Choose Animation Studio in Media Studio. Open a project, tap Focus for a larger canvas, then Draw. Tap Done to return to the full editor.', icon: '#icon-sparkles', accent: 'blue'},
    {title: 'Make text easier to read', description: 'Open Settings and find Appearance. Choose a theme, enlarge text, increase contrast or reduce motion. For native Android screens, use your device’s font size settings.', icon: '#icon-settings', accent: 'mint'}
  );
  topics.forEach((topic, i) => $('#guideTopic').add(new Option(topic.title, String(i))));
  const welcome = [topics[0], topics[1], {title: 'Make it yours', description: 'Open Settings to adjust text, contrast and motion. Tap Guide on the home screen for help with transfers, editing, reading and private files.', icon: '#icon-settings', accent: 'mint'}];
  let guideSlides = topics;
  let guidePage = 0;
  let guideOrigin;
  let guideOpen = false;
  function renderGuide() {
    const slide = guideSlides[guidePage];
    $('#guideTitle').textContent = slide.title;
    $('#guideDescription').textContent = slide.description;
    $('#guideVisual use').setAttribute('href', slide.icon);
    const progress = $('#guideProgress');
    if (progress.children.length !== guideSlides.length) {
      progress.replaceChildren();
      for (let i = 0; i < guideSlides.length; i++) {
        const dot = document.createElement('span'); dot.setAttribute('aria-hidden', 'true');
        progress.appendChild(dot);
      }
    }
    Array.from(progress.children).forEach((dot, i) => {
      dot.classList.toggle('on', i === guidePage);
      dot.classList.toggle('past', i < guidePage);
    });
    $('#guideStep').textContent = String(guidePage + 1).padStart(2, '0') + ' / ' + String(guideSlides.length).padStart(2, '0');
    $('#guideVisual').dataset.accent = slide.accent;
    // Restart the gentle illustration transition for each page; honor reduced motion in CSS.
    const graphic = $('#guideVisual');
    graphic.classList.remove('guide-refresh');
    void graphic.offsetWidth;
    graphic.classList.add('guide-refresh');
    $('#guideNext').textContent = guidePage === guideSlides.length - 1 ? 'Finish ✓' : 'Next →';
    $('#guideSkip').hidden = guidePage !== 0 || guideSlides !== welcome;
    $('#guideBack').hidden = guidePage === 0;
    $('#guideTopic').value = String(guidePage);
    $('#guideTitle').focus({preventScroll:true});
    $('.guide-dialog').scrollTop = 0;
  }
  function openGuide(firstRun) {
    guideOrigin = document.activeElement;
    guideSlides = firstRun === true ? welcome : topics;
    $('#topicPicker').hidden = guideSlides === welcome;
    guidePage = 0; guideOpen = true;
    $('#guideOverlay').hidden = false;
    document.body.classList.add('guide-open');
    $$('.app-shell, .bottom-nav').forEach(el => el.inert = true);
    renderGuide();
  }
  function closeGuide() {
    guideOpen = false; $('#guideOverlay').hidden = true;
    document.body.classList.remove('guide-open');
    $$('.app-shell, .bottom-nav').forEach(el => el.inert = false);
    try { localStorage.setItem(GUIDE_KEY, '1'); } catch (_) {}
    if (guideOrigin && guideOrigin !== document.body && guideOrigin.getClientRects().length) { guideOrigin.focus(); return; }
    if (document.body.classList.contains('settings-view')) $('#openFullGuide').focus();
    else $('#helpButton').focus();
  }
  $('#helpButton').addEventListener('click', openGuide);
  window.addEventListener('popstate', () => {
    if (location.hash === '#search') showSearchPanel(false, false);
    else if (document.body.classList.contains('search-view')) showPanel('browsePanel');
  });
  $('#guideClose').addEventListener('click', closeGuide);
  $('#guideSkip').addEventListener('click', closeGuide);
  $('#guideBack').addEventListener('click', () => { if (guidePage > 0) { guidePage--; renderGuide(); } });
  $('#guideTopic').addEventListener('change', event => { guidePage = Number(event.target.value); renderGuide(); });
  $('#guideNext').addEventListener('click', () => {
    if (guidePage < guideSlides.length - 1) { guidePage++; renderGuide(); }
    else closeGuide();
  });
  let guideTouchStart = null;
  $('#guideVisual').addEventListener('touchstart', e => { if (e.touches.length === 1) guideTouchStart = e.touches[0].clientX; }, {passive:true});
  $('#guideVisual').addEventListener('touchend', e => {
    if (guideTouchStart === null || !e.changedTouches.length) return;
    const distance = e.changedTouches[0].clientX - guideTouchStart;
    guideTouchStart = null;
    if (Math.abs(distance) < 45) return;
    guidePage = Math.max(0, Math.min(guideSlides.length - 1, guidePage + (distance < 0 ? 1 : -1)));
    renderGuide();
  }, {passive:true});
  document.addEventListener('keydown', event => {
    if (!guideOpen) return;
    if (event.key === 'Escape') { event.preventDefault(); closeGuide(); return; }
    if (event.key === 'Tab') {
      // Keep keyboard and screen-reader focus in the modal while it is visible.
      const buttons = $$('#guideOverlay button, #guideOverlay select').filter(button => button.getClientRects().length);
      const current = buttons.indexOf(document.activeElement);
      if (current >= 0) {
        event.preventDefault();
        buttons[(current + (event.shiftKey ? buttons.length - 1 : 1)) % buttons.length].focus();
      } else { event.preventDefault(); buttons[event.shiftKey ? buttons.length - 1 : 0].focus(); }
    }
  });
  let hasCompletedGuide = false;
  try { hasCompletedGuide = localStorage.getItem(GUIDE_KEY) === '1'; } catch (_) {}
  if (!hasCompletedGuide) openGuide(true);
  window.ShortsBrowser = {saveRecent, showPanel, toast, setNativeRecents, setNativeSearchEngine, setNativeCookiePolicy, setNativeDownloadPolicy, setNativeTrackerPolicy, openGuide, showSearchPanel, backToHome};
  loadPreferences();
  renderRecents();
  renderSearchHistory();
  // Restoring a local home page after backing out of search results restores the search destination.
  if (location.hash === '#search') showSearchPanel(false, false);
  else location.href = 'shorts://screen?view=browse';
})();
