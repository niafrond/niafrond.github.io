// Banc d'essai : une page hôte de l'APK chargée dans Chromium comme la WebView Android la charge.
//  - origine https://appassets.androidplatform.net/assets/… (WebViewAssetLoader), servie depuis le dossier d'assets simulé ;
//  - réseau filtré comme `View3DAssets.isAllowed` (Wikipédia / Open-Meteo seulement, le reste -> 403) ;
//  - `window.JardinHost` injecté AVANT tout script de la page, avec exactement les méthodes @JavascriptInterface de la classe Kotlin
//    correspondante (arguments et retours = chaînes), et chaque `post` décodé par le miroir des décodeurs Kotlin.
import fs from 'node:fs';
import path from 'node:path';
import { STAGE, mimeOf } from './assets.mjs';
import * as P from './protocol.mjs';

export const ORIGIN = 'https://appassets.androidplatform.net';
export const ALLOWED_EXTERNAL = new Set(['fr.wikipedia.org', 'upload.wikimedia.org', 'api.open-meteo.com']);
export const UA_WEBVIEW = 'Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP1A.240305.019; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36';

/** Méthodes @JavascriptInterface par pont Kotlin (les autres n'existent pas côté JS : les appeler lève TypeError, comme sur Android). */
const BRIDGES = {
  view3d: { methods: ['getGardenJson', 'post'], parse: P.parseBridge },                                  // JardinHostBridge (Garden3DWebScreen.kt)
  host: { methods: ['getGardenJson', 'getOptionsJson', 'getAppVersion', 'post'], parse: P.parseHost },  // WebHostBridge (web/WebEngine.kt)
  editor: { methods: ['getInit', 'getText', 'post'], parse: P.parseEditor },                             // HostBridge (web/EditorHost.kt)
  qr: { methods: ['getInit', 'getText', 'post'], parse: P.parseQr },
};

// Pastille Wikipédia 16x16 verte (même PNG que jardin/tests/e2e/pdf.spec.js)
export const PNG_GREEN = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAIAAACQkWg2AAAAFklEQVR4nGOYdr2CJMQwqmFUw/DVAAD0iuUQmmAAigAAAABJRU5ErkJggg==', 'base64');

/** Réseau simulé par défaut : photos Wikipédia (résumé + image), Open-Meteo vide. `calls` compte les requêtes. */
export function defaultNetwork(calls = []) {
  return async (url, route) => {
    calls.push(url);
    const cors = { 'access-control-allow-origin': '*' };
    if (url.startsWith('https://fr.wikipedia.org/api/rest_v1/page/summary/')) {
      const title = decodeURIComponent(url.split('/summary/')[1]);
      return route.fulfill({ status: 200, headers: cors, contentType: 'application/json', body: JSON.stringify({ type: 'standard', title, thumbnail: { source: 'https://upload.wikimedia.org/wikipedia/commons/thumb/x/x/photo.png' }, content_urls: { desktop: { page: `https://fr.wikipedia.org/wiki/${encodeURIComponent(title)}` } } }) });
    }
    if (url.startsWith('https://upload.wikimedia.org/')) return route.fulfill({ status: 200, headers: cors, contentType: 'image/png', body: PNG_GREEN });
    if (url.startsWith('https://api.open-meteo.com/')) return route.fulfill({ status: 200, headers: cors, contentType: 'application/json', body: '{}' });
    return route.fulfill({ status: 404, headers: cors, body: '' });
  };
}

const initScript = ({ methods, values, webgl }) => {
  // --- pont : seul ce qu'expose la classe Kotlin ; valeurs retournées = chaînes ---
  const host = {};
  for (const m of methods) {
    host[m] = m === 'post'
      ? function (json) { if (typeof json !== 'string') window.__hostBad.push(typeof json); window.__hostPost(String(json)); }
      : function () { window.__hostCalls.push(m); const v = values[m]; if (typeof v !== 'string') throw new TypeError(`${m} : valeur non fournie par le test`); return v; };
  }
  window.__hostBad = []; window.__hostCalls = [];
  Object.defineProperty(window, 'JardinHost', { value: host, configurable: false, enumerable: true });
  // --- WebGL ---
  if (webgl === 'none') {
    const orig = HTMLCanvasElement.prototype.getContext;
    HTMLCanvasElement.prototype.getContext = function (t, ...a) { return /^(experimental-)?webgl2?$/.test(String(t)) ? null : orig.call(this, t, ...a); };
  } else if (webgl === 'adreno') {
    // appareil réel : le moteur logiciel (SwiftShader) se présente comme un GPU mobile, sinon `isView3DCapable` refuse (à raison) la vue
    for (const C of [window.WebGLRenderingContext, window.WebGL2RenderingContext]) {
      if (!C) continue;
      const orig = C.prototype.getParameter;
      C.prototype.getParameter = function (p) { return p === 0x9246 ? 'Adreno (TM) 740' : p === 0x9245 ? 'Qualcomm' : orig.call(this, p); };
    }
  }
};

/**
 * Ouvre une page hôte. opts : { page: 'view3d-host.html', proto: 'view3d'|'host'|'editor'|'qr', values: {getGardenJson, getOptionsJson, getInit, getText, getAppVersion},
 * viewport, mobile, webgl: 'adreno'|'none'|'software', network(url, route) }
 */
export async function openHost(browser, opts) {
  const spec = BRIDGES[opts.proto];
  const viewport = opts.viewport || { width: 412, height: 800 };
  const context = await browser.newContext({
    userAgent: UA_WEBVIEW, viewport, isMobile: !!opts.mobile, hasTouch: !!opts.mobile, deviceScaleFactor: opts.dpr || 1, locale: 'fr-FR', serviceWorkers: 'block',
    colorScheme: opts.colorScheme || 'light', acceptDownloads: true,
  });
  const page = await context.newPage();
  const h = { context, page, raw: [], messages: [], ignored: [], consoleErrors: [], consoleWarnings: [], pageErrors: [], blocked: [], missing: [], external: [], t0: Date.now() };
  let seq = 0;
  await page.exposeBinding('__hostPost', (_src, json) => {
    const entry = { seq: ++seq, at: Date.now() - h.t0, raw: json };
    h.raw.push(entry);
    let m = null; try { m = spec.parse(json); } catch (e) { m = null; }
    if (m) { entry.msg = m; h.messages.push({ ...m, seq: entry.seq, at: entry.at }); } else h.ignored.push(json.length > 300 ? `${json.slice(0, 300)}…` : json);
  });
  await page.addInitScript(initScript, { methods: spec.methods, values: opts.values || {}, webgl: opts.webgl || 'software' });
  page.on('console', (m) => { if (m.type() === 'error') h.consoleErrors.push(m.text()); else if (m.type() === 'warning') h.consoleWarnings.push(m.text()); });
  page.on('pageerror', (e) => h.pageErrors.push(String(e && e.message || e)));

  const net = opts.network || defaultNetwork(h.external);
  await context.route(/^https?:\/\//, async (route) => {
    const url = route.request().url();
    const u = new URL(url);
    if (u.host === 'appassets.androidplatform.net') {
      const rel = decodeURIComponent(u.pathname);
      if (!rel.startsWith('/assets/') || rel.split('/').includes('..')) { h.blocked.push(url); return route.fulfill({ status: 403, body: '' }); }
      const file = path.join(STAGE, rel.slice('/assets/'.length));
      if (!file.startsWith(STAGE) || !fs.existsSync(file) || fs.statSync(file).isDirectory()) { h.missing.push(url); return route.fulfill({ status: 403, body: '' }); }
      return route.fulfill({ status: 200, contentType: mimeOf(file), body: fs.readFileSync(file) });
    }
    if (u.protocol === 'https:' && ALLOWED_EXTERNAL.has(u.host)) return net(url, route);
    h.blocked.push(url);
    return route.fulfill({ status: 403, body: '' });
  });

  h.goto = () => page.goto(`${ORIGIN}/assets/${opts.page}`, { waitUntil: 'load' });
  /** Premier message de type t (ou satisfaisant le prédicat) reçu, sinon rejette après timeout ms. */
  h.waitFor = async (what, timeout = 30_000) => {
    const ok = typeof what === 'function' ? what : (m) => m.t === what;
    const t = Date.now();
    for (;;) {
      const m = h.messages.find(ok); if (m) return m;
      if (Date.now() - t > timeout) throw new Error(`message attendu non reçu en ${timeout} ms : ${typeof what === 'string' ? what : what.toString()} ; reçus : ${h.messages.map((x) => x.t).join(',')} ; erreurs : ${h.pageErrors.concat(h.consoleErrors).join(' | ')}`);
      await page.waitForTimeout(50);
    }
  };
  h.of = (t) => h.messages.filter((m) => m.t === t);
  h.clear = () => { h.messages.length = 0; };
  h.files = (opt) => P.assemble(h.messages.filter((m) => m.t.startsWith('file-')), opt);
  h.close = () => context.close();
  return h;
}

/** Erreurs de console tolérées (bruit WebGL logiciel connu, voir jardin/tests/e2e/vue3d.spec.js). */
export const BENIGN = /GPU stall|ReadPixels|GL Driver Message|Automatic fallback to software WebGL/i;
export const unexpectedErrors = (h) => [...h.pageErrors, ...h.consoleErrors].filter((e) => !BENIGN.test(e));
