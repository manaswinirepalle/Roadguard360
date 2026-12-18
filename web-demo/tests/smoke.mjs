/* Real-browser smoke tests for the ROADGUARD 360 web app.
 * Launches a local static server and headless Chrome, then drives the page over
 * the Chrome DevTools Protocol. No test framework or npm dependency required.
 */
import { spawn } from 'node:child_process';
import { mkdtemp, rm } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { setTimeout as delay } from 'node:timers/promises';

const PROJECT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const CHROME = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const PORT = 4199;
const CDP_PORT = 9225;
const BASE = `http://127.0.0.1:${PORT}`;

const results = [];
const pageErrors = [];
let failures = 0;
function check(name, condition, detail = '') {
  const ok = Boolean(condition);
  if (!ok) failures++;
  results.push(`${ok ? 'PASSED' : 'FAILED'}  ${name}${detail ? ` — ${detail}` : ''}`);
}

async function waitFor(fn, label, tries = 100, interval = 100) {
  for (let i = 0; i < tries; i++) {
    try {
      const value = await fn();
      if (value) return value;
    } catch { /* retry */ }
    await delay(interval);
  }
  throw new Error(`Timed out waiting for ${label}`);
}

const profileDir = await mkdtemp(path.join(os.tmpdir(), 'rg360-chrome-'));
const server = spawn(process.execPath, ['serve.mjs'], {
  cwd: PROJECT,
  env: { ...process.env, PORT: String(PORT) },
  stdio: 'ignore'
});
const chrome = spawn(CHROME, [
  '--headless=new',
  '--disable-gpu',
  '--no-first-run',
  '--no-default-browser-check',
  '--disable-extensions',
  '--disable-background-networking',
  '--use-fake-ui-for-media-stream',
  '--use-fake-device-for-media-stream',
  `--remote-debugging-port=${CDP_PORT}`,
  `--user-data-dir=${profileDir}`,
  'about:blank'
], { stdio: 'ignore' });

let socket;
try {
  await waitFor(async () => (await fetch(`${BASE}/`)).ok, 'static server');
  const target = await waitFor(async () => {
    const list = await (await fetch(`http://127.0.0.1:${CDP_PORT}/json/list`)).json();
    return list.find((item) => item.type === 'page');
  }, 'Chrome page target');

  socket = new WebSocket(target.webSocketDebuggerUrl);
  await new Promise((resolve, reject) => {
    socket.addEventListener('open', resolve, { once: true });
    socket.addEventListener('error', reject, { once: true });
  });

  let nextId = 1;
  const pending = new Map();
  socket.addEventListener('message', (event) => {
    const message = JSON.parse(event.data);
    if (message.method === 'Runtime.exceptionThrown') {
      pageErrors.push(message.params?.exceptionDetails?.text || 'Runtime exception');
    }
    if (message.id && pending.has(message.id)) {
      const { resolve, reject } = pending.get(message.id);
      pending.delete(message.id);
      if (message.error) reject(new Error(message.error.message));
      else resolve(message.result);
    }
  });
  const send = (method, params = {}) => new Promise((resolve, reject) => {
    const id = nextId++;
    pending.set(id, { resolve, reject });
    socket.send(JSON.stringify({ id, method, params }));
  });
  const evaluate = async (expression) => {
    const result = await send('Runtime.evaluate', {
      expression,
      returnByValue: true,
      awaitPromise: true
    });
    if (result.exceptionDetails) {
      throw new Error(result.exceptionDetails.text + ' :: ' + (result.exceptionDetails.exception?.description || ''));
    }
    return result.result.value;
  };
  const tr = (source) => evaluate(`RGI18n.t(${JSON.stringify(source)})`);
  const setViewport = (width, height) => send('Emulation.setDeviceMetricsOverride', {
    width, height, deviceScaleFactor: 1, mobile: false
  });
  let lastUrl = '';
  const ready = async () => {
    await waitFor(() => evaluate("document.readyState === 'complete'"), 'document load');
    await delay(300);
  };
  const goto = async (hash) => {
    const url = hash ? `${BASE}/#/${hash}` : `${BASE}/`;
    if (url !== lastUrl) {
      await send('Page.navigate', { url });
      lastUrl = url;
    }
    await ready();
  };
  const reload = async ({ ignoreCache = false } = {}) => {
    await send('Page.reload', { ignoreCache });
    lastUrl = '';
    await ready();
  };
  const click = (selector) => evaluate(`(() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el) return false; el.click(); return true; })()`);
  const visible = (selector) => evaluate(`(() => { const el = document.querySelector(${JSON.stringify(selector)}); return !!el && !el.hidden; })()`);
  const text = (selector) => evaluate(`(document.querySelector(${JSON.stringify(selector)})?.textContent || '')`);
  const hash = () => evaluate('location.hash');
  const setInput = (selector, value) => evaluate(`(() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el) return false; el.value = ${JSON.stringify(value)}; return true; })()`);
  const submit = (selector) => evaluate(`(() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el) return false; el.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })); return true; })()`);
  const feature = (name) => click(`.side-nav [data-route-link="${name}"]`);
  const panelVisible = (name) => visible(`[data-route-panel="${name}"]`);
  const rowAction = (rowText, buttonText) => evaluate(`(() => {
    const rows = Array.from(document.querySelectorAll('.contact-item'));
    const row = rows.find((item) => item.textContent.includes(${JSON.stringify(rowText)}));
    if (!row) return false;
    const button = Array.from(row.querySelectorAll('button')).find((item) => item.textContent.includes(${JSON.stringify(buttonText)}));
    if (!button) return false;
    button.click(); return true;
  })()`);
  const selectOption = (selector, optionText) => evaluate(`(() => {
    const select = document.querySelector(${JSON.stringify(selector)});
    if (!select) return false;
    const option = Array.from(select.options).find((item) => item.textContent.includes(${JSON.stringify(optionText)}));
    if (!option) return false;
    select.value = option.value;
    select.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  })()`);
  const setOffline = (offline) => send('Network.emulateNetworkConditions', {
    offline,
    latency: 0,
    downloadThroughput: 0,
    uploadThroughput: 0
  });
  const chooseLanguage = async (code, label) => {
    await feature('settings');
    await evaluate(`(() => { const input = document.querySelector('#language-search'); input.focus(); input.value = ${JSON.stringify(label)}; input.dispatchEvent(new Event('input', { bubbles: true })); return true; })()`);
    await evaluate(`(() => { const option = document.querySelector('#language-list [data-language="${code}"]'); if (!option) return false; option.click(); return true; })()`);
    await waitFor(() => evaluate(`document.documentElement.lang === ${JSON.stringify(code)}`), `${code} language applied`);
  };

  await send('Page.enable');
  await send('Runtime.enable');
  try {
    await send('Browser.grantPermissions', {
      origin: BASE,
      permissions: ['camera', 'geolocation']
    });
  } catch { /* browser may not expose permission overrides; app still degrades honestly */ }

  // 1. Landing is the single entry page and fits a normal laptop screen.
  await goto('');
  check('default hash is landing', await hash() === '#/landing');
  check('landing panel visible', await panelVisible('landing'));
  check('app chrome hidden on landing', await evaluate("getComputedStyle(document.querySelector('.sidebar')).display === 'none'"));
  const headline = await text('#landing-title');
  check('hero headline', headline.includes('Every Ride.') && headline.includes('Safer.'), headline);
  const getStartedCount = await evaluate("Array.from(document.querySelectorAll('.landing [data-route-button=\"dashboard\"]')).filter(b => b.textContent.includes(RGI18n.t('Get Started'))).length");
  check('landing has clear Get Started button', getStartedCount >= 2, `count=${getStartedCount}`);
  const uiText = await evaluate('document.body.innerText');
  check('no demo wording in user interface', !/\bdemo\b/i.test(uiText) && !/demonstrat/i.test(uiText));
  check('no technical labels', !/NETWORK FLAG|Nav Slate|dashboard palette/i.test(uiText));
  for (const [width, height] of [[1366, 768], [1440, 900]]) {
    await setViewport(width, height);
    await delay(150);
    const metrics = await evaluate(`({ scroll: document.documentElement.scrollHeight, inner: window.innerHeight })`);
    check(`landing fits one screen at ${width}x${height}`, metrics.scroll <= metrics.inner + 2, `scroll=${metrics.scroll} inner=${metrics.inner}`);
  }

  // 2. PWA metadata, service worker control and install prompt wiring.
  const pwa = await evaluate(`({
    manifest: !!document.querySelector('link[rel="manifest"][href="manifest.webmanifest"]'),
    touchIcon: !!document.querySelector('link[rel="apple-touch-icon"][href="icon-192.png"]'),
    swSupported: 'serviceWorker' in navigator
  })`);
  check('PWA manifest linked', pwa.manifest);
  check('PWA touch icon linked', pwa.touchIcon);
  check('service worker supported', pwa.swSupported);
  if (pwa.swSupported) {
    await waitFor(() => evaluate("!!navigator.serviceWorker.controller"), 'service worker control');
    check('service worker controls the page', await evaluate("!!navigator.serviceWorker.controller"));
    const registration = await evaluate(`navigator.serviceWorker.getRegistration().then(r => !!r && !!r.active)`);
    check('service worker registration active', registration);
  }
  const manifest = await (await fetch(`${BASE}/manifest.webmanifest`)).json();
  check('manifest is installable', manifest.name === 'ROADGUARD 360' && manifest.display === 'standalone' && manifest.icons.length === 2);
  check('manifest icon sizes present', manifest.icons.some((icon) => icon.sizes === '192x192') && manifest.icons.some((icon) => icon.sizes === '512x512'));
  const installHook = await evaluate(`(() => {
    window.__rgPrompted = false;
    const event = new Event('beforeinstallprompt', { cancelable: true });
    event.prompt = () => { window.__rgPrompted = true; return Promise.resolve(); };
    event.userChoice = Promise.resolve({ outcome: 'accepted' });
    window.dispatchEvent(event);
    return !document.querySelector('#install-app').hidden;
  })()`);
  check('install button appears when browser offers install', installHook);
  check('install button calls browser install prompt', await click('#install-app') && await evaluate('window.__rgPrompted === true'));

  // 3. Explore Features is compact and returns to the highlights.
  await setViewport(1440, 900);
  check('click Explore Features', await click('#explore-features'));
  check('feature matrix shown', await visible('#landing-explore') && !(await visible('#landing-highlights')));
  const matrix = await text('#landing-explore');
  check('browser/Android split is truthful', matrix.includes(await tr('IN YOUR BROWSER')) && matrix.includes(await tr('ANDROID APP ONLY')), matrix.slice(0, 120));
  check('explore panel stays single-screen', await evaluate("document.documentElement.scrollHeight <= window.innerHeight + 2"));
  check('click Back from explore', await click('#explore-back'));
  check('highlights restored', await visible('#landing-highlights') && !(await visible('#landing-explore')));

  // 4. Get Started opens the real dashboard in the single app shell.
  check('click Get Started', await click('.landing .landing-cta-row [data-route-button="dashboard"]'));
  await delay(200);
  check('dashboard visible', await panelVisible('dashboard'));
  check('landing hidden after start', !(await panelVisible('landing')));
  check('app chrome restored', await evaluate("getComputedStyle(document.querySelector('.sidebar')).display !== 'none'"));
  check('app URL is a single hash', await hash() === '#/app', await hash());
  check('online status label is plain', (await text('#mode-chip-text')).trim() === await tr('Online'), await text('#mode-chip-text'));

  // 5. All features live in one interface; sidebar switches the main area only.
  const routes = await evaluate("Array.from(document.querySelectorAll('.side-nav [data-route-link]')).map(a => a.dataset.routeLink)");
  check('sidebar has 12 feature switches', routes.length === 12, `count=${routes.length}`);
  for (const route of routes) {
    check(`switch to ${route}`, await feature(route));
    await delay(80);
    const state = await evaluate(`({
      visible: Array.from(document.querySelectorAll('[data-route-panel]')).filter(p => !p.hidden).map(p => p.dataset.routePanel),
      hash: location.hash
    })`);
    check(`${route} shown in main area`, state.visible.length === 1 && state.visible[0] === route, JSON.stringify(state.visible));
    check(`${route} has no separate URL`, state.hash === '#/app', state.hash);
  }
  check('no per-feature hash links remain', await evaluate("document.querySelectorAll('a[href^=\"#/\"]').length === 0"));

  // 6. Settings is reduced to three simple choices.
  await feature('settings');
  const settings = await evaluate(`(() => {
    const panel = document.querySelector('[data-route-panel="settings"]');
    return {
      cards: panel.querySelectorAll('.settings-grid > .panel').length,
      text: panel.textContent,
      selectors: Array.from(panel.querySelectorAll('select,input[type="range"],input[type="text"],button[data-theme]')).map(node => node.id || node.dataset.theme)
    };
  })()`);
  check('settings has exactly three cards', settings.cards === 3, `cards=${settings.cards}`);
  check('settings shows only language and popups', ['Language', 'Notifications', 'Status pop-ups'].every((label) => settings.text.includes(label)), settings.text.slice(0, 180));
  check('settings has no technical options', !/Appearance|Network and synchronization|Local data|Countdown duration/i.test(settings.text));
  check('settings has only the search field', settings.selectors.length === 1 && settings.selectors[0] === 'language-search', JSON.stringify(settings.selectors));
  const languageNames = await evaluate("Array.from(document.querySelectorAll('#language-list [data-language]')).map(o => o.dataset.language)");
  check('exactly four languages offered', JSON.stringify(languageNames) === JSON.stringify(['en', 'te', 'hi', 'ta']), JSON.stringify(languageNames));

  // Searchable dropdown matches English name as well as native label.
  await evaluate(`(() => { const input = document.querySelector('#language-search'); input.focus(); input.value = 'hindi'; input.dispatchEvent(new Event('input', { bubbles: true })); return true; })()`);
  const filteredHindi = await evaluate("Array.from(document.querySelectorAll('#language-list [data-language]')).filter(o => !o.hidden).map(o => o.dataset.language)");
  check('language search matches English name', JSON.stringify(filteredHindi) === JSON.stringify(['hi']), JSON.stringify(filteredHindi));
  await evaluate(`(() => { const input = document.querySelector('#language-search'); input.value = 'English'; input.blur(); document.body.click(); return true; })()`);

  // 6b. Local rider profile saves and persists across reload.
  await click('#profile-button');
  await setInput('#profile-name-input', 'Kiran Rider');
  await setInput('#profile-vehicle-input', 'Commuter Bike');
  check('save local profile', await submit('#profile-form'));
  await delay(120);
  check('profile label updates', (await text('#profile-label')).includes('Kiran Rider'));
  await reload();
  check('profile persists across reload', (await text('#profile-label')).includes('Kiran Rider'));

  // 7. Contacts: real add, edit, persistence and delete.
  await feature('emergency-contacts');
  await setInput('#contact-name', 'Ana Rider');
  await setInput('#contact-phone', '+1 555 010 1001');
  check('add first contact', await submit('#contact-form'));
  await delay(150);
  check('first contact displayed', (await text('#contact-list')).includes('Ana Rider'));
  check('first contact saved', await evaluate("localStorage.getItem('roadguard360.webapp.v3').includes('Ana Rider')"));

  await setInput('#contact-name', 'Ben Rider');
  await setInput('#contact-phone', '+1 555 010 1002');
  await evaluate("document.querySelector('#contact-primary').checked = true");
  check('add second contact', await submit('#contact-form'));
  await delay(150);
  const contactList = await text('#contact-list');
  check('second contact displayed', contactList.includes('Ben Rider') && contactList.includes('Ana Rider'));
  check('contact count is two', (await text('#contact-count')).includes('2 entries'), await text('#contact-count'));

  check('open edit for Ana Rider', await rowAction('Ana Rider', 'Edit'));
  check('edit name field populated', await evaluate("document.querySelector('#contact-name').value === 'Ana Rider'"));
  await setInput('#contact-name', 'Ana Updated');
  await setInput('#contact-phone', '+1 555 010 1999');
  check('save edited contact', await submit('#contact-form'));
  await delay(150);
  check('edited contact displayed', (await text('#contact-list')).includes('Ana Updated'));
  check('old name removed', !(await text('#contact-list')).includes('Ana Rider'));

  await reload();
  await feature('emergency-contacts');
  const afterReload = await text('#contact-list');
  check('contacts persist across reload', afterReload.includes('Ana Updated') && afterReload.includes('Ben Rider'), afterReload);

  // 8. SOS uses the explicitly selected saved contact.
  await feature('emergency-sos');
  const optionCount = await evaluate("document.querySelector('#sos-contact').options.length");
  check('SOS contact selector lists saved contacts', optionCount === 2, `options=${optionCount}`);
  check('select Ana for SOS', await selectOption('#sos-contact', 'Ana Updated'));
  check('draft reflects selected contact', (await text('#sos-message')).includes('Ana Updated'));
  check('open SMS app', await click('#sos-sms'));
  await delay(120);
  check('SMS confirmation names Ana', (await text('#modal-body')).includes('Ana Updated'), await text('#modal-body'));
  check('cancel SMS handoff', await click('#modal-cancel'));
  await delay(120);

  check('select Ben for SOS', await selectOption('#sos-contact', 'Ben Rider'));
  check('draft reflects Ben', (await text('#sos-message')).includes('Ben Rider'));
  check('open SMS app for Ben', await click('#sos-sms'));
  await delay(120);
  check('SMS confirmation names Ben', (await text('#modal-body')).includes('Ben Rider'), await text('#modal-body'));
  check('confirm SMS handoff', await click('#modal-confirm'));
  await delay(250);
  check('confirmed handoff recorded', (await text('#sos-history')).includes('SMS handoff requested'));

  const historyBefore112 = await text('#sos-history');
  check('open 112 dialer', await click('#sos-call-emergency'));
  await delay(120);
  check('112 confirmation shown', (await text('#modal-body')).includes('112'));
  check('no handoff before confirmation', await text('#sos-history') === historyBefore112);
  check('cancel 112 confirmation', await click('#modal-cancel'));
  await delay(120);
  check('cancel leaves no 112 record', await text('#sos-history') === historyBefore112);

  check('start SOS countdown', await click('#sos-start'));
  await delay(150);
  check('countdown active', (await text('#sos-state')).toLowerCase().includes((await tr('SOS countdown active')).toLowerCase()));
  check('cancel countdown with Im Safe', await click('#sos-cancel'));
  await delay(150);
  check('countdown cancelled locally', (await text('#sos-state')).includes('Cancelled'));

  // 9. Delete a contact and confirm deletion persists.
  await feature('emergency-contacts');
  check('open delete for Ben Rider', await rowAction('Ben Rider', 'Delete'));
  check('delete confirmation shown', await visible('#modal'));
  check('confirm delete', await click('#modal-confirm'));
  await delay(150);
  check('deleted contact removed', !(await text('#contact-list')).includes('Ben Rider'));
  await reload();
  await feature('emergency-contacts');
  check('deletion persists across reload', !(await text('#contact-list')).includes('Ben Rider') && (await text('#contact-list')).includes('Ana Updated'));
  await feature('emergency-sos');
  const remainingOptions = await evaluate("Array.from(document.querySelector('#sos-contact').options).map(o => o.textContent)");
  check('SOS selector follows saved contacts', remainingOptions.length === 1 && remainingOptions[0].includes('Ana Updated'), JSON.stringify(remainingOptions));

  // 10. In-app navigation controls perform real actions.
  await feature('dashboard');
  check('dashboard Open SOS tools works', await click('[data-route-panel="dashboard"] [data-route-button="emergency-sos"]'));
  check('SOS shown from dashboard', await panelVisible('emergency-sos'));
  check('SOS Manage saved contacts works', await click('#sos-review-contacts'));
  check('contacts shown from SOS', await panelVisible('emergency-contacts'));
  await feature('reports');
  check('reports New report works', await click('#report-new'));
  check('road hazards shown from reports', await panelVisible('road-hazards'));
  check('profile menu opens', await click('#profile-button'));
  const settingsInMenu = await evaluate(`(() => {
    const menu = document.querySelector('#profile-menu');
    const button = Array.from(menu.querySelectorAll('button')).find(b => b.dataset.routeLink === 'settings');
    if (!button) return false; button.click(); return true;
  })()`);
  check('profile menu Settings works', settingsInMenu && await panelVisible('settings'));
  check('URL still single app hash', await hash() === '#/app');

  // 11. Real browser camera access starts and stops a live view.
  await feature('pedestrian-alert');
  check('camera start available', await evaluate("!document.querySelector('#camera-start').disabled"));
  check('camera start requested', await click('#camera-start'));
  await waitFor(() => evaluate("!document.querySelector('#camera-preview').hidden && document.querySelector('#camera-status').textContent.includes('Live camera view')"), 'live camera view');
  check('live camera view shown', await evaluate("!document.querySelector('#camera-preview').hidden"));
  check('camera status is live', (await text('#camera-status')).includes('Live camera view'));
  check('dashboard camera card updated', (await text('#dash-camera')).includes('Live camera view'));
  check('camera stopped', await click('#camera-stop'));
  await waitFor(() => evaluate("document.querySelector('#camera-preview').hidden && document.querySelector('#camera-status').textContent.includes('Camera is off')"), 'camera stop');
  check('camera off status shown', (await text('#camera-status')).includes('Camera is off'));
  try {
    await send('Browser.setPermission', {
      origin: BASE,
      permission: { name: 'camera' },
      setting: 'denied'
    });
    check('camera start requested with permission denied', await click('#camera-start'));
    await waitFor(() => evaluate("document.querySelector('#camera-status').textContent.includes('Camera permission was denied')"), 'camera denial message');
    check('camera denial is explained honestly', (await text('#camera-status')).includes('Camera permission was denied'));
    await send('Browser.setPermission', {
      origin: BASE,
      permission: { name: 'camera' },
      setting: 'granted'
    });
  } catch { /* permission override unsupported; grant path already verified */ }

  // 11b. Helmet Safety offers genuine browser front camera without fake detection.
  await feature('helmet-safety');
  check('helmet front camera start available', await evaluate("!document.querySelector('#helmet-camera-start').disabled"));
  check('helmet front camera started', await click('#helmet-camera-start'));
  await waitFor(() => evaluate("!document.querySelector('#helmet-camera-preview').hidden && document.querySelector('#helmet-camera-status').textContent.includes('front camera view')"), 'helmet front camera view');
  check('helmet front camera live shown', await evaluate("!document.querySelector('#helmet-camera-preview').hidden"));
  check('helmet camera honesty message shown', (await text('#helmet-camera-status')).includes('Helmet detection runs in the Android app'));
  check('dashboard camera reflects front camera', (await text('#dash-camera')).includes('Front camera live'));
  check('helmet camera stopped', await click('#helmet-camera-stop'));
  await waitFor(() => evaluate("document.querySelector('#helmet-camera-preview').hidden && document.querySelector('#helmet-camera-status').textContent.includes('Camera is off')"), 'helmet camera stop');

  // 11c. About clearly distinguishes offline vs online/phone features.
  await feature('about');
  const aboutText = await text('[data-route-panel="about"]');
  check('about shows offline vs online breakdown', aboutText.includes('WORKS OFFLINE') && aboutText.includes('NEEDS INTERNET OR PHONE'));

  // 12. Real DeviceMotion readings are shown without claiming crash detection.
  await feature('crash-detection');
  check('motion check available', await evaluate("!document.querySelector('#motion-start').disabled"));
  check('motion check started', await click('#motion-start'));
  await evaluate(`(() => {
    const event = new Event('devicemotion');
    Object.defineProperty(event, 'accelerationIncludingGravity', { value: { x: 1, y: 2, z: 9.8 } });
    window.dispatchEvent(event);
    return true;
  })()`);
  await waitFor(() => evaluate("document.querySelector('#motion-value').textContent.includes('reading')"), 'motion reading');
  check('live motion reading shown', (await text('#motion-value')).includes('m/s²'));
  check('motion is not crash detection', (await text('#crash-state-copy')).includes('does not detect a crash'));
  check('motion check stopped', await click('#motion-stop'));
  check('motion value cleared', (await text('#motion-value')).includes('Not checked'));

  // 13. Offline reopen keeps the shell, status label and saved data.
  await goto('landing');
  await setOffline(true);
  await reload();
  check('offline label shown after reopen', (await text('#mode-chip-text')).trim() === await tr('Offline'), await text('#mode-chip-text'));
  check('landing opens offline', await panelVisible('landing'));
  check('service worker still controls offline page', await evaluate("!!navigator.serviceWorker.controller"));
  await feature('emergency-contacts');
  check('saved contact available offline', (await text('#contact-list')).includes('Ana Updated'));
  check('saved profile available offline', (await text('#profile-label')).includes('Kiran Rider'));
  await goto('landing');
  check('offline landing still reachable', await panelVisible('landing'));
  await setOffline(false);
  await reload();

  // 14. Language selection translates the interface and persists.
  const languages = [
    { code: 'te', label: 'తెలుగు' },
    { code: 'hi', label: 'हिन्दी' },
    { code: 'ta', label: 'தமிழ்' },
    { code: 'en', label: 'English' }
  ];
  for (const language of languages) {
    await chooseLanguage(language.code, language.label);
    const expectedNav = await evaluate("RGI18n.t('Dashboard')");
    const actualNav = await text('.side-nav [data-route-link="dashboard"] span');
    check(`${language.code} translates navigation`, actualNav === expectedNav && (language.code === 'en' || expectedNav !== 'Dashboard'), `${actualNav} / ${expectedNav}`);
    const expectedSettings = await evaluate("RGI18n.t('Settings')");
    const actualSettings = await text('#settings-title');
    check(`${language.code} translates settings`, actualSettings === expectedSettings && (language.code === 'en' || expectedSettings !== 'Settings'), `${actualSettings} / ${expectedSettings}`);
    const statusSource = 'No Bluetooth action is available on this website. Use the Android app for nearby Bluetooth relay; delivery depends on nearby phones.';
    const expectedStatus = await evaluate(`RGI18n.t(${JSON.stringify(statusSource)})`);
    const actualStatus = await text('#relay-stage');
    check(`${language.code} translates status messages`, actualStatus === expectedStatus && (language.code === 'en' || expectedStatus !== statusSource), `${actualStatus} / ${expectedStatus}`);
    const expectedCancel = await evaluate("RGI18n.t('Cancel')");
    const actualCancel = await text('#modal-cancel');
    check(`${language.code} translates alerts`, actualCancel === expectedCancel && (language.code === 'en' || expectedCancel !== 'Cancel'), `${actualCancel} / ${expectedCancel}`);
    await goto('landing');
    const expectedCta = await evaluate("RGI18n.t('Get Started')");
    const ctaText = await text('.landing-cta-row [data-route-button="dashboard"]');
    check(`${language.code} translates buttons`, ctaText.includes(expectedCta), ctaText);
    await setViewport(1366, 768);
    await delay(120);
    check(`${language.code} landing stays one screen`, await evaluate("document.documentElement.scrollHeight <= window.innerHeight + 2"));
    check(`${language.code} persisted`, await evaluate(`localStorage.getItem('roadguard360.language') === ${JSON.stringify(language.code)}`));
    await setViewport(1440, 900);
    await goto('app');
  }
  await reload();
  check('language persists after reload', await evaluate("document.documentElement.lang === 'en'"));

  // 15. Mobile landing and navigation remain reachable.
  await setViewport(390, 844);
  await goto('');
  check('mobile landing visible', await panelVisible('landing'));
  check('no horizontal overflow on landing', await evaluate("document.documentElement.scrollWidth <= window.innerWidth + 2"));
  check('mobile Explore Features works', await click('#explore-features'));
  check('mobile feature matrix visible', await visible('#landing-explore'));
  check('mobile Get Started works', await click('.landing .landing-cta-row [data-route-button="dashboard"]'));
  await delay(150);
  check('mobile dashboard visible', await panelVisible('dashboard'));
  check('mobile nav toggle works', await click('#nav-toggle'));
  check('mobile sidebar opened', await evaluate("document.querySelector('#sidebar').classList.contains('is-open')"));
  check('mobile feature switch works', await feature('emergency-contacts') && await panelVisible('emergency-contacts'));

  // 16. No uncaught JavaScript errors during the run.
  check('no uncaught page errors', pageErrors.length === 0, pageErrors.join(' | '));
} catch (error) {
  failures++;
  results.push(`FAILED  test run — ${error.message}`);
} finally {
  try { socket?.close(); } catch { /* ignore */ }
  chrome.kill('SIGKILL');
  server.kill('SIGKILL');
  try { await rm(profileDir, { recursive: true, force: true }); } catch { /* ignore */ }
}

const total = results.length;
console.log(results.join('\n'));
console.log(`\nTotal: ${total}; Failures: ${failures}`);
process.exit(failures ? 1 : 0);
