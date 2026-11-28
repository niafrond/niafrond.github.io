// render-host.html : étape « Rendu » (mountPlanStep) dans la WebView — protocole de WebEngine.kt / RenderWebScreen.kt.
import { test, expect } from '@playwright/test';
import { openHost, unexpectedErrors } from './lib/harness.mjs';
import { richGarden, asKotlinSends } from './lib/garden.mjs';

test.describe.configure({ timeout: 120_000 });

const openRender = async (browser, g, extra = {}) => {
  const h = await openHost(browser, {
    page: 'render-host.html', proto: 'host', mobile: true, viewport: { width: 412, height: 800 }, webgl: 'adreno',
    values: { getGardenJson: JSON.stringify(asKotlinSends(g)) }, ...extra,
  });
  await h.goto();
  await h.waitFor('ready', 30_000);
  await h.page.waitForSelector('[data-role=plan-step] svg', { timeout: 20_000 });
  return h;
};
const svgInfo = (page) => page.evaluate(() => {
  const s = document.querySelector('[data-role=plan-content] svg');
  const fills = new Set(); s.querySelectorAll('[fill],[stroke]').forEach((e) => { for (const a of ['fill', 'stroke']) { const v = e.getAttribute(a); if (v && /^#[0-9a-f]{3,8}$/i.test(v)) fills.add(v.toLowerCase()); } });
  return { len: s.outerHTML.length, elements: s.querySelectorAll('*').length, colors: [...fills], text: s.textContent.slice(0, 400), box: s.getBoundingClientRect().width };
});

test('rendu : le plan est monté (SVG non vide, vraies couleurs), ready, aucune erreur', async ({ browser }) => {
  const g = await richGarden();
  const h = await openRender(browser, g);
  expect(h.ignored).toEqual([]);
  expect(h.of('ready')).toHaveLength(1); expect(h.of('error')).toEqual([]);
  expect(await h.page.evaluate(() => window.__hostCalls)).toEqual(['getGardenJson']);
  const s = await svgInfo(h.page);
  expect(s.elements).toBeGreaterThan(80);
  expect(s.len).toBeGreaterThan(8000);
  expect(s.box).toBeGreaterThan(200);
  expect(s.colors.length).toBeGreaterThan(8);
  expect(s.colors).toEqual(expect.arrayContaining(['#7cc95a', '#c9a77c'])); // pelouse, terrasse : couleurs des types de zone (Model.kt ZONE_TYPES)
  expect(s.text).toMatch(/Terrasse|Pelouse|Massif/);
  // rendu réel : le plan n'est pas un aplat blanc (capture)
  const shot = await h.page.screenshot();
  expect(shot.length).toBeGreaterThan(8000);
  expect(unexpectedErrors(h)).toEqual([]); expect(h.blocked).toEqual([]); expect(h.missing).toEqual([]);
  await h.close();
});

test('rendu : vues illustrée, isométriques et élévations, jeunes plants, calques, saison', async ({ browser }) => {
  const h = await openRender(browser, await richGarden());
  const sig = async () => (await svgInfo(h.page)).len;
  const plan = await sig();
  await h.page.locator('[data-act=view-illustrated]').click();
  const illustre = await sig(); expect(illustre).not.toBe(plan);
  const seen = new Set([plan, illustre]);
  const ids = await h.page.locator('[data-role=vue-bar] [data-act^=vue-]').evaluateAll((els) => els.map((e) => e.getAttribute('data-act')));
  expect(ids.length).toBeGreaterThanOrEqual(5);
  expect(ids.some((i) => i.startsWith('vue-iso'))).toBe(true);
  expect(ids.some((i) => /front/.test(i))).toBe(true);
  for (const id of ids) {
    await h.page.locator(`[data-role=vue-bar] [data-act=${id}]`).click();
    await expect(h.page.locator(`[data-act=${id}]`)).toHaveAttribute('aria-pressed', 'true');
    const s = await svgInfo(h.page);
    expect(s.elements, id).toBeGreaterThan(20); expect(s.colors.length, id).toBeGreaterThan(3);
    seen.add(s.len);
  }
  expect(seen.size).toBeGreaterThanOrEqual(5);                       // chaque angle produit un dessin différent
  await h.page.locator('[data-act=view-plan]').click();
  const avant = await sig();
  await h.page.locator('[data-act=age-young]').click();
  expect(await sig()).not.toBe(avant);
  await h.page.locator('[data-role=plan-step] details > summary').first().click();       // « Calques » est replié par défaut
  const before = await sig();
  await h.page.locator('[data-layer=names]').uncheck();
  expect(await sig()).not.toBe(before);
  await h.page.locator('[data-role=season]').fill('6');
  await expect(h.page.locator('[data-role=season-label]')).not.toHaveText('');
  expect(h.ignored).toEqual([]);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('rendu : PDF / 3D / Conseils / Modifier sont renvoyés à Kotlin (jamais traités dans la page)', async ({ browser }) => {
  const h = await openRender(browser, await richGarden());   // jardin validé : « Conseils → » présent
  await h.page.waitForSelector('[data-act=view3d]', { state: 'attached', timeout: 20_000 });
  const url = h.page.url();
  const click = async (act) => { await h.page.locator(`[data-act=${act}]`).first().evaluate((b) => b.click()); };
  await click('export-pdf'); await h.waitFor('pdf', 5000);
  expect(await h.page.locator('[data-role=pdf-dialog]').count()).toBe(0);   // le dialogue web ne s'ouvre pas : c'est le dialogue natif
  await h.page.locator('[data-act=view3d]').first().evaluate((b) => b.click()); await h.waitFor('view3d', 5000);
  expect(await h.page.locator('.jd-view3d-overlay').count()).toBe(0);       // pas de vue 3D web par-dessus : la 3D native s'ouvre
  // Hors atelier (cas de render-host : pas d'ancêtre `.ws-on`) la page ne crée pas « Conseils → » : on en injecte un, tel que le crée
  // l'atelier du web, pour vérifier que l'interception (phase de capture) l'empêche de naviguer vers #/garden/…/advice.
  expect(await h.page.locator('[data-act=to-advice]').count()).toBe(0);
  await h.page.evaluate(() => { const b = document.createElement('button'); b.setAttribute('data-act', 'to-advice'); b.textContent = 'Conseils →'; b.addEventListener('click', () => { location.hash = '#/garden/x/advice'; }); document.querySelector('[data-role=plan-step]').append(b); });
  await h.page.locator('[data-act=to-advice]').click(); await h.waitFor('advice', 5000);
  expect(h.page.url()).toBe(url);                                           // la navigation `#/garden/…/advice` n'a pas eu lieu
  await h.page.locator('[data-act=back]').first().evaluate((b) => b.click()); await h.waitFor('back', 5000);
  expect(h.messages.map((m) => m.t).filter((t) => t !== 'ready')).toEqual(['pdf', 'view3d', 'advice', 'back']);
  expect(h.ignored).toEqual([]);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('rendu : sans WebGL2 pas de bouton 3D ; PDF reste intercepté', async ({ browser }) => {
  const h = await openRender(browser, await richGarden(), { webgl: 'none' });
  await h.page.waitForTimeout(1500);
  expect(await h.page.locator('[data-act=view3d]').count()).toBe(0);
  await h.page.locator('[data-act=export-pdf]').first().evaluate((b) => b.click());
  await h.waitFor('pdf', 5000);
  await h.close();
});

test('rendu : exports SVG / PNG / feuille de vues par navigator.share -> tronçons base64 valides', async ({ browser }) => {
  const h = await openRender(browser, await richGarden());
  expect(await h.page.evaluate(() => [typeof navigator.share, navigator.canShare({ files: [new File(['x'], 'a.txt')] })])).toEqual(['function', true]);
  const exportBy = async (act, n) => {
    await h.page.locator(`[data-act=${act}]`).first().evaluate((b) => b.click());
    await expect.poll(() => h.of('file-end').length, { timeout: 30_000 }).toBe(n);
  };
  await exportBy('export-svg', 1); await exportBy('export-png', 2); await exportBy('export-sheet', 3);
  expect(h.ignored).toEqual([]);
  const files = h.files({ streaming: true });
  expect(files.map((f) => f.name)).toEqual(['plan-jardin-de-lea.svg', 'plan-jardin-de-lea.png', 'jardin-de-lea-vues.svg']);
  expect(files.map((f) => f.mime)).toEqual(['image/svg+xml', 'image/png', 'image/svg+xml']);
  const [svg, png, sheet] = files;
  for (const f of [svg, sheet]) { const t = f.bytes.toString('utf8'); expect(t).toMatch(/^<svg[\s\S]*<\/svg>\s*$/); expect(t.length).toBeGreaterThan(5000); }
  expect(svg.bytes.toString('utf8')).toContain('xmlns="http://www.w3.org/2000/svg"');
  expect(png.bytes.subarray(0, 8).toString('hex')).toBe('89504e470d0a1a0a');
  expect(png.bytes.readUInt32BE(16)).toBe(2000); expect(png.bytes.readUInt32BE(20)).toBe(1520);
  expect(png.bytes.length).toBeGreaterThan(30_000);
  // le SVG exporté est bien du XML bien formé que le navigateur sait dessiner
  const ok = await h.page.evaluate(async (t) => { const d = new DOMParser().parseFromString(t, 'image/svg+xml'); return !d.querySelector('parsererror') && d.documentElement.nodeName === 'svg'; }, svg.bytes.toString('utf8'));
  expect(ok).toBe(true);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('rendu : « Valider le plan » -> message validated (date ISO), puis le jardin est considéré validé', async ({ browser }) => {
  const g = await richGarden(); g.status = 'draft'; g.plan = { svg: null, validatedAt: null };
  const h = await openRender(browser, g);
  await h.page.locator('[data-act=validate]').first().evaluate((b) => b.click());
  const v = await h.waitFor('validated', 30_000);
  expect(v.validatedAt).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}/);
  expect(h.ignored).toEqual([]);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('rendu : jardin non valide (sans contour) -> pas de validated, erreurs affichées', async ({ browser }) => {
  const g = await richGarden(); g.status = 'draft'; g.boundary = []; g.boundaryClosed = false; g.zones = [];
  const h = await openRender(browser, g);
  await h.page.locator('[data-act=validate]').first().evaluate((b) => b.click());
  await expect(h.page.locator('[data-role=plan-issues]')).toBeVisible();
  expect(h.of('validated')).toHaveLength(0);
  expect(h.of('error')).toEqual([]);
  await h.close();
});

test('rendu : jardin illisible -> error init', async ({ browser }) => {
  const h = await openHost(browser, { page: 'render-host.html', proto: 'host', mobile: true, values: { getGardenJson: 'null{' } });
  await h.goto();
  const e = await h.waitFor('error', 15_000);
  expect(e.code).toBe('init');
  await h.close();
});

test('rendu : nom de jardin exotique (& < > guillemets, emoji) -> exports SVG bien formés', async ({ browser }) => {
  const g = await richGarden(); g.name = 'Jardin « é » 😀 & <b> "x"';
  const h = await openRender(browser, g);
  await h.page.locator('[data-act=export-svg]').click();
  await expect.poll(() => h.of('file-end').length, { timeout: 20_000 }).toBe(1);
  const [f] = h.files();
  expect(f.name).toMatch(/^plan-[A-Za-z0-9._-]+\.svg$/);
  const ok = await h.page.evaluate((t) => { const d = new DOMParser().parseFromString(t, 'image/svg+xml'); return !d.querySelector('parsererror'); }, f.bytes.toString('utf8'));
  expect(ok).toBe(true);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});
