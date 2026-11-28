// pdf-host.html : génération hors écran du PDF (buildGardenPdf) — protocole de WebEngine.kt / PdfWebRunner.kt.
import { test, expect } from '@playwright/test';
import { openHost, defaultNetwork, unexpectedErrors } from './lib/harness.mjs';
import { richGarden, asKotlinSends } from './lib/garden.mjs';
import { inspect, rasterPage, TOOLS, cleanup } from './lib/pdfcheck.mjs';

test.describe.configure({ timeout: 300_000 });

// Options du dialogue natif = PdfOptions.toJson() (core/.../pdf/PdfModel.kt)
const OPTS = { simplified: false, format: 'a4', l1: true, l2: true, l3: true, zonePages: true, advice: true, shopping: true, photos: true, iso: false, layers: true, month: null };
const WEBVIEW_ARGS = (g, opts, extra = {}) => ({
  page: 'pdf-host.html', proto: 'host', mobile: false, viewport: { width: 1280, height: 960 },   // WebView hors écran : mesurée 1280x960 (PdfWebRunner)
  values: { getGardenJson: JSON.stringify(asKotlinSends(g)), getOptionsJson: JSON.stringify({ ...OPTS, ...opts }), getAppVersion: '0.1.0' }, ...extra,
});

/** Lance la génération ; attend pdf-done / pdf-error. Renvoie { h, result, bytes, progress, wiki }. */
async function generate(browser, g, opts, { extra = {}, cancelAfter = null, timeout = 240_000 } = {}) {
  const wiki = []; const h = await openHost(browser, WEBVIEW_ARGS(g, opts, { network: defaultNetwork(wiki), ...extra }));
  const t0 = Date.now();
  await h.goto();
  await h.waitFor('ready', 60_000);                                 // START_TIMEOUT_MS = 60 s côté Kotlin
  const readyAt = Date.now() - t0;
  expect(readyAt).toBeLessThan(30_000);
  if (cancelAfter) { await h.waitFor((m) => m.t === 'progress' && m.pct >= cancelAfter, timeout); await h.page.evaluate(() => window.__pdfCancel()); }
  const result = await h.waitFor((m) => m.t === 'pdf-done' || m.t === 'pdf-error', timeout);
  const mem = await h.page.evaluate(() => (performance.memory ? { used: performance.memory.usedJSHeapSize, limit: performance.memory.jsHeapSizeLimit } : null));
  let bytes = null;
  if (h.of('file-begin').length) bytes = h.files({ streaming: true })[0]?.bytes ?? null;     // StreamingAssembler : ordre strict, base64 strict
  const progress = h.of('progress');
  return { h, result, bytes, progress, wiki, ms: Date.now() - t0, readyAt, mem };
}

/** Vérifie les invariants du protocole + du PDF ; renvoie l'inspection. */
function checkCommon(r, { minPages = 5, networkDown = false } = {}) {
  const { h, result, bytes, progress } = r;
  expect(result.t, `pdf-error : ${result.message} (${result.step}) ${result.diag}`).toBe('pdf-done');
  expect(h.ignored).toEqual([]);
  expect(h.of('error')).toEqual([]);
  expect(await_(h).filter((e) => !(networkDown && /Failed to load resource/.test(e)))).toEqual([]);
  // ordre : ready < progress… < file-begin < chunks < file-end < pdf-done ; un seul fichier, tronçons de 96 Ko (multiple de 3)
  const order = h.messages.map((m) => m.t);
  expect(order[0]).toBe('ready');
  expect(order.filter((t) => t === 'file-begin')).toHaveLength(1);
  expect(order.lastIndexOf('progress')).toBeLessThan(order.indexOf('file-begin'));
  expect(order.indexOf('file-end')).toBeLessThan(order.indexOf('pdf-done'));
  expect(order.indexOf('pdf-done')).toBe(order.length - 1);
  const begin = h.of('file-begin')[0];
  expect(begin.mime).toBe('application/pdf'); expect(begin.name).toMatch(/\.pdf$/);
  expect(result.filename).toMatch(/^[A-Za-z0-9._-]+\.pdf$/);          // nom sûr (WebPdf.pdfFileName le re-nettoie quoi qu'il arrive)
  const chunks = h.of('file-chunk');
  expect(chunks).toHaveLength(begin.chunks);
  expect(chunks.slice(0, -1).every((c) => Buffer.from(c.b64, 'base64').length === 96 * 1024)).toBe(true);
  expect(begin.chunks).toBe(Math.ceil(bytes.length / (96 * 1024)));
  // progression : bornée 0..100, jamais décroissante, libellés non vides, quelques étapes
  const pcts = progress.map((p) => p.pct);
  expect(pcts.length).toBeGreaterThan(5);
  expect(pcts.every((p, i) => p >= 0 && p <= 100 && (i === 0 || p >= pcts[i - 1]))).toBe(true);
  expect(progress.every((p) => p.label.length > 0 && p.label.length <= 120)).toBe(true);
  expect(Math.max(...pcts)).toBeGreaterThanOrEqual(90);
  // plus aucun silence > 60 s (Kotlin abandonne à 240 s : STALL_TIMEOUT_MS)
  const gaps = h.messages.slice(1).map((m, i) => m.at - h.messages[i].at);
  expect(Math.max(...gaps)).toBeLessThan(60_000);
  // fichier
  const info = inspect(bytes, result.filename);
  expect(info.header).toMatch(/^%PDF-1\.\d/);
  expect(info.eof).toBe(true);
  expect(info.size).toBeGreaterThan(30_000); expect(info.size).toBeLessThan(40_000_000);
  if (TOOLS.pdfinfo) { expect(info.pages).toBe(result.pages); expect(info.pages).toBeGreaterThanOrEqual(minPages); }
  expect(info.countDecl).toBe(result.pages);
  if (TOOLS.pdftotext) expect(info.plain).toContain('Léa');
  return info;
}
const await_ = (h) => h.pageErrors.concat(h.consoleErrors).filter((e) => !/GPU stall|ReadPixels/i.test(e));

test('pdf : jardin riche, options par défaut (A4, tout) -> PDF valide complet', async ({ browser }) => {
  const g = await richGarden();
  const r = await generate(browser, g, {});
  const info = checkCommon(r, { minPages: 15 });
  console.log(`[pdf défaut] ${info.pages} pages, ${(info.size / 1024).toFixed(0)} Ko, prêt en ${r.readyAt} ms, total ${r.ms} ms, ${r.progress.length} progressions, heap ${r.mem && (r.mem.used / 1e6).toFixed(0)} Mo`);
  expect(info.ocg).toBe(true); expect(info.ocgCount).toBeGreaterThanOrEqual(3);   // calques (OCProperties + OCG)
  expect(info.outlines).toBe(true);                                                  // signets
  expect(info.links).toBeGreaterThan(5);                                            // sommaire cliquable
  if (TOOLS.pdftotext) {
    for (const needle of ['Terrasse', 'Massif de vivaces', 'Pelouse', 'Listes de courses', 'Conseils de plantation', 'Lyon']) expect(info.plain, needle).toContain(needle);
    expect(info.plain).toMatch(/€/);
  }
  expect(info.title).toContain('Jardin de Léa');
  if (TOOLS.pdftoppm) {                                                              // une page de plan rendue par poppler n'est pas blanche
    const p = rasterPage(info.file, 2, 60); expect(p.png.length).toBeGreaterThan(4000);
  }
  // photos Wikipédia : réseau simulé interrogé, photos intégrées (images JPEG dans le PDF)
  expect(r.wiki.filter((u) => u.includes('/page/summary/')).length).toBeGreaterThan(3);
  if (TOOLS.pdfimages) { expect(info.photos).toBeGreaterThan(3); expect(info.bigImages).toBeGreaterThan(3); }   // pastilles photo 96 px + plans rastérisés
  expect(unexpectedErrors(r.h)).toEqual([]); expect(r.h.blocked).toEqual([]); expect(r.h.missing).toEqual([]);
  cleanup(info); await r.h.close();
});

test('pdf : A3 -> pages de plan au format A3, mémoire raisonnable', async ({ browser }) => {
  const g = await richGarden({ heavy: true });
  const r = await generate(browser, g, { format: 'a3' });
  const info = checkCommon(r, { minPages: 15 });
  console.log(`[pdf A3 lourd] ${info.pages} pages, ${(info.size / 1024).toFixed(0)} Ko, total ${r.ms} ms, heap ${r.mem && (r.mem.used / 1e6).toFixed(0)} Mo / limite ${r.mem && (r.mem.limit / 1e6).toFixed(0)} Mo`);
  if (TOOLS.pdfinfo) {
    const a3 = info.sizes.filter(([w, hh]) => Math.abs(w - 1190.55) < 2 && Math.abs(hh - 841.89) < 2);
    const a4 = info.sizes.filter(([w, hh]) => (Math.abs(w - 841.89) < 2 && Math.abs(hh - 595.28) < 2) || (Math.abs(w - 595.28) < 2 && Math.abs(hh - 841.89) < 2));
    expect(a3.length).toBeGreaterThanOrEqual(1);
    expect(a4.length).toBeGreaterThanOrEqual(1);                                    // couverture / fiches restent en A4
  }
  if (r.mem) expect(r.mem.used).toBeLessThan(600e6);                                // tas JS (une WebView Android mid-range plafonne vers 512 Mo)
  cleanup(info); await r.h.close();
});

test('pdf : options du dialogue natif (niveaux, fiches, conseils, courses, calques, iso, photos)', async ({ browser }) => {
  const g = await richGarden();
  const full = await generate(browser, g, { photos: false, iso: false });
  const fullInfo = checkCommon(full, { minPages: 12 });
  if (TOOLS.pdfimages) expect(fullInfo.photos).toBe(0);                              // sans photos : pastilles de couleur, aucune vignette
  expect(full.wiki.filter((u) => u.includes('/summary/'))).toHaveLength(0);          // photos=false -> aucune requête Wikipédia
  await full.h.close();

  const cases = [
    ['niveau 1 seul', { l2: false, l3: false, photos: false }, (i, ref) => expect(i.pages).toBeLessThanOrEqual(ref.pages)],
    ['sans fiches de zone', { zonePages: false, photos: false }, (i, ref) => expect(i.pages).toBeLessThan(ref.pages)],
    ['sans conseils ni courses', { advice: false, shopping: false, photos: false }, (i, ref) => { expect(i.pages).toBeLessThan(ref.pages); if (TOOLS.pdftotext) { expect(i.plain).not.toContain('Listes de courses'); expect(i.plain).not.toContain('Conseils de plantation'); }; }],
    ['sans calques', { layers: false, photos: false }, (i) => { expect(i.ocg).toBe(false); }],
    ['vues isométriques', { iso: true, photos: false }, (i, ref) => expect(i.pages).toBeGreaterThan(ref.pages)],
    ['mois de floraison (juin)', { month: 6, photos: false }, (i) => expect(i.pages).toBeGreaterThan(5)],
  ];
  for (const [name, o, assert] of cases) {
    const r = await generate(browser, g, o);
    const info = checkCommon(r, { minPages: 3 });
    console.log(`[pdf option : ${name}] ${info.pages} pages (réf. ${fullInfo.pages}), ${(info.size / 1024).toFixed(0)} Ko, ${r.ms} ms`);
    assert(info, fullInfo);
    cleanup(info); await r.h.close();
  }
  cleanup(fullInfo);
});

test('pdf : mode simplifié -> PDF valide', async ({ browser }) => {
  const r = await generate(browser, await richGarden(), { simplified: true, photos: false });
  const info = checkCommon(r, { minPages: 5 });
  cleanup(info); await r.h.close();
});

test('pdf : photos indisponibles (Wikipédia en erreur / lent) -> PDF valide quand même (pastilles)', async ({ browser }) => {
  const down = async (url, route) => route.fulfill({ status: 503, body: 'down', headers: { 'access-control-allow-origin': '*' } });
  const r = await generate(browser, await richGarden(), { photos: true }, { extra: { network: down } });
  const info = checkCommon(r, { minPages: 12, networkDown: true });
  if (TOOLS.pdfimages) expect(info.photos).toBe(0);                                  // repli : pastilles de couleur, jamais d'image cassée
  cleanup(info); await r.h.close();
});

test('pdf : annulation (window.__pdfCancel) -> pdf-error cancelled, aucun fichier', async ({ browser }) => {
  const r = await generate(browser, await richGarden(), { photos: false }, { cancelAfter: 10 });
  expect(r.result.t).toBe('pdf-error');
  expect(r.result.cancelled).toBe(true);
  expect(r.h.of('file-begin')).toHaveLength(0);
  expect(r.h.of('pdf-done')).toHaveLength(0);
  expect(r.h.ignored).toEqual([]);
  expect(unexpectedErrors(r.h)).toEqual([]);
  await r.h.close();
});

test('pdf : erreurs -> pdf-error (pas de page muette) : jardin illisible, options illisibles', async ({ browser }) => {
  const g = await richGarden();
  let h = await openHost(browser, { ...WEBVIEW_ARGS(g, {}), values: { getGardenJson: '{pas du json', getOptionsJson: '{}', getAppVersion: '' } });
  await h.goto();
  const e = await h.waitFor((m) => m.t === 'pdf-error' || m.t === 'error', 20_000);
  expect(['pdf-error', 'error']).toContain(e.t);
  await h.close();
});

test('pdf : jardin sans plantation ni zone -> PDF valide', async ({ browser }) => {
  const g = await richGarden(); g.zones = []; g.items = []; g.existing = []; g.openings = [];
  const r = await generate(browser, g, { photos: true });
  const info = checkCommon(r, { minPages: 3 });
  cleanup(info); await r.h.close();
});

test('pdf : nom de jardin exotique (accents, emoji, & < >, caractère de contrôle) -> PDF valide, nom de fichier sûr', async ({ browser }) => {
  const g = await richGarden(); g.name = 'Jardin « é » 😀 \u0001 & <b> "x"';
  const r = await generate(browser, g, { photos: false });
  expect(r.result.t, `${r.result.message} ${r.result.step}`).toBe('pdf-done');
  expect(r.result.filename).toMatch(/^[A-Za-z0-9._-]+\.pdf$/);
  const info = inspect(r.bytes, r.result.filename);
  expect(info.header).toMatch(/^%PDF-/); expect(info.eof).toBe(true);
  if (TOOLS.pdfinfo) expect(info.pages).toBe(r.result.pages);
  cleanup(info); await r.h.close();
});
