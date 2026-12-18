/* ROADGUARD 360 browser workspace. Local records stay in this browser; no backend is configured. */
(() => {
  'use strict';

  const $ = (selector, root = document) => root.querySelector(selector);
  const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

  const make = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  };

  const I18n = window.RGI18n || {
    languages: [{ code: 'en', label: 'English' }],
    current: () => 'en',
    set: () => 'en',
    t: (source) => source
  };

  const statusSources = new WeakMap();
  const errorSources = new WeakMap();
  const tr = (source, params) => (I18n && typeof I18n.t === 'function' ? I18n.t(source, params) : source);

  const setStatus = (node, source, level = '', params = null) => {
    if (!node) return;
    statusSources.set(node, { source, level, params });
    node.textContent = tr(source, params);
    node.className = `status-line${level ? ` ${level}` : ''}`;
  };

  const setFieldError = (input, errorNode, message, params = null) => {
    if (errorNode) {
      if (message) errorSources.set(errorNode, { source: message, params });
      else errorSources.delete(errorNode);
      errorNode.textContent = message ? tr(message, params) : '';
    }
    if (!input) return;
    if (message) input.setAttribute('aria-invalid', 'true');
    else input.removeAttribute('aria-invalid');
  };

  const categoryLabelFor = (category) => ({
    pothole: 'Pothole',
    turn: 'Dangerous turn',
    accident: 'Accident-prone area',
    'damaged-road': 'Road damage',
    'poor-lighting': 'Poor lighting',
    obstacle: 'Obstacle',
    sos: 'SOS',
    'speed-warning': 'Speed warning',
    other: 'Other'
  }[category] || 'Other');

  const LANGUAGE_SEARCH_TERMS = {
    en: ['english', 'en'],
    te: ['telugu', 'తెలుగు', 'te'],
    hi: ['hindi', 'हिन्दी', 'हिंदी', 'hi'],
    ta: ['tamil', 'தமிழ்', 'ta']
  };

  const ROUTES = [
    'landing', 'dashboard', 'speed-monitor', 'road-hazards', 'pedestrian-alert',
    'helmet-safety', 'crash-detection', 'emergency-sos', 'emergency-contacts',
    'emergency-relay', 'reports', 'settings', 'about'
  ];

  const TITLES = {
    landing: 'Home',
    dashboard: 'Dashboard',
    'speed-monitor': 'Speed Monitor',
    'road-hazards': 'Road Hazards',
    'pedestrian-alert': 'Pedestrian Alert',
    'helmet-safety': 'Helmet Safety',
    'crash-detection': 'Crash Detection',
    'emergency-sos': 'Emergency SOS',
    'emergency-contacts': 'Emergency Contacts',
    'emergency-relay': 'Emergency Relay',
    reports: 'Reports',
    settings: 'Settings',
    about: 'About'
  };

  const LEGACY = {
    speed: 'speed-monitor', hazards: 'road-hazards', people: 'pedestrian-alert',
    helmet: 'helmet-safety', crash: 'crash-detection', sos: 'emergency-sos',
    contacts: 'emergency-contacts', relay: 'emergency-relay',
    connectivity: 'settings', home: 'landing'
  };

  const STORE_KEY = 'roadguard360.webapp.v3';
  const CATEGORIES = ['pothole', 'turn', 'accident', 'damaged-road', 'poor-lighting', 'obstacle', 'other'];
  const REPORT_CATEGORIES = CATEGORIES.concat('sos', 'speed-warning');
  const COUNTDOWN_SECONDS = [5, 10, 15, 20, 30, 45, 60];
  const OUTCOMES = [
    'active', 'cancelled', 'expired',
    'sms-preview', 'dialer-preview', 'sms-handoff', 'dialer-handoff'
  ];

  const DEFAULT_HAZARDS = [];
  const DEFAULT_REPORTS = [];
  const DEFAULT_CONTACTS = [];

  const clone = (value) => JSON.parse(JSON.stringify(value));
  const clamp = (value, min, max) => Math.max(min, Math.min(max, value));
  const text = (value, max) => (typeof value === 'string' ? value.slice(0, max) : '');
  const digits = (value) => text(value, 24).replace(/\D/g, '');
  const timeLabel = () => new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  const uid = (prefix) => `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 7)}`;
  let storageLoadError = '';
  let storageSaveError = '';

  function defaults() {
    return {
      version: 3,
      mode: navigator.onLine ? 'online' : 'offline',
      theme: 'navy',
      notifyAdvisories: true,
      notifySos: true,
      profile: { name: '', vehicle: '' },
      speed: { value: null, limit: 50, custom: 50, accuracy: null, updatedAt: 0 },
      contacts: clone(DEFAULT_CONTACTS),
      hazards: clone(DEFAULT_HAZARDS),
      reports: clone(DEFAULT_REPORTS),
      sos: { active: false, endsAt: 0, durationMs: 15000, outcome: 'idle', detail: '', contactId: '' },
      sosHistory: [],
      activity: []
    };
  }
  function sanitizeContacts(value, fallback) {
    if (!Array.isArray(value)) return clone(fallback);
    const list = value.filter((item) => item && typeof item === 'object')
      .filter((item) => !['ct-1', 'ct-2'].includes(item.id))
      .slice(0, 50).map((item) => ({
      id: text(item.id, 50) || uid('ct'),
      name: text(item.name, 40),
      phone: text(item.phone, 24),
      relationship: text(item.relationship, 40),
      primary: item.primary === true
    })).filter((item) => item.name.length >= 2 && digits(item.phone).length >= 10);
    if (list.length) {
      let primarySeen = false;
      list.forEach((contact) => {
        if (contact.primary && !primarySeen) primarySeen = true;
        else contact.primary = false;
      });
      if (!primarySeen) list[0].primary = true;
    }
    return list;
  }

  function sanitizeHazards(value, fallback) {
    if (!Array.isArray(value)) return clone(fallback);
    return value.filter((item) => item && typeof item === 'object')
      .filter((item) => !/^hz-[1-6]$/.test(item.id || ''))
      .slice(0, 80).map((item) => {
      const hasCoordinates = typeof item.latitude === 'number' && Number.isFinite(item.latitude)
        && item.latitude >= -90 && item.latitude <= 90
        && typeof item.longitude === 'number' && Number.isFinite(item.longitude)
        && item.longitude >= -180 && item.longitude <= 180;
      return {
        id: text(item.id, 50) || uid('hz'),
        category: CATEGORIES.includes(item.category) ? item.category : 'pothole',
        label: text(item.label, 50) || 'Road hazard',
        location: text(item.location, 80),
        reportId: text(item.reportId, 50),
        latitude: hasCoordinates ? item.latitude : null,
        longitude: hasCoordinates ? item.longitude : null,
        status: 'Saved here · not checked',
        note: text(item.note, 160),
        createdAt: Number(item.createdAt) || Date.now()
      };
    });
  }

  function sanitizeReports(value, fallback) {
    if (!Array.isArray(value)) return clone(fallback);
    return value.filter((item) => item && typeof item === 'object')
      .filter((item) => item.source !== 'sample' && !/^rp-[1-5]$/.test(item.id || ''))
      .slice(0, 80).map((item) => {
      const hasCoordinates = typeof item.latitude === 'number' && Number.isFinite(item.latitude)
        && item.latitude >= -90 && item.latitude <= 90
        && typeof item.longitude === 'number' && Number.isFinite(item.longitude)
        && item.longitude >= -180 && item.longitude <= 180;
      const createdAt = typeof item.createdAt === 'string' && Number.isFinite(Date.parse(item.createdAt))
        ? item.createdAt
        : new Date(Number(item.createdAt) || Date.now()).toISOString();
      return {
      id: text(item.id, 50) || uid('rp'),
      category: REPORT_CATEGORIES.includes(item.category) ? item.category : 'other',
      title: text(item.title, 80) || 'Local report',
      location: text(item.location, 80),
      detail: text(item.detail, 240),
      createdAt,
      latitude: hasCoordinates ? item.latitude : null,
      longitude: hasCoordinates ? item.longitude : null,
      source: item.source === 'sos' ? 'sos' : 'local',
      syncStatus: 'not-configured'
      };
    });
  }

  function sanitizeActivity(value) {
    if (!Array.isArray(value)) return [];
    return value.filter((item) => item && typeof item === 'object').slice(0, 12).map((item) => ({
      id: text(item.id, 50) || uid('ac'),
      textValue: text(item.textValue || item.text, 140) || 'Local activity',
      route: ROUTES.includes(item.route) ? item.route : (LEGACY[item.route] || 'dashboard'),
      at: text(item.at, 30) || 'Time unavailable',
      unread: item.unread === true
    }));
  }

  function loadState() {
    const base = defaults();
    try {
      const raw = window.localStorage.getItem(STORE_KEY);
      if (!raw) return base;
      const saved = JSON.parse(raw);
      if (!saved || typeof saved !== 'object') return base;

      const speed = saved.speed && typeof saved.speed === 'object' ? saved.speed : {};
      const sos = saved.sos && typeof saved.sos === 'object' ? saved.sos : {};
      const history = Array.isArray(saved.sosHistory) ? saved.sosHistory : [];

      base.mode = navigator.onLine ? 'online' : 'offline';
      base.theme = saved.theme === 'slate' ? 'slate' : 'navy';
      base.notifyAdvisories = saved.notifyAdvisories !== false;
      base.notifySos = saved.notifySos !== false;
      const profile = saved.profile && typeof saved.profile === 'object' ? saved.profile : {};
      base.profile = {
        name: text(profile.name, 40),
        vehicle: text(profile.vehicle, 40)
      };
      base.speed = {
        value: null,
        limit: clamp(Number(speed.limit) || 50, 20, 140),
        custom: clamp(Number(speed.custom) || 50, 20, 140),
        accuracy: null,
        updatedAt: 0
      };
      base.contacts = sanitizeContacts(saved.contacts, base.contacts);
      base.hazards = sanitizeHazards(saved.hazards, base.hazards);
      base.reports = sanitizeReports(saved.reports, base.reports);
      base.sos = {
        active: sos.active === true,
        endsAt: Number(sos.endsAt) || 0,
        durationMs: COUNTDOWN_SECONDS.includes(Number(sos.durationMs) / 1000)
          ? Number(sos.durationMs)
          : 15000,
        outcome: OUTCOMES.includes(sos.outcome) ? sos.outcome : 'idle',
        detail: text(sos.detail, 200),
        contactId: text(sos.contactId, 50)
      };
      if (!base.contacts.some((contact) => contact.id === base.sos.contactId)) {
        const preferred = base.contacts.find((contact) => contact.primary) || base.contacts[0];
        base.sos.contactId = preferred ? preferred.id : '';
      }
      base.sosHistory = history.filter((item) => item && typeof item === 'object').slice(0, 20).map((item) => ({
        id: text(item.id, 50) || uid('sh'),
        label: text(item.label, 70) || 'SOS outcome',
        detail: text(item.detail, 200) || 'No action taken.',
        at: text(item.at, 30) || 'Time unavailable'
      }));
      base.activity = sanitizeActivity(saved.activity);
      return base;
    } catch (error) {
      storageLoadError = error instanceof Error ? error.message : 'Unknown browser storage error';
      return base;
    }
  }

  let state = loadState();
  let currentRoute = 'dashboard';
  let currentShell = 'landing';
  let dialogResolve = null;
  let sosTimer = null;
  let hazardCategory = 'all';
  let hazardRadius = 500;
  let selectedHazardId = state.hazards.length ? state.hazards[0].id : null;
  let reportCategory = 'all';
  let reportSearchTerm = '';
  let selectedReportId = state.reports.length ? state.reports[0].id : null;
  let reportFrom = '';
  let reportTo = '';
  let editingContactId = null;
  let browserPosition = null;
  let gpsAvailability = navigator.geolocation ? 'not-requested' : 'unsupported';
  let speedWarningActive = false;
  let pendingHazardPosition = null;
  let speedWatchId = null;
  let speedPreviousPosition = null;
  let speedStaleTimer = null;
  let cameraStream = null;
  let cameraTarget = null;
  let motionActive = false;
  let motionSamples = 0;
  let deferredInstallPrompt = null;

  function saveState() {
    try {
      window.localStorage.setItem(STORE_KEY, JSON.stringify(state));
      storageSaveError = '';
      return true;
    } catch (error) {
      storageSaveError = error instanceof Error ? error.message : 'Unknown browser storage error';
      return false;
    }
  }

  function commit() {
    if (!saveState()) toast(tr('Could not save browser data: {error}. Changes may be lost when this page closes.', { error: storageSaveError }), 'error');
  }

  /* ---------- Feedback, dialogs and shared helpers ---------- */
  function toast(message, kind = 'info', params = null) {
    const host = $('#toast-host');
    if (!host) return;
    const item = make('div', `toast ${kind}`);
    item.setAttribute('data-i18n-ignore', '');
    item.append(make('span', '', tr(message, params)));
    const close = make('button', '', '×');
    close.type = 'button';
    close.setAttribute('aria-label', tr('Dismiss notification'));
    close.addEventListener('click', () => item.remove());
    item.append(close);
    host.append(item);
    window.setTimeout(() => item.remove(), 4500);
  }

  function addActivity(message, route) {
    state.activity.unshift({
      id: uid('ac'),
      textValue: text(message, 140),
      route: ROUTES.includes(route) ? route : 'dashboard',
      at: timeLabel(),
      unread: true
    });
    state.activity = state.activity.slice(0, 12);
    commit();
    renderDashboard();
    renderNotifications();
  }

  function advisory(message, route = currentRoute, params = null) {
    const resolved = tr(message, params);
    addActivity(resolved, route);
    if (state.notifyAdvisories) toast(resolved, 'info');
  }

  function sosNotice(message, route = 'emergency-sos', params = null) {
    const resolved = tr(message, params);
    addActivity(resolved, route);
    if (state.notifySos) toast(resolved, 'warn');
  }

  function closeDialog(result) {
    const modal = $('#modal');
    if (!modal || modal.hidden) return;
    modal.hidden = true;
    const resolve = dialogResolve;
    dialogResolve = null;
    if (resolve) resolve(result);
  }

  function openDialog({ title, body, confirmLabel = 'Confirm', cancelLabel = 'Cancel', danger = true, infoOnly = false, extra, params = null }) {
    const modal = $('#modal');
    if (!modal) return Promise.resolve(false);
    $('#modal-title').textContent = tr(title, params);
    $('#modal-body').textContent = tr(body, params);
    const extraHost = $('#modal-extra');
    extraHost.replaceChildren();
    if (typeof extra === 'function') extra(extraHost);

    const confirm = $('#modal-confirm');
    const cancel = $('#modal-cancel');
    confirm.hidden = infoOnly;
    confirm.textContent = tr(confirmLabel);
    confirm.className = `btn ${danger ? 'btn-danger' : 'btn-primary'}`;
    cancel.textContent = tr(infoOnly ? 'Close' : cancelLabel);

    modal.hidden = false;
    dialogResolve = null;
    const result = new Promise((resolve) => { dialogResolve = resolve; });
    (infoOnly ? cancel : confirm).focus();
    return result;
  }

  const confirmDialog = (options) => openDialog({ ...options, infoOnly: false });
  const infoDialog = (options) => openDialog({ ...options, infoOnly: true });

  function addReport(report) {
    const saved = {
      id: uid('rp'),
      category: REPORT_CATEGORIES.includes(report.category) ? report.category : 'other',
      title: text(report.title, 80),
      location: text(report.location, 80),
      detail: text(report.detail, 240),
      createdAt: new Date().toISOString(),
      latitude: Number.isFinite(report.latitude) ? report.latitude : null,
      longitude: Number.isFinite(report.longitude) ? report.longitude : null,
      source: report.source === 'sos' ? 'sos' : 'local'
    };
    state.reports.unshift(saved);
    state.reports = state.reports.slice(0, 80);
    return saved;
  }

  /* ---------- Routing and app shell ---------- */
  /* Only two shell addresses are canonical: the landing page and the app.
   * Features are switched inside the app; they never get their own URL. */
  function hashTarget() {
    const raw = window.location.hash.replace(/^#\/?/, '').split('?')[0];
    if (raw === 'landing') return { shell: 'landing', feature: null };
    if (raw === 'app') return { shell: 'app', feature: null };
    if (ROUTES.includes(raw)) return { shell: 'app', feature: raw };
    if (LEGACY[raw]) return { shell: 'app', feature: LEGACY[raw] };
    return { shell: 'landing', feature: null };
  }

  function closeLandingExplore() {
    const panel = $('#landing-explore');
    const highlights = $('#landing-highlights');
    const button = $('#explore-features');
    const featuresLink = $('#landing-features-link');
    if (panel) panel.hidden = true;
    if (highlights) highlights.hidden = false;
    if (button) button.setAttribute('aria-expanded', 'false');
    if (featuresLink) featuresLink.classList.remove('is-active');
  }

  function openLandingExplore() {
    const panel = $('#landing-explore');
    const highlights = $('#landing-highlights');
    const button = $('#explore-features');
    const featuresLink = $('#landing-features-link');
    if (panel) panel.hidden = false;
    if (highlights) highlights.hidden = true;
    if (button) button.setAttribute('aria-expanded', 'true');
    if (featuresLink) featuresLink.classList.add('is-active');
  }

  function closeSidebar() {
    const sidebar = $('#sidebar');
    const scrim = $('#scrim');
    const toggle = $('#nav-toggle');
    if (!sidebar || !scrim || !toggle) return;
    sidebar.classList.remove('is-open');
    scrim.hidden = true;
    toggle.setAttribute('aria-expanded', 'false');
    toggle.setAttribute('aria-label', 'Open navigation');
  }

  function closePopovers() {
    const panel = $('#notification-panel');
    const menu = $('#profile-menu');
    const bell = $('#notification-button');
    const profile = $('#profile-button');
    if (panel) panel.hidden = true;
    if (menu) menu.hidden = true;
    if (bell) bell.setAttribute('aria-expanded', 'false');
    if (profile) profile.setAttribute('aria-expanded', 'false');
  }

  function renderRoute(route) {
    if (route === 'dashboard') renderDashboard();
    if (route === 'speed-monitor') renderSpeed();
    if (route === 'road-hazards') renderHazards();
    if (route === 'pedestrian-alert') renderPedestrian();
    if (route === 'helmet-safety') renderHelmet();
    if (route === 'crash-detection') renderCrash();
    if (route === 'emergency-sos') renderSos();
    if (route === 'emergency-contacts') renderContacts();
    if (route === 'emergency-relay') renderRelay();
    if (route === 'reports') renderReports();
    if (route === 'settings') renderSettings();
  }

  function navigate(route, updateHash = true) {
    const target = ROUTES.includes(route) ? route : 'landing';
    if (currentShell === 'app' && currentRoute === 'speed-monitor' && target !== 'speed-monitor') stopSpeedMonitor();
    if (currentShell === 'app' && (currentRoute === 'pedestrian-alert' || currentRoute === 'helmet-safety') && target !== currentRoute) stopCamera();
    if (currentShell === 'app' && currentRoute === 'crash-detection' && target !== 'crash-detection') stopMotionCheck();

    if (target === 'landing') {
      currentShell = 'landing';
      currentRoute = 'landing';
      document.body.classList.add('landing-route');
      $$('[data-route-panel]').forEach((panel) => { panel.hidden = panel.dataset.routePanel !== 'landing'; });
    } else {
      currentShell = 'app';
      currentRoute = target;
      document.body.classList.remove('landing-route');
      $$('[data-route-panel]').forEach((panel) => { panel.hidden = panel.dataset.routePanel !== target; });
      $$('[data-route-link]').forEach((link) => {
        const active = link.dataset.routeLink === target;
        link.classList.toggle('is-active', active);
        if (active) link.setAttribute('aria-current', 'page');
        else link.removeAttribute('aria-current');
      });
      const title = $('#current-page-title');
      if (title) title.textContent = tr(TITLES[target]);
      renderRoute(target);
    }

    closeSidebar();
    closePopovers();
    if (currentShell === 'app') closeLandingExplore();
    const canonical = currentShell === 'landing' ? '#/landing' : '#/app';
    if (updateHash && window.location.hash !== canonical) window.location.hash = canonical;
    if (window.scrollTo) window.scrollTo(0, 0);
  }

  window.addEventListener('hashchange', () => {
    const target = hashTarget();
    const canonical = target.shell === 'landing' ? '#/landing' : '#/app';
    if (window.location.hash !== canonical) {
      try { window.history.replaceState(null, '', canonical); } catch { /* keep current URL */ }
    }
    if (target.shell !== currentShell) {
      navigate(target.shell === 'landing' ? 'landing' : (target.feature || 'dashboard'), false);
    } else if (target.shell === 'app' && target.feature && target.feature !== currentRoute) {
      navigate(target.feature, false);
    }
  });

  document.addEventListener('click', (event) => {
    const routeButton = event.target.closest('[data-route-button]');
    if (routeButton) {
      event.preventDefault();
      navigate(routeButton.dataset.routeButton);
      return;
    }
    const routeLink = event.target.closest('[data-route-link]');
    if (routeLink) {
      event.preventDefault();
      closeSidebar();
      closePopovers();
      navigate(routeLink.dataset.routeLink);
    }
  });

  const skipLink = $('.skip-link');
  if (skipLink) {
    skipLink.addEventListener('click', (event) => {
      event.preventDefault();
      const workspace = $('#workspace');
      if (workspace) workspace.focus();
    });
  }

  const navToggle = $('#nav-toggle');
  if (navToggle) {
    navToggle.addEventListener('click', () => {
      const sidebar = $('#sidebar');
      const open = sidebar && sidebar.classList.contains('is-open');
      if (open) closeSidebar();
      else if (sidebar) {
        closePopovers();
        sidebar.classList.add('is-open');
        $('#scrim').hidden = false;
        navToggle.setAttribute('aria-expanded', 'true');
        navToggle.setAttribute('aria-label', 'Close navigation');
      }
    });
  }
  const scrim = $('#scrim');
  if (scrim) scrim.addEventListener('click', closeSidebar);

  const exploreFeatures = $('#explore-features');
  if (exploreFeatures) {
    exploreFeatures.addEventListener('click', () => {
      const panel = $('#landing-explore');
      if (panel && panel.hidden) openLandingExplore();
      else closeLandingExplore();
    });
  }
  const exploreBack = $('#explore-back');
  if (exploreBack) exploreBack.addEventListener('click', closeLandingExplore);
  const landingFeaturesLink = $('#landing-features-link');
  if (landingFeaturesLink) {
    landingFeaturesLink.addEventListener('click', () => {
      const panel = $('#landing-explore');
      if (panel && panel.hidden) openLandingExplore();
      else closeLandingExplore();
    });
  }

  document.addEventListener('click', (event) => {
    if (event.target.closest('.popover-wrap')) return;
    closePopovers();
  });

  document.addEventListener('keydown', (event) => {
    if (event.key !== 'Escape') return;
    if ($('#modal') && !$('#modal').hidden) closeDialog(false);
    else { closePopovers(); closeSidebar(); }
  });

  $('#modal-close').addEventListener('click', () => closeDialog(false));
  $('#modal-cancel').addEventListener('click', () => closeDialog(false));
  $('#modal-confirm').addEventListener('click', () => closeDialog(true));
  $('#modal').addEventListener('click', (event) => {
    if (event.target === $('#modal')) closeDialog(false);
  });

  /* ---------- Notifications and profile ---------- */
  function renderNotifications() {
    const list = $('#notification-list');
    const badge = $('#notification-count');
    if (!list) return;
    list.replaceChildren();

      if (!state.activity.length) {
      list.append(make('div', 'empty-inline', tr('No activity yet. Actions you take will appear here.')));
    } else {
      state.activity.slice(0, 8).forEach((item) => {
        const button = make('button', 'notification-item');
        button.type = 'button';
        button.append(make('b', '', item.textValue));
        button.append(make('small', '', `${tr(TITLES[item.route])} · ${item.at}`));
        button.addEventListener('click', () => {
          closePopovers();
          navigate(item.route);
        });
        list.append(button);
      });
    }

    const unread = state.activity.filter((item) => item.unread).length;
    if (badge) {
      badge.hidden = unread === 0;
      badge.textContent = unread > 9 ? '9+' : String(unread);
    }
  }

  const notificationButton = $('#notification-button');
  if (notificationButton) {
    notificationButton.addEventListener('click', () => {
      const panel = $('#notification-panel');
      const willOpen = panel && panel.hidden;
      closePopovers();
      if (!panel) return;
      panel.hidden = !willOpen;
      notificationButton.setAttribute('aria-expanded', String(Boolean(willOpen)));
      if (willOpen && state.activity.some((item) => item.unread)) {
        state.activity.forEach((item) => { item.unread = false; });
        commit();
        renderNotifications();
      }
    });
  }

  const notificationClear = $('#notification-clear');
  if (notificationClear) {
    notificationClear.addEventListener('click', async () => {
      if (!state.activity.length) { toast('There is no activity to clear.', 'info'); return; }
      const ok = await confirmDialog({
        title: 'Clear local activity?',
        body: 'This removes the local notification list and recent activity from this browser only.',
        confirmLabel: 'Clear activity'
      });
      if (!ok) return;
      state.activity = [];
      commit();
      renderNotifications();
      renderDashboard();
      toast('Local activity cleared.');
    });
  }

  function renderProfile() {
    const name = state.profile && state.profile.name ? state.profile.name.trim() : '';
    const vehicle = state.profile && state.profile.vehicle ? state.profile.vehicle.trim() : '';
    const avatarText = name ? initials(name) : 'RG';
    const avatar = $('#profile-avatar');
    const avatarLarge = $('#profile-avatar-large');
    const label = $('#profile-label');
    const displayName = $('#profile-display-name');
    const displayNote = $('#profile-display-note');
    const nameInput = $('#profile-name-input');
    const vehicleInput = $('#profile-vehicle-input');
    if (avatar) avatar.textContent = avatarText;
    if (avatarLarge) avatarLarge.textContent = avatarText;
    if (label) label.textContent = name || tr('Your profile');
    if (displayName) displayName.textContent = name || 'ROADGUARD 360';
    if (displayNote) displayNote.textContent = vehicle ? `${vehicle} · ${tr('Saved on this device')}` : tr('Saved on this device · No account needed');
    if (nameInput && document.activeElement !== nameInput) nameInput.value = name;
    if (vehicleInput && document.activeElement !== vehicleInput) vehicleInput.value = vehicle;
  }

  const profileButton = $('#profile-button');
  if (profileButton) {
    profileButton.addEventListener('click', () => {
      const menu = $('#profile-menu');
      const willOpen = menu && menu.hidden;
      closePopovers();
      if (!menu) return;
      menu.hidden = !willOpen;
      profileButton.setAttribute('aria-expanded', String(Boolean(willOpen)));
      if (willOpen) renderProfile();
    });
  }

  const profileForm = $('#profile-form');
  if (profileForm) {
    profileForm.addEventListener('submit', (event) => {
      event.preventDefault();
      const nameInput = $('#profile-name-input');
      const vehicleInput = $('#profile-vehicle-input');
      state.profile = {
        name: nameInput ? nameInput.value.trim().slice(0, 40) : '',
        vehicle: vehicleInput ? vehicleInput.value.trim().slice(0, 40) : ''
      };
      commit();
      renderProfile();
      advisory(state.profile.name ? 'Profile saved on this device.' : 'Profile cleared from this device.', currentRoute);
    });
  }

  /* ---------- Connectivity and appearance ---------- */
  function renderModeUI() {
    const chip = $('#mode-chip');
    const chipText = $('#mode-chip-text');
    const dashMode = $('#dash-mode');
    const dashModeDetail = $('#dash-mode-detail');
    const online = navigator.onLine;
    state.mode = online ? 'online' : 'offline';
    if (chip) {
      chip.classList.toggle('is-online', online);
      chip.classList.toggle('is-offline', !online);
    }
    if (chipText) chipText.textContent = tr(online ? 'Online' : 'Offline');
    if (dashMode) dashMode.textContent = tr(online ? 'Online' : 'Offline');
    if (dashModeDetail) {
      dashModeDetail.textContent = tr(online
        ? 'The app keeps working if the internet drops'
        : 'Saved details are still available here');
    }
  }

  window.addEventListener('online', () => {
    renderModeUI();
    renderDashboard();
    if (currentRoute === 'settings') renderSettings();
  });
  window.addEventListener('offline', () => {
    renderModeUI();
    renderDashboard();
    if (currentRoute === 'settings') renderSettings();
  });

  /* ---------- Dashboard ---------- */
  function renderDashboard() {
    const totalRecords = state.reports.length + state.contacts.length;
    const dataNode = $('#dash-data');
    const dataDetail = $('#dash-data-detail');
    if (dataNode) dataNode.textContent = tr(totalRecords ? 'Saved on this device' : 'No records yet');
    if (dataDetail) {
      dataDetail.textContent = tr('{reports} reports · {contacts} contacts', {
        reports: state.reports.length,
        contacts: state.contacts.length
      });
    }

    const sosNode = $('#dash-sos');
    if (sosNode) {
      sosNode.textContent = tr(state.sos.active
        ? 'Countdown active'
        : state.sos.outcome === 'idle' ? 'Ready · you confirm' : sosHeadline());
    }
    const gpsNode = $('#dash-gps');
    if (gpsNode) {
      if (!navigator.geolocation) gpsNode.textContent = tr('Not supported');
      else if (speedWatchId !== null) {
        gpsNode.textContent = tr(Number.isFinite(state.speed.value) ? 'GPS active' : 'Waiting for GPS');
      } else {
        gpsNode.textContent = tr({
          denied: 'Permission denied',
          unavailable: 'Location unavailable',
          weak: 'Weak GPS signal',
          timeout: 'Location timed out',
          stopped: 'Monitoring stopped',
          requesting: 'Requesting location'
        }[gpsAvailability] || 'Not requested');
      }
    }

    const speedNode = $('#dash-speed');
    if (speedNode) speedNode.textContent = Number.isFinite(state.speed.value)
      ? tr('{speed} km/h · live browser GPS', { speed: state.speed.value })
      : tr('No current reading');
    const contactNode = $('#dash-contacts');
    const contactDetail = $('#dash-contacts-detail');
    const primary = state.contacts.find((contact) => contact.primary);
    if (contactNode) contactNode.textContent = tr('{n} saved', { n: state.contacts.length });
    if (contactDetail) {
      contactDetail.textContent = primary
        ? tr('Primary: {name} · this browser', { name: primary.name })
        : tr('No primary contact saved');
    }

    const cameraNode = $('#dash-camera');
    if (cameraNode) {
      if (cameraStream) cameraNode.textContent = tr(cameraTarget === 'helmet' ? 'Front camera live' : 'Live camera view');
      else if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) cameraNode.textContent = tr('Not supported');
      else cameraNode.textContent = tr('Off');
    }
    const motionNode = $('#dash-motion');
    if (motionNode) {
      if (!('DeviceMotionEvent' in window)) motionNode.textContent = tr('Not supported');
      else if (motionActive) motionNode.textContent = tr(motionSamples ? 'Reading live' : 'Waiting for readings');
      else motionNode.textContent = tr('Not checked');
    }

    const recordsNode = $('#dash-records');
    const recordsDetail = $('#dash-records-detail');
    const reportHost = $('#dashboard-reports');
    if (recordsNode) recordsNode.textContent = tr('{n} records', { n: state.reports.length });
    if (recordsDetail) recordsDetail.textContent = state.reports.length
      ? tr('{n} hazard reports saved here', { n: state.hazards.length })
      : tr('No local reports saved');
    if (!reportHost) return;
    reportHost.replaceChildren();
    if (!state.reports.length) {
      reportHost.append(make('div', 'empty-inline', tr('No safety records have been saved in this browser.')));
      return;
    }
    state.reports.slice(0, 4).forEach((report) => {
      const row = make('div', 'activity-row');
      row.append(make('i'));
      const body = make('div');
      const timestamp = new Date(report.createdAt);
      const recorded = Number.isFinite(timestamp.getTime()) ? timestamp.toLocaleString() : tr('Time unavailable');
      const status = tr(report.source === 'sos' ? 'Saved here · no automatic action' : 'Saved here · not checked');
      const titleText = report.source === 'sos' ? report.title : tr(report.title);
      body.append(make('b', '', titleText), make('small', '', `${recorded} · ${status}`));
      row.append(body);
      reportHost.append(row);
    });
  }

  /* ---------- Speed Monitor ---------- */
  function bandFor(speed, limit) {
    if (!Number.isFinite(speed)) return { label: 'WAITING', level: 'warn', message: 'Waiting for reliable GPS samples. No speed is being estimated.' };
    if (speed > limit + 10) return { label: 'OVER', level: 'over', message: `GPS speed is well over your ${limit} km/h personal warning threshold.` };
    if (speed > limit) return { label: 'OVER', level: 'over', message: `GPS speed is over your ${limit} km/h personal warning threshold.` };
    if (speed >= limit - 10) return { label: 'NEAR', level: 'warn', message: `GPS speed is approaching your ${limit} km/h personal warning threshold.` };
    return { label: 'BELOW', level: '', message: `GPS speed is below your ${limit} km/h personal warning threshold.` };
  }

  function recordSpeedWarning(speed, accuracy) {
    addReport({
      category: 'speed-warning',
      title: 'Speed warning',
      detail: `Browser GPS measured ${speed} km/h above your ${state.speed.limit} km/h personal threshold (accuracy ±${Math.round(accuracy)} m). Exact coordinates were not saved.`,
      source: 'local'
    });
    commit();
    renderReports();
    advisory(`GPS speed is above your ${state.speed.limit} km/h personal warning threshold.`, 'speed-monitor');
  }

  function renderSpeed() {
    const limitRange = $('#speed-limit-range');
    const custom = $('#speed-custom');
    if (!limitRange || !custom) return;
    limitRange.value = String(clamp(state.speed.limit, 20, 140));
    if (document.activeElement !== custom) custom.value = String(state.speed.limit);

    const speedValue = $('#speed-value');
    const limitOut = $('#speed-limit-out');
    const hero = $('#speed-hero');
    const pill = $('#speed-state');
    const message = $('#speed-message');
    const status = $('#speed-status');
    const accuracy = $('#speed-accuracy');
    const updated = $('#speed-updated');
    const start = $('#speed-start');
    const stop = $('#speed-stop');
    const band = bandFor(state.speed.value, state.speed.limit);

    if (speedValue) speedValue.textContent = Number.isFinite(state.speed.value) ? String(state.speed.value) : '--';
    if (limitOut) limitOut.textContent = `${state.speed.limit} km/h`;
    if (pill) pill.textContent = band.label;
    if (hero) hero.className = `speed-hero${band.level ? ` ${band.level}` : ''}`;
    if (message) message.textContent = band.message;
    if (accuracy) accuracy.textContent = Number.isFinite(state.speed.accuracy) ? `±${Math.round(state.speed.accuracy)} m` : '—';
    if (updated) updated.textContent = state.speed.updatedAt ? new Date(state.speed.updatedAt).toLocaleTimeString() : '—';
    if (start) start.disabled = speedWatchId !== null || !navigator.geolocation;
    if (stop) stop.disabled = speedWatchId === null;
    if (status && !navigator.geolocation) setStatus(status, 'Geolocation is not supported by this browser.');
    $$('[data-limit]').forEach((button) => {
      const active = Number(button.dataset.limit) === state.speed.limit;
      button.classList.toggle('is-active', active);
      button.setAttribute('aria-pressed', String(active));
    });
    renderDashboard();
  }

  const speedLimitRange = $('#speed-limit-range');
  if (speedLimitRange) {
    speedLimitRange.addEventListener('input', () => {
      state.speed.limit = Number(speedLimitRange.value);
      state.speed.custom = state.speed.limit;
      speedWarningActive = false;
      commit();
      renderSpeed();
    });
  }
  const speedCustom = $('#speed-custom');
  if (speedCustom) {
    speedCustom.addEventListener('input', () => {
      const raw = speedCustom.value.trim();
      const value = Number(raw);
      if (raw === '' || !Number.isFinite(value) || value < 20 || value > 140) {
        setFieldError(speedCustom, $('#speed-custom-error'), 'Enter a whole number from 20 to 140.');
        return;
      }
      setFieldError(speedCustom, $('#speed-custom-error'), '');
      state.speed.limit = Math.round(value);
      state.speed.custom = Math.round(value);
      speedWarningActive = false;
      commit();
      renderSpeed();
    });
  }
  $$('[data-limit]').forEach((button) => {
    button.addEventListener('click', () => {
      state.speed.limit = Number(button.dataset.limit);
      state.speed.custom = state.speed.limit;
      speedWarningActive = false;
      commit();
      renderSpeed();
    });
  });
  function stopSpeedMonitor() {
    if (speedWatchId !== null && navigator.geolocation) navigator.geolocation.clearWatch(speedWatchId);
    speedWatchId = null;
    if (navigator.geolocation) gpsAvailability = 'stopped';
    speedWarningActive = false;
    speedPreviousPosition = null;
    browserPosition = null;
    state.speed.value = null;
    state.speed.accuracy = null;
    state.speed.updatedAt = 0;
    if (speedStaleTimer !== null) window.clearInterval(speedStaleTimer);
    speedStaleTimer = null;
    const status = $('#speed-status');
    if (status) setStatus(status, 'GPS monitoring stopped. Last reading is not live.', 'warn');
    renderSpeed();
  }

  function distanceMetres(a, b) {
    const radians = (value) => value * Math.PI / 180;
    const dLat = radians(b.latitude - a.latitude);
    const dLon = radians(b.longitude - a.longitude);
    const h = Math.sin(dLat / 2) ** 2
      + Math.cos(radians(a.latitude)) * Math.cos(radians(b.latitude)) * Math.sin(dLon / 2) ** 2;
    return 6371000 * 2 * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
  }

  function processSpeedPosition(position) {
    const accuracyValue = position.coords.accuracy;
    const current = {
      latitude: position.coords.latitude,
      longitude: position.coords.longitude,
      timestamp: position.timestamp
    };
    if (!Number.isFinite(current.latitude) || !Number.isFinite(current.longitude)
      || !Number.isFinite(current.timestamp) || Date.now() - current.timestamp > 8000) {
      gpsAvailability = 'unavailable';
      state.speed.value = null;
      state.speed.updatedAt = 0;
      setStatus($('#speed-status'), 'GPS fix is invalid or stale. Waiting for a fresh position.', 'warn');
      renderSpeed();
      return;
    }
    browserPosition = current;
    if (!Number.isFinite(accuracyValue) || accuracyValue > 35) {
      gpsAvailability = 'weak';
      state.speed.value = null;
      state.speed.accuracy = Number.isFinite(accuracyValue) ? accuracyValue : null;
      state.speed.updatedAt = 0;
      setStatus($('#speed-status'), 'GPS accuracy is weak (>35 m). Waiting for a reliable fix.', 'warn');
      renderSpeed();
      return;
    }
    gpsAvailability = 'available';

    let speedMetresPerSecond = position.coords.speed;
    if (!Number.isFinite(speedMetresPerSecond) || speedMetresPerSecond < 0) {
      if (speedPreviousPosition) {
        const elapsed = (current.timestamp - speedPreviousPosition.timestamp) / 1000;
        if (elapsed >= 1 && elapsed <= 10) {
          speedMetresPerSecond = distanceMetres(speedPreviousPosition, current) / elapsed;
        }
      }
    }
    speedPreviousPosition = current;
    if (!Number.isFinite(speedMetresPerSecond) || speedMetresPerSecond < 0 || speedMetresPerSecond > 61.1) {
      state.speed.value = null;
      state.speed.accuracy = accuracyValue;
      state.speed.updatedAt = 0;
      setStatus($('#speed-status'), 'Waiting for two reliable position samples before calculating speed.', 'warn');
      renderSpeed();
      return;
    }

    state.speed.value = Math.round(speedMetresPerSecond * 3.6);
    state.speed.accuracy = accuracyValue;
    state.speed.updatedAt = current.timestamp;
    setStatus($('#speed-status'), 'Live browser GPS reading. Location stays in this page and is not uploaded.', 'good');
    if (state.speed.value > state.speed.limit && !speedWarningActive) {
      speedWarningActive = true;
      recordSpeedWarning(state.speed.value, accuracyValue);
    } else if (state.speed.value <= state.speed.limit - 3) {
      speedWarningActive = false;
    }
    commit();
    renderSpeed();
  }

  const speedStart = $('#speed-start');
  if (speedStart) speedStart.addEventListener('click', () => {
    if (!navigator.geolocation) {
      setStatus($('#speed-status'), 'Geolocation is not supported by this browser.', 'error');
      return;
    }
    if (speedWatchId !== null) return;
    gpsAvailability = 'requesting';
    speedWarningActive = false;
    setStatus($('#speed-status'), 'Requesting browser location permission…');
    try {
      speedWatchId = navigator.geolocation.watchPosition(processSpeedPosition, (error) => {
        state.speed.value = null;
        state.speed.updatedAt = 0;
        const message = error.code === error.PERMISSION_DENIED
          ? 'Location permission was denied. Allow it in browser site settings to monitor speed.'
          : error.code === error.POSITION_UNAVAILABLE
            ? 'Location is unavailable. Check device location settings and try again.'
            : 'Location request timed out. Try again when GPS reception is better.';
        stopSpeedMonitor();
        gpsAvailability = error.code === error.PERMISSION_DENIED
          ? 'denied'
          : error.code === error.POSITION_UNAVAILABLE ? 'unavailable' : 'timeout';
        setStatus($('#speed-status'), message, 'error');
        renderSpeed();
      }, { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 });
    } catch (error) {
      speedWatchId = null;
      gpsAvailability = 'unavailable';
      setStatus($('#speed-status'), `Could not start GPS monitoring: ${error.message}`, 'error');
      renderSpeed();
      return;
    }
    speedStaleTimer = window.setInterval(() => {
      if (state.speed.updatedAt && Date.now() - state.speed.updatedAt > 8000) {
        state.speed.value = null;
        state.speed.updatedAt = 0;
        setStatus($('#speed-status'), 'GPS reading is stale (>8 s). Waiting for a fresh fix.', 'warn');
        renderSpeed();
      }
    }, 1000);
    renderSpeed();
  });
  const speedStop = $('#speed-stop');
  if (speedStop) speedStop.addEventListener('click', stopSpeedMonitor);
  document.addEventListener('visibilitychange', () => {
    if (document.hidden && speedWatchId !== null) stopSpeedMonitor();
  });
  window.addEventListener('pagehide', stopSpeedMonitor);
  window.addEventListener('pagehide', stopMotionCheck);

  /* ---------- Road Hazards ---------- */
  function renderHazards() {
    const listHost = $('#hazard-list');
    const detailHost = $('#hazard-detail');
    if (!listHost || !detailHost) return;

    const positionIsRecent = browserPosition && Date.now() - browserPosition.timestamp <= 60000;
    const referencePosition = positionIsRecent ? browserPosition : null;
    const visible = state.hazards
      .filter((hazard) => hazardCategory === 'all' || hazard.category === hazardCategory)
      .map((hazard) => ({
        ...hazard,
        distance: referencePosition && Number.isFinite(hazard.latitude) && Number.isFinite(hazard.longitude)
          ? distanceMetres(referencePosition, hazard)
          : null
      }))
      .filter((hazard) => hazard.distance === null || hazard.distance <= hazardRadius + referencePosition.accuracy);

    if (!visible.some((hazard) => hazard.id === selectedHazardId)) {
      selectedHazardId = visible.length ? visible[0].id : null;
    }

    listHost.replaceChildren();

    visible.forEach((hazard) => {
      const row = make('button', `hazard-row${hazard.id === selectedHazardId ? ' is-selected' : ''}`);
      row.type = 'button';
      row.dataset.hazardId = hazard.id;
      const dot = make('i', `dot ${hazard.category}`);
      const body = make('div');
      const distance = Number.isFinite(hazard.distance) ? `≈${Math.round(hazard.distance)} m away` : 'Distance unavailable';
      body.append(make('b', '', tr(hazard.label)), make('small', '', `${distance} · ${hazard.location || tr('Location not specified')}`));
      row.append(dot, body);
      listHost.append(row);
    });

    if (!visible.length) {
      listHost.append(make('div', 'empty-state', tr('No local reports match these filters.')));
    }

    const summary = $('#hazard-summary');
    if (summary) summary.textContent = tr('{shown} of {total} local reports shown', { shown: visible.length, total: state.hazards.length });
    const locationStatus = $('#hazard-location-status');
    const unknownDistanceCount = visible.filter((hazard) => !Number.isFinite(hazard.distance)).length;
    if (locationStatus) {
      locationStatus.textContent = referencePosition
        ? `Approximate distances use browser location (±${Math.round(referencePosition.accuracy)} m). ${unknownDistanceCount} report(s) without coordinates remain visible and are not radius-filtered.`
        : browserPosition
          ? 'Browser location is older than 1 minute. Request a fresh location; reports remain available.'
          : 'No browser location requested. Distances are unavailable; reports remain visible.';
    }
    $$('[data-hazard-category]').forEach((button) => {
      const active = button.dataset.hazardCategory === hazardCategory;
      button.classList.toggle('is-active', active);
      button.setAttribute('aria-pressed', String(active));
    });
    $$('[data-hazard-radius]').forEach((button) => {
      const active = Number(button.dataset.hazardRadius) === hazardRadius;
      button.classList.toggle('is-active', active);
      button.setAttribute('aria-pressed', String(active));
    });

    detailHost.replaceChildren();
    const selected = visible.find((hazard) => hazard.id === selectedHazardId);
    if (!selected) {
      detailHost.append(make('div', 'empty-state', 'Select a local report to view its details.'));
      return;
    }
    const grid = make('div', 'detail-value');
    const categoryLabel = $('#hazard-category option') &&
      [...$('#hazard-category').options].find((option) => option.value === selected.category);
    [['Report', selected.label],
      ['Category', categoryLabel ? categoryLabel.textContent : selected.category],
      ['Distance', Number.isFinite(selected.distance) ? `Approximately ${Math.round(selected.distance)} m` : 'Unavailable'],
      ['Location', selected.location || 'Not specified'], ['Status', selected.status]].forEach(([key, value]) => {
      const row = make('div');
      row.append(make('span', '', key), make('b', '', value));
      grid.append(row);
    });
    grid.append(make('p', '', selected.note));
    if (Number.isFinite(selected.latitude) && Number.isFinite(selected.longitude)) {
      grid.append(make('p', 'fine', `Coordinates saved with this report: ${selected.latitude.toFixed(5)}, ${selected.longitude.toFixed(5)}.`));
    } else {
      grid.append(make('p', 'fine', 'No coordinates were attached to this report.'));
    }
    detailHost.append(grid);
  }

  const hazardListContainer = $('#hazard-list');
  if (hazardListContainer) {
    hazardListContainer.addEventListener('click', (event) => {
      const target = event.target.closest('[data-hazard-id]');
      if (!target) return;
      selectedHazardId = target.dataset.hazardId;
      renderHazards();
    });
  }
  $$('[data-hazard-category]').forEach((button) => {
    button.addEventListener('click', () => { hazardCategory = button.dataset.hazardCategory; renderHazards(); });
  });
  $$('[data-hazard-radius]').forEach((button) => {
    button.addEventListener('click', () => { hazardRadius = Number(button.dataset.hazardRadius); renderHazards(); });
  });

  const hazardLocationButton = $('#hazard-location-button');
  if (hazardLocationButton) {
    hazardLocationButton.addEventListener('click', () => {
      if (!navigator.geolocation) {
        setStatus($('#hazard-location-status'), 'Geolocation is not supported by this browser.', 'error');
        return;
      }
      setStatus($('#hazard-location-status'), 'Requesting location permission…');
      navigator.geolocation.getCurrentPosition((position) => {
        browserPosition = {
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          timestamp: position.timestamp,
          accuracy: position.coords.accuracy
        };
        renderHazards();
      }, (error) => {
        const message = error.code === error.PERMISSION_DENIED
          ? 'Location permission was denied. Reports remain available without distances.'
          : 'Current location is unavailable. Reports remain available without distances.';
        setStatus($('#hazard-location-status'), message, 'warn');
      }, { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 });
    });
  }

  const hazardAttachLocation = $('#hazard-attach-location');
  if (hazardAttachLocation) {
    hazardAttachLocation.addEventListener('click', () => {
      if (!navigator.geolocation) {
        setStatus($('#hazard-location-capture'), 'Geolocation is not supported by this browser.', 'error');
        return;
      }
      setStatus($('#hazard-location-capture'), 'Requesting location permission…');
      navigator.geolocation.getCurrentPosition((position) => {
        pendingHazardPosition = {
          latitude: position.coords.latitude,
          longitude: position.coords.longitude
        };
        browserPosition = {
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          timestamp: position.timestamp,
          accuracy: position.coords.accuracy
        };
        setStatus($('#hazard-location-capture'), 'Current coordinates will be attached to this report and saved in this browser.');
      }, (error) => {
        pendingHazardPosition = null;
        const message = error.code === error.PERMISSION_DENIED
          ? 'Location permission was denied. No coordinates will be attached.'
          : 'Current location is unavailable. No coordinates will be attached.';
        setStatus($('#hazard-location-capture'), message, 'warn');
      }, { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 });
    });
  }

  const hazardForm = $('#hazard-form');
  if (hazardForm) {
    hazardForm.addEventListener('submit', (event) => {
      event.preventDefault();
      const category = $('#hazard-category');
      const location = $('#hazard-location');
      const note = $('#hazard-note');
      const categoryValue = category.value;
      const locationValue = location.value.trim();
      const noteValue = note.value.trim();
      let valid = true;

      if (!CATEGORIES.includes(categoryValue)) {
        setFieldError(category, $('#hazard-category-error'), 'Choose a report category.');
        valid = false;
      } else setFieldError(category, $('#hazard-category-error'), '');

      if (locationValue.length > 80) {
        setFieldError(location, $('#hazard-location-error'), 'Location description must be 80 characters or fewer.');
        valid = false;
      } else setFieldError(location, $('#hazard-location-error'), '');

      if (noteValue.length < 3) {
        setFieldError(note, $('#hazard-note-error'), 'Add a short note of at least 3 characters.');
        valid = false;
      } else setFieldError(note, $('#hazard-note-error'), '');

      const status = $('#hazard-status');
      if (!valid) {
        setStatus(status, 'Please fix the highlighted fields. No report was saved.', 'error');
        toast('Could not save the report. Check the highlighted fields.', 'error');
        return;
      }

      const label = categoryLabelFor(categoryValue);
      const hazard = {
        id: uid('hz'),
        category: categoryValue,
        label,
        location: locationValue,
        latitude: pendingHazardPosition ? pendingHazardPosition.latitude : null,
        longitude: pendingHazardPosition ? pendingHazardPosition.longitude : null,
        status: 'Saved here · not checked',
        note: noteValue,
        createdAt: Date.now()
      };
      const report = addReport({
        category: categoryValue,
        title: label,
        location: locationValue,
        detail: noteValue,
        latitude: hazard.latitude,
        longitude: hazard.longitude,
        source: 'local'
      });
      hazard.reportId = report.id;
      state.hazards.push(hazard);
      selectedHazardId = hazard.id;
      commit();
      setStatus(status, 'Report saved in this browser only. It has not been verified or shared.', 'good');
      renderAll();
      advisory(`Local report saved: ${label}.`, 'road-hazards');
      hazardForm.reset();
      pendingHazardPosition = null;
      setStatus($('#hazard-location-capture'), 'Precise location is not attached unless you request it below.');
    });
  }

  const hazardResetForm = $('#hazard-reset-form');
  if (hazardResetForm) {
    hazardResetForm.addEventListener('click', () => {
      const form = $('#hazard-form');
      if (form) form.reset();
      pendingHazardPosition = null;
      ['#hazard-category-error', '#hazard-location-error', '#hazard-note-error'].forEach((selector) => {
        const node = $(selector);
        if (node) node.textContent = '';
      });
      $$('#hazard-form input, #hazard-form select, #hazard-form textarea').forEach((input) => input.removeAttribute('aria-invalid'));
      setStatus($('#hazard-status'), 'Form cleared. Nothing was saved.');
      setStatus($('#hazard-location-capture'), 'Precise location is not attached unless you request it below.');
    });
  }

  const hazardResetData = $('#hazard-reset-data');
  if (hazardResetData) {
    hazardResetData.addEventListener('click', async () => {
      const ok = await confirmDialog({
        title: 'Clear local hazard reports?',
        body: 'Locally saved road-hazard reports will be removed from this browser. Contacts and SOS history stay unchanged.',
        confirmLabel: 'Reset hazards'
      });
      if (!ok) return;
      const hazardReportIds = new Set(state.hazards.map((hazard) => hazard.reportId).filter(Boolean));
      state.hazards = [];
      state.reports = state.reports.filter((report) => !hazardReportIds.has(report.id));
      selectedHazardId = null;
      commit();
      renderAll();
      advisory('Local road-hazard reports cleared.', 'road-hazards');
    });
  }

  /* ---------- Pedestrian Alert: real browser camera ---------- */
  function cameraSupported() {
    return Boolean(navigator.mediaDevices && typeof navigator.mediaDevices.getUserMedia === 'function');
  }

  function renderCameraView(target) {
    const isHelmet = target === 'helmet';
    const video = $(isHelmet ? '#helmet-camera-preview' : '#camera-preview');
    const placeholder = $(isHelmet ? '#helmet-camera-placeholder' : '#camera-placeholder');
    const start = $(isHelmet ? '#helmet-camera-start' : '#camera-start');
    const stop = $(isHelmet ? '#helmet-camera-stop' : '#camera-stop');
    const status = $(isHelmet ? '#helmet-camera-status' : '#camera-status');
    const isActiveHere = Boolean(cameraStream && cameraTarget === target);
    if (video) video.hidden = !isActiveHere;
    if (placeholder) placeholder.hidden = isActiveHere;
    if (start) start.disabled = isActiveHere || !cameraSupported();
    if (stop) stop.disabled = !isActiveHere;
    if (status && !isActiveHere && !cameraSupported()) {
      setStatus(status, 'This browser cannot open a camera. Use a supported browser, or use the Android app for camera checks.', 'error');
    }
  }

  function renderPedestrian() {
    renderCameraView('pedestrian');
    renderDashboard();
  }

  function renderHelmet() {
    renderCameraView('helmet');
    renderDashboard();
  }

  async function startCamera(target = 'pedestrian') {
    const isHelmet = target === 'helmet';
    const status = $(isHelmet ? '#helmet-camera-status' : '#camera-status');
    if (!cameraSupported()) {
      setStatus(status, 'This browser cannot open a camera. Use a supported browser, or use the Android app for camera checks.', 'error');
      renderCameraView(target);
      renderDashboard();
      return;
    }
    if (cameraStream && cameraTarget === target) return;
    if (cameraStream) stopCamera();
    setStatus(status, 'Requesting camera permission…');
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: isHelmet ? 'user' : 'environment' } },
        audio: false
      });
      cameraStream = stream;
      cameraTarget = target;
      const video = $(isHelmet ? '#helmet-camera-preview' : '#camera-preview');
      if (video) {
        video.srcObject = stream;
        try { await video.play(); } catch { /* autoplay may still be blocked; stream remains live */ }
      }
      setStatus(
        status,
        isHelmet
          ? 'Live front camera view is on. Nothing is recorded or uploaded. Helmet detection runs in the Android app.'
          : 'Live camera view is on. Nothing is recorded or uploaded. Person detection is not available in this browser.',
        'good'
      );
      advisory('Camera started on this device. Nothing was recorded.', isHelmet ? 'helmet-safety' : 'pedestrian-alert');
    } catch (error) {
      const name = error && error.name;
      const message = name === 'NotAllowedError' || name === 'SecurityError'
        ? 'Camera permission was denied. Allow camera access in site settings, then try again.'
        : name === 'NotFoundError' || name === 'DevicesNotFoundError'
          ? 'No camera was found on this device. Use the Android app for camera checks.'
          : 'The camera could not be started. Check browser permissions and try again.';
      setStatus(status, message, 'error');
    }
    renderCameraView('pedestrian');
    renderCameraView('helmet');
    renderDashboard();
  }

  function stopCamera() {
    if (!cameraStream) {
      renderCameraView('pedestrian');
      renderCameraView('helmet');
      renderDashboard();
      return;
    }
    const previousTarget = cameraTarget;
    cameraStream.getTracks().forEach((track) => track.stop());
    cameraStream = null;
    cameraTarget = null;
    ['#camera-preview', '#helmet-camera-preview'].forEach((selector) => {
      const video = $(selector);
      if (video) {
        try { video.pause(); } catch { /* ignore */ }
        video.srcObject = null;
      }
    });
    if (previousTarget === 'helmet') setStatus($('#helmet-camera-status'), 'Camera is off. No picture is saved.');
    else setStatus($('#camera-status'), 'Camera is off. No picture is saved.');
    renderCameraView('pedestrian');
    renderCameraView('helmet');
    renderDashboard();
  }

  const cameraStart = $('#camera-start');
  if (cameraStart) cameraStart.addEventListener('click', () => startCamera('pedestrian'));
  const cameraStop = $('#camera-stop');
  if (cameraStop) cameraStop.addEventListener('click', stopCamera);
  const helmetCameraStart = $('#helmet-camera-start');
  if (helmetCameraStart) helmetCameraStart.addEventListener('click', () => startCamera('helmet'));
  const helmetCameraStop = $('#helmet-camera-stop');
  if (helmetCameraStop) helmetCameraStop.addEventListener('click', stopCamera);
  window.addEventListener('pagehide', stopCamera);

  /* ---------- Crash Detection ---------- */
  function motionSupported() {
    return 'DeviceMotionEvent' in window;
  }

  function handleMotion(event) {
    if (!motionActive) return;
    const acceleration = event.accelerationIncludingGravity || event.acceleration;
    if (!acceleration) return;
    const x = Number(acceleration.x) || 0;
    const y = Number(acceleration.y) || 0;
    const z = Number(acceleration.z) || 0;
    const magnitude = Math.sqrt(x * x + y * y + z * z);
    if (!Number.isFinite(magnitude)) return;
    motionSamples += 1;
    const value = $('#motion-value');
    if (value) value.textContent = `${magnitude.toFixed(1)} m/s² · reading ${motionSamples}`;
    const title = $('#crash-state-title');
    if (title) title.textContent = 'Motion readings are live';
    const copy = $('#crash-state-copy');
    if (copy) copy.textContent = 'This is only a live device check. It does not detect a crash.';
    renderDashboard();
  }

  function renderCrash() {
    const stateTitle = $('#crash-state-title');
    const stateCopy = $('#crash-state-copy');
    const start = $('#motion-start');
    const stop = $('#motion-stop');
    const status = $('#crash-status');
    const supported = motionSupported();
    if (start) start.disabled = motionActive || !supported;
    if (stop) stop.disabled = !motionActive;
    if (stateTitle) {
      stateTitle.textContent = !supported
        ? 'Motion readings are not available'
        : motionActive
          ? (motionSamples ? 'Motion readings are live' : 'Waiting for motion readings')
          : 'Motion readings are off';
    }
    if (stateCopy) {
      stateCopy.textContent = !supported
        ? 'This browser or device does not share motion readings. Crash detection runs in the Android app.'
        : motionActive
          ? 'Live readings are shown only on this page. No crash is detected and nothing is sent.'
          : 'Start the check to see whether your device shares motion data with this browser.';
    }
    if (status && !supported && !motionActive) {
      setStatus(status, 'This device does not share motion readings with browsers. Use the Android app for crash monitoring.', 'error');
    }
    renderDashboard();
  }

  async function startMotionCheck() {
    const status = $('#crash-status');
    if (!motionSupported()) {
      setStatus(status, 'This device does not share motion readings with browsers. Use the Android app for crash monitoring.', 'error');
      renderCrash();
      return;
    }
    if (motionActive) return;
    try {
      if (typeof DeviceMotionEvent.requestPermission === 'function') {
        const permission = await DeviceMotionEvent.requestPermission();
        if (permission !== 'granted') {
          setStatus(status, 'Motion access was denied. Allow it in browser settings, then try again.', 'error');
          renderCrash();
          return;
        }
      }
    } catch {
      setStatus(status, 'Motion access was not granted. Use the Android app for crash monitoring.', 'error');
      renderCrash();
      return;
    }
    motionActive = true;
    motionSamples = 0;
    window.addEventListener('devicemotion', handleMotion);
    const value = $('#motion-value');
    if (value) value.textContent = 'Waiting for readings';
    setStatus(status, 'Motion check is running. This shows live readings only; it does not detect a crash.', 'warn');
    renderCrash();
  }

  function stopMotionCheck() {
    if (!motionActive) {
      renderCrash();
      return;
    }
    window.removeEventListener('devicemotion', handleMotion);
    motionActive = false;
    const value = $('#motion-value');
    if (value) value.textContent = 'Not checked';
    const title = $('#crash-state-title');
    if (title) title.textContent = 'Motion readings are off';
    const copy = $('#crash-state-copy');
    if (copy) copy.textContent = 'Start the check to see whether your device shares motion data with this browser.';
    setStatus($('#crash-status'), 'Motion check stopped. No crash detection is running.', 'warn');
    renderCrash();
  }

  const motionStart = $('#motion-start');
  if (motionStart) motionStart.addEventListener('click', startMotionCheck);
  const motionStop = $('#motion-stop');
  if (motionStop) motionStop.addEventListener('click', stopMotionCheck);
  const crashOpenSos = $('#crash-open-sos');
  if (crashOpenSos) crashOpenSos.addEventListener('click', () => navigate('emergency-sos'));

  /* ---------- Emergency SOS ---------- */
  function stopSosTimer() {
    if (sosTimer !== null) {
      window.clearInterval(sosTimer);
      sosTimer = null;
    }
  }

  function countdownRemaining() {
    return Math.max(0, state.sos.endsAt - Date.now());
  }

  function sosHeadline() {
    return {
      active: 'SOS countdown active',
      cancelled: 'Cancelled by rider',
      expired: 'Countdown expired',
      'sms-preview': 'Legacy SMS preview',
      'dialer-preview': 'Legacy dialer preview',
      'sms-handoff': 'SMS handoff requested',
      'dialer-handoff': 'Dialer handoff requested',
      idle: 'No active alert'
    }[state.sos.outcome] || 'No active alert';
  }

  function selectedSosContact() {
    return state.contacts.find((contact) => contact.id === state.sos.contactId)
      || state.contacts.find((contact) => contact.primary)
      || state.contacts[0]
      || null;
  }

  function buildSosMessage() {
    const contact = selectedSosContact();
    const contactLine = contact
      ? `Contact on file: ${contact.name} · ${contact.phone}`
      : 'Contact: none saved';
    const positionIsRecent = browserPosition
      && Number.isFinite(browserPosition.timestamp)
      && Date.now() - browserPosition.timestamp <= 60_000;
    const locationLine = positionIsRecent
      ? `My location: https://maps.google.com/?q=${browserPosition.latitude},${browserPosition.longitude}`
      : 'My location: unavailable';
    return `SOS - I need help. Please contact me or call emergency services.\n${contactLine}\n${locationLine}\nPrepared with ROADGUARD 360. Review before sending.`;
  }

  function finalizeSos(outcome, detail, allowIdle = false) {
    if (!state.sos.active && state.sos.outcome === 'idle' && !allowIdle) return;
    stopSosTimer();
    state.sos.active = false;
    state.sos.endsAt = 0;
    state.sos.outcome = OUTCOMES.includes(outcome) ? outcome : 'cancelled';
    state.sos.detail = text(detail, 200);
    const headline = sosHeadline();
    state.sosHistory.unshift({ id: uid('sh'), label: headline, detail, at: timeLabel() });
    state.sosHistory = state.sosHistory.slice(0, 20);
    addReport({
      category: 'sos',
      title: `SOS: ${headline}`,
      location: 'Browser handoff',
      detail,
      source: 'sos'
    });
    commit();
    renderSos();
    renderDashboard();
    renderReports();
    sosNotice(`${headline}. ${detail}`);
  }

  function startSos() {
    if (state.sos.active) return;
    stopSosTimer();
    state.sos = {
      active: true,
      endsAt: Date.now() + state.sos.durationMs,
      durationMs: state.sos.durationMs,
      outcome: 'active',
      detail: '',
      contactId: state.sos.contactId
    };
    commit();
    renderSos();
    requestSosLocation();
    sosTimer = window.setInterval(() => {
      if (!state.sos.active) { stopSosTimer(); return; }
      const remaining = countdownRemaining();
      const value = $('#countdown-value');
      const ring = $('#countdown-ring');
      if (value) value.textContent = String(Math.ceil(remaining / 1000));
      if (ring) ring.style.setProperty('--progress', `${clamp((remaining / state.sos.durationMs) * 100, 0, 100)}%`);
      if (remaining <= 0) finalizeSos('expired', 'Countdown expired. Nothing was sent or dialled.');
    }, 100);
    sosNotice('SOS countdown started. Use “I’m Safe” to cancel; no message or call happens automatically.');
  }

  let sosLocationState = 'not-requested';

  function requestSosLocation() {
    if (!navigator.geolocation) {
      sosLocationState = 'unsupported';
      renderSos();
      return;
    }
    sosLocationState = 'requesting';
    renderSos();
    try {
      navigator.geolocation.getCurrentPosition((position) => {
        if (!state.sos.active) return;
        const latitude = position.coords.latitude;
        const longitude = position.coords.longitude;
        if (!Number.isFinite(latitude) || !Number.isFinite(longitude)
          || !Number.isFinite(position.timestamp) || Date.now() - position.timestamp > 60_000) {
          sosLocationState = 'unavailable';
        } else {
          browserPosition = {
            latitude,
            longitude,
            timestamp: position.timestamp,
            accuracy: position.coords.accuracy
          };
          sosLocationState = 'available';
        }
        renderSos();
      }, (error) => {
        if (!state.sos.active) return;
        sosLocationState = error.code === error.PERMISSION_DENIED ? 'denied' : 'unavailable';
        renderSos();
      }, { enableHighAccuracy: true, maximumAge: 0, timeout: 10000 });
    } catch {
      sosLocationState = 'unavailable';
      if (state.sos.active) renderSos();
    }
  }

  function renderSos() {
    const headline = $('#sos-state');
    const status = $('#sos-status');
    const value = $('#countdown-value');
    const ring = $('#countdown-ring');
    const message = $('#sos-message');
    const start = $('#sos-start');
    const cancel = $('#sos-cancel');
    const duration = $('#sos-duration');
    const history = $('#sos-history');
    const clearHistory = $('#sos-history-clear');
    const contactReadiness = $('#sos-contact-readiness');
    const contactSelect = $('#sos-contact');
    const chosenContact = selectedSosContact();
    if (contactSelect) {
      contactSelect.replaceChildren();
      if (!state.contacts.length) {
        const empty = make('option', '', tr('No saved contacts'));
        empty.value = '';
        contactSelect.append(empty);
        contactSelect.disabled = true;
      } else {
        contactSelect.disabled = false;
        state.contacts.forEach((contact) => {
          const option = make('option', '', `${contact.name}${contact.primary ? ` (${tr('primary')})` : ''} · ${contact.phone}`);
          option.value = contact.id;
          contactSelect.append(option);
        });
        contactSelect.value = chosenContact ? chosenContact.id : state.contacts[0].id;
        if (state.sos.contactId !== contactSelect.value) {
          state.sos.contactId = contactSelect.value;
          commit();
        }
      }
    }
    if (contactReadiness) {
      contactReadiness.textContent = chosenContact
        ? tr('Saved contact: {name} ({phone}). Your phone or message app opens only after you confirm.', { name: chosenContact.name, phone: chosenContact.phone })
        : tr('No contacts saved. Add one in Emergency Contacts; the 112 call option remains available.');
      contactReadiness.className = `status-line${chosenContact ? '' : ' warn'}`;
    }
    const smsButton = $('#sos-sms');
    const callButton = $('#sos-call');
    if (smsButton) {
      smsButton.disabled = !chosenContact;
      smsButton.title = chosenContact ? '' : tr('Save an emergency contact first');
    }
    if (callButton) {
      callButton.disabled = !chosenContact;
      callButton.title = chosenContact ? '' : tr('Save an emergency contact first');
    }

    if (state.sos.active && countdownRemaining() <= 0) {
      finalizeSos('expired', 'Countdown expired. Nothing was sent or dialled.');
      return;
    }

    if (duration) duration.value = String(Math.round(state.sos.durationMs / 1000));
    if (headline) headline.textContent = tr(sosHeadline());
    if (start) start.disabled = state.sos.active;
    if (cancel) cancel.disabled = !state.sos.active;
    if (duration) duration.disabled = state.sos.active;

    if (state.sos.active) {
      const remaining = countdownRemaining();
      if (value) value.textContent = String(Math.ceil(remaining / 1000));
      if (ring) ring.style.setProperty('--progress', `${clamp((remaining / state.sos.durationMs) * 100, 0, 100)}%`);
      const locationStatus = tr({
        requesting: 'Requesting location for the message draft.',
        available: 'A recent location is included in the message draft.',
        denied: 'Location permission was denied; no location is included.',
        unsupported: 'Browser location is unavailable; no location is included.',
        unavailable: 'Current location is unavailable; no location is included.'
      }[sosLocationState] || 'Location has not been requested.');
      if (status) setStatus(status, 'Countdown running. {location} “I’m Safe” cancels it. Nothing is sent automatically.', 'warn', { location: locationStatus });
      if (message) message.textContent = buildSosMessage();
    } else {
      if (value) value.textContent = '--';
      if (ring) ring.style.setProperty('--progress', '100%');
      if (status) {
        if (state.sos.outcome === 'idle') setStatus(status, 'Press start to begin the countdown, or use a button below.');
        else if (state.sos.outcome === 'sms-handoff' || state.sos.outcome === 'dialer-handoff') {
          setStatus(status, '{detail} Complete the action in the other app.', 'good', { detail: tr(state.sos.detail || 'App open requested.') });
        } else setStatus(status, '{detail} Nothing was sent automatically.', 'good', { detail: tr(state.sos.detail || 'Countdown ended.') });
      }
      if (message) message.textContent = buildSosMessage();
    }

    if (history) {
      history.replaceChildren();
      if (!state.sosHistory.length) {
        history.append(make('div', 'empty-inline', tr('No SOS outcomes recorded in this browser yet.')));
      } else {
        state.sosHistory.slice(0, 8).forEach((item) => {
          const row = make('div', 'history-item');
          row.append(make('b', '', tr(item.label)), make('small', '', `${tr(item.detail)} · ${item.at}`));
          history.append(row);
        });
      }
    }
    if (clearHistory) clearHistory.disabled = state.sosHistory.length === 0;
    renderDashboard();
  }

  function setSosDuration(rawValue) {
    const seconds = Number(rawValue);
    if (!COUNTDOWN_SECONDS.includes(seconds) || state.sos.active) return;
    state.sos.durationMs = seconds * 1000;
    commit();
    renderSos();
    renderSettings();
  }

  const sosContactSelect = $('#sos-contact');
  if (sosContactSelect) {
    sosContactSelect.addEventListener('change', () => {
      state.sos.contactId = sosContactSelect.value;
      commit();
      renderSos();
      const contact = selectedSosContact();
      advisory(`SOS handoff contact set to ${contact ? contact.name : 'none'}.`, 'emergency-sos');
    });
  }
  const sosDuration = $('#sos-duration');
  if (sosDuration) sosDuration.addEventListener('change', () => setSosDuration(sosDuration.value));
  const sosStart = $('#sos-start');
  if (sosStart) sosStart.addEventListener('click', startSos);
  const sosCancel = $('#sos-cancel');
  if (sosCancel) {
    sosCancel.addEventListener('click', () => {
      if (!state.sos.active) return;
      finalizeSos('cancelled', 'Rider selected “I’m Safe”. The countdown was cancelled.');
    });
  }
  const sosReset = $('#sos-reset');
  if (sosReset) {
    sosReset.addEventListener('click', () => {
      stopSosTimer();
      state.sos = { active: false, endsAt: 0, durationMs: 15000, outcome: 'idle', detail: '', contactId: state.sos.contactId };
      commit();
      renderSos();
      toast('SOS state reset. Outcome history was kept.');
    });
  }
  function openExternalUri(uri) {
    try {
      const link = document.createElement('a');
      link.href = uri;
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
      link.style.display = 'none';
      document.body.appendChild(link);
      link.click();
      link.remove();
    } catch {
      try { window.location.assign(uri); } catch { /* browser may block external schemes */ }
    }
  }

  async function requestExternalHandoff({ kind, number, recipient }) {
    const isSms = kind === 'sms';
    const phoneNumber = digits(number);
    if (!phoneNumber) {
      toast('That contact has no usable phone number. Edit it before using handoff.', 'error');
      return;
    }
    const destination = recipient ? `${recipient.name} (${phoneNumber})` : phoneNumber;
    const accepted = await confirmDialog({
      title: isSms ? 'Open your SMS application?' : 'Open your phone dialer?',
      body: isSms
        ? 'Your messaging application will be asked to open addressed to {destination} with a prepared SOS message. Review it and press Send yourself. This website sends nothing.'
        : 'Your dialer will be asked to open with {destination}. Review the number and place the call yourself. This website places no call.',
      confirmLabel: isSms ? 'Open SMS app' : 'Open phone app',
      cancelLabel: 'Cancel',
      danger: true,
      params: { destination }
    });
    if (!accepted) return;

    const outcome = isSms ? 'sms-handoff' : 'dialer-handoff';
    const detail = isSms
      ? `SMS handoff requested for ${destination}. You must send the message yourself.`
      : `Dialer handoff requested for ${destination}. You must place the call yourself.`;
    finalizeSos(outcome, detail, true);
    const uri = isSms
      ? `sms:${phoneNumber}?body=${encodeURIComponent(buildSosMessage())}`
      : `tel:${phoneNumber}`;
    openExternalUri(uri);
  }

  const sosSms = $('#sos-sms');
  if (sosSms) {
    sosSms.addEventListener('click', async () => {
      const contact = selectedSosContact();
      if (!contact) {
        toast('Save an emergency contact before opening an SMS app.', 'error');
        return;
      }
      await requestExternalHandoff({ kind: 'sms', number: contact.phone, recipient: contact });
    });
  }
  const sosCall = $('#sos-call');
  if (sosCall) {
    sosCall.addEventListener('click', async () => {
      const contact = selectedSosContact();
      if (!contact) {
        toast('Save an emergency contact before opening a dialer.', 'error');
        return;
      }
      await requestExternalHandoff({ kind: 'call', number: contact.phone, recipient: contact });
    });
  }
  const sosCallEmergency = $('#sos-call-emergency');
  if (sosCallEmergency) {
    sosCallEmergency.addEventListener('click', async () => {
      await requestExternalHandoff({ kind: 'call', number: '112', recipient: { name: 'Emergency services', phone: '112' } });
    });
  }
  const sosHistoryClear = $('#sos-history-clear');
  if (sosHistoryClear) {
    sosHistoryClear.addEventListener('click', async () => {
      if (!state.sosHistory.length) return;
      const ok = await confirmDialog({
        title: 'Clear SOS outcome history?',
        body: 'Local SOS outcomes will be removed. This does not affect any Android data.',
        confirmLabel: 'Clear history'
      });
      if (!ok) return;
      state.sosHistory = [];
      state.reports = state.reports.filter((report) => report.source !== 'sos');
      commit();
      renderSos();
      renderReports();
      renderDashboard();
      toast('SOS outcome history cleared.');
    });
  }

  /* ---------- Emergency Contacts ---------- */
  function initials(name) {
    return name.trim().split(/\s+/).slice(0, 2).map((part) => part[0] || '').join('').toUpperCase() || 'FC';
  }

  function resetContactForm() {
    const form = $('#contact-form');
    if (form) form.reset();
    editingContactId = null;
    const submit = $('#contact-submit');
    if (submit) submit.textContent = tr('Save contact locally');
    const cancel = $('#contact-cancel-edit');
    if (cancel) cancel.hidden = true;
    const mode = $('#contact-form-mode');
    if (mode) mode.textContent = tr('Add contact');
    ['#contact-name-error', '#contact-phone-error'].forEach((selector) => {
      const node = $(selector);
      if (node) node.textContent = '';
    });
    ['#contact-name', '#contact-phone'].forEach((selector) => {
      const input = $(selector);
      if (input) input.removeAttribute('aria-invalid');
    });
    setStatus($('#contact-status'), 'Contact stays in this browser only. This page cannot call or message them.');
  }

  function renderContacts() {
    const list = $('#contact-list');
    const count = $('#contact-count');
    if (!list) return;
    list.replaceChildren();
    if (count) count.textContent = tr('{n} entries', { n: state.contacts.length });

    if (!state.contacts.length) {
      list.append(make('div', 'empty-state', tr('No contacts are saved in this browser.')));
      return;
    }

    state.contacts.forEach((contact) => {
      const row = make('div', `contact-item${contact.primary ? ' is-primary' : ''}`);
      row.append(make('span', 'contact-avatar', initials(contact.name)));
      const info = make('div', 'contact-info');
      const title = make('strong', '', contact.name);
      if (contact.primary) title.append(make('span', 'contact-badge', tr('Primary')));
      const detail = contact.relationship ? `${contact.phone} · ${contact.relationship}` : contact.phone;
      info.append(title, make('small', '', detail));

      const tools = make('div', 'contact-tools');
      const edit = make('button');
      edit.type = 'button';
      edit.innerHTML = `<svg aria-hidden="true"><use href="#i-edit"></use></svg>${tr('Edit')}`;
      edit.addEventListener('click', () => {
        editingContactId = contact.id;
        $('#contact-name').value = contact.name;
        $('#contact-phone').value = contact.phone;
        $('#contact-relationship').value = contact.relationship;
        $('#contact-primary').checked = contact.primary;
        $('#contact-submit').textContent = tr('Save changes');
        $('#contact-cancel-edit').hidden = false;
        $('#contact-form-mode').textContent = tr('Edit contact');
        setStatus($('#contact-status'), 'Editing {name}. Save or cancel.', '', { name: contact.name });
        $('#contact-name').focus();
      });

      const primary = make('button');
      primary.type = 'button';
      primary.innerHTML = `<svg aria-hidden="true"><use href="#i-check"></use></svg>${tr('Primary')}`;
      primary.disabled = contact.primary;
      primary.addEventListener('click', () => {
        state.contacts.forEach((item) => { item.primary = item.id === contact.id; });
        commit();
        renderAll();
        advisory('{name} is now the primary local contact.', 'emergency-contacts', { name: contact.name });
      });

      const remove = make('button');
      remove.type = 'button';
      remove.innerHTML = `<svg aria-hidden="true"><use href="#i-trash"></use></svg>${tr('Delete')}`;
      remove.addEventListener('click', async () => {
        const ok = await confirmDialog({
          title: 'Delete local contact?',
          body: '{name} will be removed from this browser only.',
          confirmLabel: 'Delete contact',
          params: { name: contact.name }
        });
        if (!ok) return;
        const wasPrimary = contact.primary;
        state.contacts = state.contacts.filter((item) => item.id !== contact.id);
        if (wasPrimary && state.contacts.length) state.contacts[0].primary = true;
        if (editingContactId === contact.id) resetContactForm();
        commit();
        renderAll();
        advisory(`${contact.name} deleted from this browser.`, 'emergency-contacts');
      });

      tools.append(edit, primary, remove);
      row.append(info, tools);
      list.append(row);
    });
    renderDashboard();
  }

  const contactForm = $('#contact-form');
  if (contactForm) {
    contactForm.addEventListener('submit', (event) => {
      event.preventDefault();
      const nameInput = $('#contact-name');
      const phoneInput = $('#contact-phone');
      const relationshipInput = $('#contact-relationship');
      const primaryInput = $('#contact-primary');
      const name = nameInput.value.trim();
      const rawPhone = phoneInput.value.trim();
      const normalized = digits(rawPhone);
      const relationship = relationshipInput.value.trim();
      let valid = true;

      if (name.length < 2) {
        setFieldError(nameInput, $('#contact-name-error'), 'Enter a contact name with at least 2 characters.');
        valid = false;
      } else setFieldError(nameInput, $('#contact-name-error'), '');

      const plusCount = (rawPhone.match(/\+/g) || []).length;
      if (!/^\+?[0-9\s().-]+$/.test(rawPhone) || normalized.length < 10 || normalized.length > 15 || plusCount > 1) {
        setFieldError(phoneInput, $('#contact-phone-error'), 'Enter a 10–15 digit phone number. +, spaces, dashes and brackets are allowed.');
        valid = false;
      } else if (state.contacts.some((contact) => contact.id !== editingContactId && digits(contact.phone) === normalized)) {
        setFieldError(phoneInput, $('#contact-phone-error'), 'That phone number is already saved.');
        valid = false;
      } else setFieldError(phoneInput, $('#contact-phone-error'), '');

      if (!valid) {
        setStatus($('#contact-status'), 'Please fix the highlighted fields. No contact was saved.', 'error');
        toast('Contact validation failed. Check the highlighted fields.', 'error');
        return;
      }

      if (editingContactId) {
        const contact = state.contacts.find((item) => item.id === editingContactId);
        if (contact) {
          contact.name = name;
          contact.phone = rawPhone;
          contact.relationship = relationship;
          contact.primary = primaryInput.checked;
        }
        if (primaryInput.checked) state.contacts.forEach((item) => { item.primary = item.id === editingContactId; });
        setStatus($('#contact-status'), `${name} updated in this browser.`, 'good');
        advisory(`Local contact ${name} updated.`, 'emergency-contacts');
      } else {
        if (primaryInput.checked) state.contacts.forEach((item) => { item.primary = false; });
        state.contacts.push({ id: uid('ct'), name, phone: rawPhone, relationship, primary: primaryInput.checked || state.contacts.length === 0 });
        setStatus($('#contact-status'), `${name} saved in this browser.`, 'good');
        advisory(`Local contact ${name} saved.`, 'emergency-contacts');
      }

      commit();
      resetContactForm();
      renderAll();
    });
  }
  const contactCancelEdit = $('#contact-cancel-edit');
  if (contactCancelEdit) contactCancelEdit.addEventListener('click', () => {
    resetContactForm();
    renderContacts();
    toast('Edit cancelled.');
  });
  const contactClear = $('#contact-clear');
  if (contactClear) {
    contactClear.addEventListener('click', async () => {
      if (!state.contacts.length) { toast('There are no saved contacts to clear.', 'info'); return; }
      const ok = await confirmDialog({
        title: 'Clear all local contacts?',
        body: 'All contacts saved in this browser profile will be deleted.',
        confirmLabel: 'Clear contacts'
      });
      if (!ok) return;
      state.contacts = [];
      resetContactForm();
      commit();
      renderAll();
      advisory('All local contacts cleared.', 'emergency-contacts');
    });
  }

  /* ---------- Emergency Relay ---------- */
  function renderRelay() {
    const stage = $('#relay-stage');
    if (stage) stage.textContent = tr('No Bluetooth action is available on this website. Use the Android app for nearby Bluetooth relay; delivery depends on nearby phones.');
  }

  /* ---------- Reports ---------- */
  function renderReports() {
    const list = $('#report-list');
    const detail = $('#report-detail');
    const count = $('#report-count');
    if (!list || !detail) return;

    const visible = getVisibleReports();
    const total = $('#report-total');
    const hazards = $('#report-hazards');
    const sos = $('#report-sos');
    const speed = $('#report-speed');
    if (total) total.textContent = String(state.reports.length);
    if (hazards) hazards.textContent = String(state.reports.filter((report) => CATEGORIES.includes(report.category)).length);
    if (sos) sos.textContent = String(state.reports.filter((report) => report.category === 'sos').length);
    if (speed) speed.textContent = String(state.reports.filter((report) => report.category === 'speed-warning').length);

    if (!visible.some((report) => report.id === selectedReportId)) {
      selectedReportId = visible.length ? visible[0].id : null;
    }
    if (count) count.textContent = tr('{shown} of {total} records', { shown: visible.length, total: state.reports.length });
    list.replaceChildren();

    if (!visible.length) {
      list.append(make('div', 'empty-state', tr(state.reports.length
        ? 'No local records match these filters.'
        : 'No reports have been saved in this browser yet.')));
    } else {
      visible.forEach((report) => {
        const row = make('button', `report-row${report.id === selectedReportId ? ' is-selected' : ''}`);
        row.type = 'button';
        row.dataset.reportId = report.id;
        const body = make('div');
        const recorded = new Date(report.createdAt);
        const when = Number.isFinite(recorded.getTime()) ? recorded.toLocaleString() : tr('Time unavailable');
        body.append(make('b', '', report.source === 'sos' ? report.title : tr(report.title)), make('small', '', `${report.location || tr('Location not specified')} · ${when}`));
        const status = reportStatus(report);
        row.append(body, make('span', 'report-cat', tr(categoryLabelFor(report.category))), make('span', 'report-state', status));
        list.append(row);
      });
    }

    detail.replaceChildren();
    const selected = state.reports.find((report) => report.id === selectedReportId);
    if (!selected) {
      detail.append(make('div', 'empty-state', 'Select a local report to view its details.'));
      return;
    }
    const grid = make('div', 'detail-value');
    const recorded = new Date(selected.createdAt);
    const recordedLabel = Number.isFinite(recorded.getTime()) ? recorded.toLocaleString() : 'Time unavailable';
    [['Category', selected.category], ['Status', reportStatus(selected)], ['Location', selected.location || 'Not specified'], ['Recorded', recordedLabel], ['Source', selected.source === 'sos' ? 'SOS handoff' : 'Browser record']].forEach(([key, value]) => {
      const row = make('div');
      row.append(make('span', '', key), make('b', '', value));
      grid.append(row);
    });
    grid.append(make('p', '', selected.detail));
    detail.append(grid);
  }

  function reportStatus(report) {
    return tr(report.source === 'sos' ? 'Saved here · no automatic action' : 'Saved here · not checked');
  }

  function getVisibleReports() {
    const needle = reportSearchTerm.trim().toLowerCase();
    const from = reportFrom ? new Date(`${reportFrom}T00:00:00`).getTime() : -Infinity;
    const to = reportTo ? new Date(`${reportTo}T23:59:59.999`).getTime() : Infinity;
    return state.reports.filter((report) => {
      const categoryMatch = reportCategory === 'all' || report.category === reportCategory;
      const textMatch = !needle || `${report.title} ${report.location} ${report.detail}`.toLowerCase().includes(needle);
      const recordedAt = Date.parse(report.createdAt);
      const dateMatch = Number.isFinite(recordedAt) && recordedAt >= from && recordedAt <= to;
      return categoryMatch && textMatch && dateMatch;
    });
  }

  const reportList = $('#report-list');
  if (reportList) {
    reportList.addEventListener('click', (event) => {
      const target = event.target.closest('[data-report-id]');
      if (!target) return;
      selectedReportId = target.dataset.reportId;
      renderReports();
    });
  }
  const reportSearchInput = $('#report-search');
  if (reportSearchInput) reportSearchInput.addEventListener('input', () => { reportSearchTerm = reportSearchInput.value; renderReports(); });
  const reportCategorySelect = $('#report-category');
  if (reportCategorySelect) reportCategorySelect.addEventListener('change', () => { reportCategory = reportCategorySelect.value; renderReports(); });
  const reportDateFrom = $('#report-date-from');
  if (reportDateFrom) reportDateFrom.addEventListener('change', () => { reportFrom = reportDateFrom.value; renderReports(); });
  const reportDateTo = $('#report-date-to');
  if (reportDateTo) reportDateTo.addEventListener('change', () => { reportTo = reportDateTo.value; renderReports(); });
  const reportDateClear = $('#report-date-clear');
  if (reportDateClear) reportDateClear.addEventListener('click', () => {
    reportFrom = '';
    reportTo = '';
    if (reportDateFrom) reportDateFrom.value = '';
    if (reportDateTo) reportDateTo.value = '';
    renderReports();
  });

  const reportExport = $('#report-export');
  if (reportExport) {
    reportExport.addEventListener('click', () => {
      const exported = getVisibleReports();
      const payload = JSON.stringify({
        label: 'ROADGUARD 360 local browser reports',
        exportedAt: new Date().toISOString(),
        count: exported.length,
        reports: exported
      }, null, 2);
      try {
        const url = URL.createObjectURL(new Blob([payload], { type: 'application/json' }));
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = 'roadguard360-local-reports.json';
        document.body.append(anchor);
        anchor.click();
        anchor.remove();
        window.setTimeout(() => URL.revokeObjectURL(url), 1500);
        advisory(`Exported ${exported.length} local report record${exported.length === 1 ? '' : 's'} to a JSON file.`, 'reports');
      } catch {
        toast('Download is unavailable in this browser. No file was created.', 'error');
      }
    });
  }
  const reportClear = $('#report-clear');
  if (reportClear) {
    reportClear.addEventListener('click', async () => {
      if (!state.reports.length) { toast('There are no local reports to clear.', 'info'); return; }
      const ok = await confirmDialog({
        title: 'Clear all local reports?',
        body: 'All report records stored in this browser will be removed. The export you downloaded, if any, is unaffected.',
        confirmLabel: 'Clear reports'
      });
      if (!ok) return;
      state.reports = [];
      selectedReportId = null;
      commit();
      renderAll();
      advisory('All local reports cleared.', 'reports');
    });
  }
  const reportNew = $('#report-new');
  if (reportNew) reportNew.addEventListener('click', () => navigate('road-hazards'));

  /* ---------- Settings ---------- */
  function languageLabel(code) {
    const item = I18n.languages.find((language) => language.code === code);
    return item ? item.label : 'English';
  }

  function syncLanguageUI() {
    const input = $('#language-search');
    const current = I18n.current();
    if (input && document.activeElement !== input) input.value = languageLabel(current);
    $$('#language-list [data-language]').forEach((button) => {
      button.setAttribute('aria-selected', String(button.dataset.language === current));
    });
  }

  function filterLanguageOptions(term) {
    const needle = term.trim().toLowerCase();
    let shown = 0;
    $$('#language-list [data-language]').forEach((button) => {
      const code = button.dataset.language;
      const label = button.textContent.trim();
      const aliases = LANGUAGE_SEARCH_TERMS[code] || [code];
      const match = !needle
        || label.toLowerCase().includes(needle)
        || aliases.some((alias) => alias.includes(needle));
      button.hidden = !match;
      if (match) shown += 1;
    });
    const error = $('#language-error');
    if (error) error.textContent = shown ? '' : tr('No matching language');
    return shown;
  }

  function openLanguageList() {
    const list = $('#language-list');
    const input = $('#language-search');
    if (!list || !input) return;
    filterLanguageOptions(input.value === languageLabel(I18n.current()) ? '' : input.value);
    list.hidden = false;
    input.setAttribute('aria-expanded', 'true');
  }

  function closeLanguageList() {
    const list = $('#language-list');
    const input = $('#language-search');
    if (list) list.hidden = true;
    if (input) input.setAttribute('aria-expanded', 'false');
  }

  function renderSettings() {
    const advisories = $('#notify-advisories');
    const sos = $('#notify-sos');
    if (advisories) advisories.setAttribute('aria-checked', String(state.notifyAdvisories));
    if (sos) sos.setAttribute('aria-checked', String(state.notifySos));
    syncLanguageUI();
    renderModeUI();
  }

  const notifyAdvisories = $('#notify-advisories');
  if (notifyAdvisories) {
    notifyAdvisories.addEventListener('click', () => {
      state.notifyAdvisories = !state.notifyAdvisories;
      commit();
      renderSettings();
      toast(state.notifyAdvisories ? 'Action messages turned on.' : 'Action messages turned off.');
    });
  }
  const notifySos = $('#notify-sos');
  if (notifySos) {
    notifySos.addEventListener('click', () => {
      state.notifySos = !state.notifySos;
      commit();
      renderSettings();
      toast(state.notifySos ? 'SOS updates turned on.' : 'SOS updates turned off.');
    });
  }

  const languageSearch = $('#language-search');
  if (languageSearch) {
    languageSearch.addEventListener('focus', openLanguageList);
    languageSearch.addEventListener('click', openLanguageList);
    languageSearch.addEventListener('input', () => {
      filterLanguageOptions(languageSearch.value);
      const list = $('#language-list');
      if (list) list.hidden = false;
      languageSearch.setAttribute('aria-expanded', 'true');
    });
    languageSearch.addEventListener('keydown', (event) => {
      const options = $$('#language-list [data-language]').filter((button) => !button.hidden);
      if (event.key === 'Escape') {
        closeLanguageList();
        return;
      }
      if (event.key === 'Enter' && options.length) {
        event.preventDefault();
        options[0].click();
        return;
      }
      if (event.key === 'ArrowDown' && options.length) {
        event.preventDefault();
        options[0].focus();
      }
    });
  }
  $$('#language-list [data-language]').forEach((option) => {
    option.addEventListener('click', () => {
      I18n.set(option.dataset.language);
      languageSearch.value = option.textContent.trim();
      closeLanguageList();
      renderSettings();
      toast('Language saved.');
    });
  });
  document.addEventListener('click', (event) => {
    if (!event.target.closest('#language-combo')) closeLanguageList();
  });
  let lastLanguageEventStamp = 0;
  function refreshSavedMessages() {
    $$('.status-line').forEach((node) => {
      const entry = statusSources.get(node);
      if (entry) node.textContent = tr(entry.source, entry.params);
    });
    $$('.field-error').forEach((node) => {
      const entry = errorSources.get(node);
      if (entry) node.textContent = tr(entry.source, entry.params);
    });
  }

  function handleLanguageChange() {
    const stamp = Date.now();
    if (stamp - lastLanguageEventStamp < 50) return;
    lastLanguageEventStamp = stamp;
    syncLanguageUI();
    renderAll();
    refreshSavedMessages();
    if (I18n.apply) I18n.apply(document);
  }
  window.addEventListener('rg:languagechange', handleLanguageChange);
  document.addEventListener('rg:languagechange', handleLanguageChange);

  if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('sw.js').catch(() => { /* offline cache stays optional */ });
    });
  }
  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    deferredInstallPrompt = event;
    const button = $('#install-app');
    if (button) button.hidden = false;
  });
  window.addEventListener('appinstalled', () => {
    deferredInstallPrompt = null;
    toast('App installed on this device.');
  });
  const installApp = $('#install-app');
  if (installApp) {
    installApp.addEventListener('click', async () => {
      if (deferredInstallPrompt) {
        deferredInstallPrompt.prompt();
        try { await deferredInstallPrompt.userChoice; } catch { /* user dismissed */ }
        deferredInstallPrompt = null;
        installApp.hidden = true;
        return;
      }
      await infoDialog({
        title: 'How to install this app',
        body: 'Open your browser menu and choose Install app or Add to Home screen. It then opens like other apps and works offline after the first load.',
        confirmLabel: 'Close'
      });
    });
  }

  /* ---------- Initial render ---------- */
  function renderAll() {
    const pageTitle = $('#current-page-title');
    if (pageTitle) pageTitle.textContent = tr(TITLES[currentRoute] || 'Home');
    renderModeUI();
    renderProfile();
    renderDashboard();
    renderSpeed();
    renderHazards();
    renderPedestrian();
    renderHelmet();
    renderCrash();
    renderSos();
    renderContacts();
    renderRelay();
    renderReports();
    renderSettings();
    renderNotifications();
  }

  const initial = hashTarget();
  const initialHash = initial.shell === 'landing' ? '#/landing' : '#/app';
  if (window.location.hash !== initialHash) {
    try { window.history.replaceState(null, '', initialHash); } catch { /* keep current URL */ }
  }
  document.documentElement.dataset.theme = state.theme;
  renderAll();
  navigate(initial.shell === 'landing' ? 'landing' : (initial.feature || 'dashboard'), false);
  if (I18n.apply) I18n.apply(document);
  if (state.sos.active) {
    if (countdownRemaining() > 0) {
      sosTimer = window.setInterval(() => {
        if (!state.sos.active) { stopSosTimer(); return; }
        const remaining = countdownRemaining();
        const value = $('#countdown-value');
        const ring = $('#countdown-ring');
        if (value) value.textContent = String(Math.ceil(remaining / 1000));
        if (ring) ring.style.setProperty('--progress', `${clamp((remaining / state.sos.durationMs) * 100, 0, 100)}%`);
        if (remaining <= 0) finalizeSos('expired', 'Countdown expired. Nothing was sent or dialled.');
      }, 100);
    } else {
      finalizeSos('expired', 'Countdown expired. Nothing was sent or dialled.');
    }
  }
})();
