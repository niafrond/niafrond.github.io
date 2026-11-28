// view3d-host.html : vue 3D dans la WebView (protocole de View3DBridge.kt / Garden3DWebScreen.kt).
import { test, expect } from '@playwright/test';
import { openHost, unexpectedErrors } from './lib/harness.mjs';
import { richGarden, asKotlinSends } from './lib/garden.mjs';

test.describe.configure({ timeout: 240_000 });

const open3d = async (browser, g, extra = {}) => {
  const h = await openHost(browser, {
    page: 'view3d-host.html', proto: 'view3d', mobile: true, dpr: 1, viewport: { width: 412, height: 800 }, webgl: 'adreno',
    values: { getGardenJson: JSON.stringify(asKotlinSends(g)) }, ...extra,
  });
  await h.goto();
  return h;
};

// Statistiques d'image (couleurs distinctes quantifiées + luminosité moyenne) calculées dans la page
const imgStats = (page, url) => page.evaluate(async (u) => {
  const img = new Image(); img.src = u; await img.decode();
  const c = document.createElement('canvas'); c.width = 160; c.height = 100;
  const x = c.getContext('2d'); x.drawImage(img, 0, 0, 160, 100);
  const d = x.getImageData(0, 0, 160, 100).data; const set = new Set(); let lum = 0;
  for (let i = 0; i < d.length; i += 4) { set.add(`${d[i] >> 4},${d[i + 1] >> 4},${d[i + 2] >> 4}`); lum += d[i] * 0.3 + d[i + 1] * 0.59 + d[i + 2] * 0.11; }
  return { colors: set.size, lum: lum / (d.length / 4) };
}, url);
// Sur mobile le panneau de réglages est replié : on l'ouvre comme le ferait l'utilisateur
const openPanel = async (page) => { const t = page.locator('[data-act=toggle-panel]'); if (await t.getAttribute('aria-expanded') !== 'true') await t.click(); };
const api = (page, fn, ...a) => page.evaluate(([f, args]) => document.getElementById('app').__view3d[f](...args), [fn, a]);

test('3D : WebGL2 présent, ready signalé, scène non vide, jardin riche, aucune erreur', async ({ browser }) => {
  const g = await richGarden();
  const h = await open3d(browser, g);
  const ready = await h.waitFor('ready', 30_000);                 // View3DState.LOAD_TIMEOUT_MS : au-delà Kotlin bascule sur le rendu natif
  expect(ready.t).toBe('ready');
  expect(await h.page.evaluate(() => !!document.createElement('canvas').getContext('webgl2'))).toBe(true);
  expect(h.of('error')).toEqual([]);
  expect(h.ignored).toEqual([]);                                  // tout message est compris par BridgeMessage.parse
  expect(h.of('ready')).toHaveLength(1);
  expect(await h.page.evaluate(() => window.__hostCalls)).toEqual(['getGardenJson']);
  expect(await h.page.evaluate(() => window.__hostBad)).toEqual([]);

  const canvas = h.page.locator('[data-role=canvas]');
  await expect(canvas).toBeVisible();
  await expect(h.page.locator('[data-role=loading]')).toBeHidden();
  const box = await canvas.boundingBox();
  expect(box.width).toBeGreaterThan(300); expect(box.height).toBeGreaterThan(300);
  expect(await h.page.evaluate(() => !!document.querySelector('[data-role=canvas]').getContext('webgl2'))).toBe(true);

  // pixels : image variée, pas un aplat
  const st = await imgStats(h.page, await api(h.page, 'snapshot'));
  expect(st.colors).toBeGreaterThan(40);
  expect(st.lum).toBeGreaterThan(15);

  // contenu de la scène : zones, plantes, arbres, maison
  const scene = await h.page.evaluate(() => {
    const a = document.getElementById('app').__view3d; const names = new Map(); let meshes = 0; let tris = 0;
    a.scene.traverse((o) => { if (o.isMesh || o.isInstancedMesh) { meshes++; names.set(o.name || o.type, (names.get(o.name || o.type) || 0) + (o.count || 1)); } });
    const i = a.info();
    return { meshes, names: [...names.keys()], instances: i.instances, groups: a.labels.groups().length, legend: document.querySelectorAll('[data-role=legend] li').length, info: document.querySelector('[data-role=info]').textContent };
  });
  expect(scene.meshes).toBeGreaterThan(10);
  expect(scene.instances).toBeGreaterThan(50);
  expect(scene.groups).toBeGreaterThan(3);                         // essences étiquetées (massif, arbres, haie, potager)
  expect(scene.legend).toBeGreaterThan(3);
  expect(scene.info).toContain('Scène générée en');
  expect(unexpectedErrors(h)).toEqual([]);
  expect(h.blocked).toEqual([]); expect(h.missing).toEqual([]);
  await h.close();
});

test('3D : saisons et heure changent réellement l’image', async ({ browser }) => {
  const h = await open3d(browser, await richGarden());
  await h.waitFor('ready', 90_000);
  await api(h.page, 'setHour', 13);
  const midi = await imgStats(h.page, await api(h.page, 'snapshot'));
  await api(h.page, 'setHour', 19.5);
  const soir = await imgStats(h.page, await api(h.page, 'snapshot'));
  expect(Math.abs(midi.lum - soir.lum)).toBeGreaterThan(4);

  await openPanel(h.page);
  await h.page.locator('[data-role=hour]').fill('9');
  await expect(h.page.locator('[data-role=hour-label]')).toHaveText('9 h 00');
  await api(h.page, 'setHour', 13);
  const slider = h.page.locator('[data-role=season]'); const label = h.page.locator('[data-role=season-label]');
  await slider.fill('172'); await expect(label).toHaveText('Été · 21 juin');
  const ete = await imgStats(h.page, await api(h.page, 'snapshot'));
  await slider.fill('15'); await expect(label).toHaveText('Hiver · 15 janvier');
  const hiver = await imgStats(h.page, await api(h.page, 'snapshot'));
  expect(Math.abs(ete.lum - hiver.lum)).toBeGreaterThan(6);
  for (const [id, nom, jour] of [['printemps', 'Printemps', '105'], ['automne', 'Automne', '288'], ['été', 'Été', '172'], ['hiver', 'Hiver', '15']]) {
    await h.page.locator(`[data-season="${id}"]`).first().click();
    await expect(label).toContainText(nom);
    await expect(slider).toHaveValue(jour);
  }
  expect(h.of('error')).toEqual([]);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('3D : toucher une plante ouvre sa fiche ; le retour système la ferme puis ferme la vue', async ({ browser }) => {
  const h = await open3d(browser, await richGarden());
  await h.waitFor('ready', 90_000);
  // position écran d'un groupe de plantes (ancre projetée), puis vrai toucher sur le canvas
  const target = await h.page.evaluate(async () => {
    const a = document.getElementById('app').__view3d; a.setView('ne');
    await new Promise((r) => setTimeout(r, 300));
    const cam = a.camera; const r = document.querySelector('[data-role=canvas]').getBoundingClientRect();
    for (const gr of a.labels.groups()) {
      for (const dy of [0.3, 0.6, 1, 0.1]) {
        const v = { x: gr.anchor.x, y: dy, z: gr.anchor.z };
        const p = new cam.position.constructor(v.x, v.y, v.z).project(cam);
        const x = r.left + (p.x + 1) / 2 * r.width; const y = r.top + (1 - p.y) / 2 * r.height;
        if (x > r.left + 20 && x < r.right - 20 && y > r.top + 20 && y < r.bottom - 20) { const key = a.camera && (document.getElementById('app').__view3d.pickAt(x, y)); if (key) return { x, y, key, name: gr.name }; }
      }
    }
    return null;
  });
  expect(target, 'aucune plante touchable trouvée à l’écran').not.toBeNull();
  await h.page.touchscreen.tap(target.x, target.y);
  await expect(h.page.locator('[data-role=label-card]')).toBeVisible();
  await expect(h.page.locator('[data-role=card-name]')).not.toHaveText('');
  // retour système (Kotlin : window.__jardinBack) : ferme d'abord la fiche
  await h.page.evaluate(() => window.__jardinBack());
  await expect(h.page.locator('[data-role=label-card]')).toBeHidden();
  expect(h.of('close')).toHaveLength(0);
  // deuxième retour : ferme la vue -> `close`
  await h.page.evaluate(() => window.__jardinBack());
  const close = await h.waitFor('close', 10_000);
  expect(close.t).toBe('close');
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('3D : bouton Fermer -> message close', async ({ browser }) => {
  const h = await open3d(browser, await richGarden());
  await h.waitFor('ready', 90_000);
  await h.page.locator('[data-act=close]').click();
  await h.waitFor('close', 10_000);
  await h.page.waitForTimeout(600);
  expect(h.of('close')).toHaveLength(1);                             // un seul `close` (popstate de fermeture compris)
  expect(h.ignored).toEqual([]);
  await h.close();
});

test('3D : rendu photo -> PNG ≥ 1920 px reçu en tronçons base64 et réassemblé', async ({ browser }) => {
  test.setTimeout(420_000);
  // Paysage (largeur 915) : l'image garde un rapport raisonnable ; qualité « Basse » (1920 px, 16 passes) car SwiftShader
  // (rendu logiciel du CI) met > 6 min pour la qualité auto (2048 px, 48 passes) — seul un vrai GPU le valide (voir SPECS).
  const h = await open3d(browser, await richGarden(), { viewport: { width: 915, height: 412 } });
  await h.waitFor('ready', 90_000);
  await openPanel(h.page);
  await h.page.locator('[data-role=quality]').selectOption('low');
  await h.page.locator('[data-act=photo]').click();                  // bouton « Rendu photo haute qualité »
  await expect(h.page.locator('[data-role=progress]')).toBeVisible();
  await h.waitFor('file-end', 380_000);
  expect(h.ignored).toEqual([]);
  const begin = h.of('file-begin'); expect(begin).toHaveLength(1);
  expect(begin[0].mime).toBe('image/png');
  expect(begin[0].name).toMatch(/^[A-Za-z0-9._-]+-3d-\d{8}\.png$/);
  const [f] = h.files({ streaming: false });                        // FileAssembler (ordre libre) ; l'ordre émis est vérifié ensuite
  expect(h.files({ streaming: true })).toHaveLength(1);              // ordre séquentiel aussi
  expect(f.bytes.subarray(0, 8).toString('hex')).toBe('89504e470d0a1a0a');
  const w = f.bytes.readUInt32BE(16); const hh = f.bytes.readUInt32BE(20);
  expect(w).toBeGreaterThanOrEqual(1920); expect(hh).toBeGreaterThan(600);
  expect(f.bytes.subarray(-12).toString('hex')).toBe('0000000049454e44ae426082'); // chunk IEND
  expect(f.chunks).toBe(Math.ceil(f.bytes.length / (96 * 1024)));
  expect(f.bytes.length).toBeGreaterThan(100_000);
  // le PNG s'affiche et n'est pas vide
  const b64 = f.bytes.toString('base64');
  const st = await imgStats(h.page, `data:image/png;base64,${b64}`);
  expect(st.colors).toBeGreaterThan(40);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('3D : sans WebGL2 -> error webgl2 (repli sur le rendu OpenGL natif)', async ({ browser }) => {
  const h = await open3d(browser, await richGarden(), { webgl: 'none' });
  const e = await h.waitFor('error', 30_000);
  expect(e.code).toBe('webgl2');
  expect(e.message).toMatch(/WebGL2/);
  expect(h.of('ready')).toHaveLength(0);
  await h.close();
});

test('3D : moteur logiciel (appareil limité) -> error webgl2 explicite', async ({ browser }) => {
  const h = await open3d(browser, await richGarden(), { webgl: 'software' });
  const e = await h.waitFor('error', 30_000);
  expect(e.code).toBe('webgl2');
  expect(e.message).toMatch(/limité/);
  expect(h.of('ready')).toHaveLength(0);
  await h.close();
});

test('3D : jardin illisible -> error init (jamais de page blanche silencieuse)', async ({ browser }) => {
  const h = await openHost(browser, { page: 'view3d-host.html', proto: 'view3d', mobile: true, webgl: 'adreno', values: { getGardenJson: '{pas du json' } });
  await h.goto();
  const e = await h.waitFor('error', 30_000);
  expect(e.code).toBe('init');
  await h.close();
});
