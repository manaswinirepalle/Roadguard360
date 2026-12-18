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

async function waitFor(fn, label, tries = 80, interval = 100) {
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
  const setViewport = (width, height) => send('Emulation.setDeviceMetricsOverride', {
    width, height, deviceScaleFactor: 1, mobile: false
  });
  let lastUrl = '';
  const ready = async () => {
    await waitFor(() => evaluate("document.readyState === 'complete'"), 'document load');
    await delay(250);
  };
  const goto = async (hash) => {
    const url = hash ? `${BASE}/#/${hash}` : `${BASE}/`;
    if (url !== lastUrl) {
      await send('Page.navigate', { url });
      lastUrl = url;
    }
    await ready();
  };
  const reload = async () => {
    await send('Page.reload', { ignoreCache: true });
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

  await send('Page.enable');
  await send('Runtime.enable');

  // 1. Landing is the single entry page and fits a normal laptop screen.
  await goto('');
  check('default hash is landing', await hash() === '#/landing');
  check('landing panel visible', await panelVisible('landing'));
  check('app chrome hidden on landing', await evaluate("getComputedStyle(document.querySelector('.sidebar')).display === 'none'"));
  const headline = await text('#landing-title');
  check('hero headline', headline.includes('Every Ride.') && headline.includes('Safer.'), headline);
  const getStartedCount = await evaluate("Array.from(document.querySelectorAll('.landing [data-route-button=\"dashboard\"]')).filter(b => b.textContent.includes('Get Started')).length");
  check('landing has clear Get Started button', getStartedCount >= 2, `count=${getStartedCount}`);
  const uiText = await evaluate('document.body.innerText');
  check('no demo wording in user interface', !/\bdemo\b/i.test(uiText) && !/demonstrat/i.test(uiText));
  for (const [width, height] of [[1366, 768], [1440, 900]]) {
    await setViewport(width, height);
    await delay(150);
    const metrics = await evaluate(`({ scroll: document.documentElement.scrollHeight, inner: window.innerHeight })`);
    check(`landing fits one screen at ${width}x${height}`, metrics.scroll <= metrics.inner + 2, `scroll=${metrics.scroll} inner=${metrics.inner}`);
  }

  // 2. Explore Features is compact and returns to the highlights.
  await setViewport(1440, 900);
  check('click Explore Features', await click('#explore-features'));
  check('feature matrix shown', await visible('#landing-explore') && !(await visible('#landing-highlights')));
  const matrix = await text('#landing-explore');
  check('browser/Android split is truthful', matrix.includes('IN YOUR BROWSER') && matrix.includes('ANDROID APP ONLY'));
  const exploreMetrics = await evaluate(`({ scroll: document.documentElement.scrollHeight, inner: window.innerHeight })`);
  check('explore panel stays single-screen', exploreMetrics.scroll <= exploreMetrics.inner + 2, `scroll=${exploreMetrics.scroll}`);
  check('click Back from explore', await click('#explore-back'));
  check('highlights restored', await visible('#landing-highlights') && !(await visible('#landing-explore')));

  // 3. Get Started opens the real dashboard in the single app shell.
  check('click Get Started', await click('.landing .landing-cta-row [data-route-button="dashboard"]'));
  await delay(200);
  check('dashboard visible', await panelVisible('dashboard'));
  check('landing hidden after start', !(await panelVisible('landing')));
  check('app chrome restored', await evaluate("getComputedStyle(document.querySelector('.sidebar')).display !== 'none'"));
  check('app URL is a single hash', await hash() === '#/app', await hash());

  // 4. All features live in one interface; sidebar switches the main area only.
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

  // 5. Contacts: real add, edit, persistence and delete.
  await feature('emergency-contacts');
  await setInput('#contact-name', 'Ana Rider');
  await setInput('#contact-phone', '+1 555 010 1001');
  check('add first contact', await submit('#contact-form'));
  await delay(150);
  check('first contact displayed', (await text('#contact-list')).includes('Ana Rider'));
  check('first contact saved', await evaluate("localStorage.getItem('roadguard360.webapp.v3').includes('Ana Rider')"));

  await setInput('#contact-name', 'Ben Rider');
  await setInput('#contact-phone', '+1 555 010 1002');
  await setInput('#contact-primary', '');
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

  // 6. SOS uses the explicitly selected saved contact.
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
  check('countdown active', (await text('#sos-state')).toLowerCase().includes('countdown active'));
  check('cancel countdown with Im Safe', await click('#sos-cancel'));
  await delay(150);
  check('countdown cancelled locally', (await text('#sos-state')).includes('Cancelled'));

  // 7. Delete a contact and confirm deletion persists.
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

  // 8. In-app navigation controls perform real actions.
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

  // 9. Mobile landing and navigation remain reachable.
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

  // 10. No uncaught JavaScript errors during the run.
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
