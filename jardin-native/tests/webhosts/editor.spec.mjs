// editor-host.html : éditeur web embarqué (étapes boundary, sun, items, zones, beds) — protocole de WebEditor.kt / EditorHost.kt.
import { test, expect } from '@playwright/test';
import { openHost, unexpectedErrors } from './lib/harness.mjs';
import { richGarden, asKotlinSends } from './lib/garden.mjs';
import { kotlinDecodes, kotlinRoundTrip, lostFields } from './lib/kotlin-model.mjs';

test.describe.configure({ timeout: 120_000 });

const STEPS = ['boundary', 'sun', 'items', 'zones', 'beds'];                // WebEditor.STEPS
const LABEL = { boundary: 'Terrain', sun: 'Soleil', items: 'Aménagements', zones: 'Dessin des zones', beds: 'Massifs' };

/** WebEditor.initJson(garden, step) : {step, steps, garden sans plan.svg ni plan.views}. */
const initJson = (g, step) => JSON.stringify({ step: STEPS.includes(step) ? step : STEPS[0], steps: STEPS, garden: asKotlinSends(g, { editor: true }) });

const openEditor = async (browser, g, step, extra = {}) => {
  const init = initJson(g, step);
  const h = await openHost(browser, { page: 'editor-host.html', proto: 'editor', mobile: true, viewport: { width: 412, height: 800 }, values: { getInit: init, getText: init }, ...extra });
  await h.goto();
  await h.waitFor('ready', 20_000);                                         // WebEditorScreen LOAD_TIMEOUT_MS = 20 s
  return h;
};

/** Le jardin renvoyé par l'éditeur doit être décodable par l'app (JardinJson, Model.kt) et garder l'identité. */
function expectKotlinCompatible(change, g) {
  const r = kotlinDecodes(change.garden);
  expect(r.ok, r.error).toBe(true);
  expect(change.garden.id).toBe(g.id);                                       // EditorMerge.merge refuse un autre id
  return { decoded: r.value, lost: lostFields(change.garden, r.value) };
}

for (const step of STEPS) {
  test(`éditeur : l'étape « ${step} » monte, le jardin modifié revient en JSON compatible Kotlin`, async ({ browser }) => {
    const g = await richGarden();
    const h = await openEditor(browser, g, step);
    expect(h.ignored).toEqual([]);
    expect(await h.page.evaluate(() => window.__hostCalls)).toEqual(['getInit']);
    await expect(h.page.locator('.step-title')).toContainText(LABEL[step]);
    await expect(h.page.locator('.step-body')).not.toBeEmpty();
    // les entrées PDF / Conseils de l'atelier web sont masquées (l'app native les fournit)
    expect(await h.page.evaluate(() => [...document.querySelectorAll('.ws-menu [data-act=menu-pdf], .ws-menu [data-act=menu-advice]')].every((e) => getComputedStyle(e).display === 'none'))).toBe(true);
    // aucun message `change` sans modification
    await h.page.waitForTimeout(700);
    expect(h.of('change')).toHaveLength(0);
    // modification : nom du jardin (barre du haut) -> debounce 400 ms -> change
    await h.page.locator('.name-input').fill('Jardin renommé « é » 😀');
    const c = await h.waitFor('change', 5000);
    const { decoded, lost } = expectKotlinCompatible(c, g);
    expect(decoded.name).toBe('Jardin renommé « é » 😀');
    expect(c.garden.zones.length).toBe(g.zones.length);
    expect(c.garden.plan.svg ?? null).toBeNull();                              // le plan lourd n'est pas renvoyé
    expect(lost, `champs du web inconnus du modèle natif : ${lost.join(', ')}`).toEqual([]);
    await expect(h.page.locator('#save-status')).toHaveText('Enregistré ✓');
    expect(h.of('error')).toEqual([]);
    expect(unexpectedErrors(h)).toEqual([]);
    expect(h.blocked).toEqual([]); expect(h.missing).toEqual([]);
    await h.close();
  });
}

test('éditeur : soleil -> niveau uniforme modifié', async ({ browser }) => {
  const g = await richGarden();
  const h = await openEditor(browser, g, 'sun');
  await h.page.locator('input[name=sunlevel][value=shade]').check();
  const c = await h.waitFor('change', 5000);
  const { decoded, lost } = expectKotlinCompatible(c, g);
  expect(decoded.sun).toMatchObject({ mode: 'uniform', uniform: 'shade' });
  expect(lost).toEqual([]);
  await h.close();
});

test('éditeur : massifs -> mode automatique : zones auto décodables par Kotlin', async ({ browser }) => {
  const g = await richGarden();
  const h = await openEditor(browser, g, 'beds');
  await h.page.locator('[data-act=to-auto]').click();
  const c = await h.waitFor((m) => m.t === 'change' && m.garden.context.bedMode === 'auto', 10_000);
  const { decoded, lost } = expectKotlinCompatible(c, g);
  expect(decoded.context.bedMode).toBe('auto');
  expect(lost, lost.join(', ')).toEqual([]);
  expect(h.of('error')).toEqual([]);
  await h.close();
});

test('éditeur : zones -> renommer une zone existante', async ({ browser }) => {
  const g = await richGarden();
  const h = await openEditor(browser, g, 'zones');
  // sélection d'une zone : toucher sa forme dans le plan SVG
  const svg = h.page.locator('[data-role=zone-editor] svg.jd-svg');
  await expect(svg).toBeVisible();
  const box = await svg.boundingBox();
  // le terrain est centré : on tente quelques points jusqu'à ouvrir le panneau de zone
  let opened = false;
  for (const [fx, fy] of [[0.3, 0.45], [0.5, 0.5], [0.35, 0.6], [0.6, 0.35], [0.45, 0.7], [0.25, 0.3]]) {
    await h.page.mouse.click(box.x + box.width * fx, box.y + box.height * fy);
    if (await h.page.locator('[data-role=zone-name]').count()) { opened = true; break; }
  }
  expect(opened, 'aucune zone sélectionnable par un toucher').toBe(true);
  await h.page.locator('[data-role=zone-name]').fill('Zone renommée');
  await h.page.locator('[data-role=zone-name]').blur();                         // le nom est validé au « change » (sortie du champ)
  const c = await h.waitFor((m) => m.t === 'change' && m.garden.zones.some((z) => z.label === 'Zone renommée'), 5000);
  const { lost } = expectKotlinCompatible(c, g);
  expect(lost).toEqual([]);
  await h.close();
});

test('éditeur : navigation — étape interne, sortie vers une étape native, accueil, retour système', async ({ browser }) => {
  const g = await richGarden();
  const h = await openEditor(browser, g, 'boundary');
  // étape éditée dans la page : message `step`, la page reste montée
  await h.page.locator('[data-step=sun]').click();
  const s = await h.waitFor('step'); expect(s.id).toBe('sun');
  await expect(h.page.locator('.step-title')).toContainText('Soleil');
  // étape native (Essences) : `leave` {to:'plants'}
  await h.page.locator('[data-step=plants]').click();
  const l = await h.waitFor('leave'); expect(l.to).toBe('plants');
  // retour système (Kotlin -> window.__jardinBack) sans rien d'ouvert : flush + close
  await h.page.evaluate(() => window.__jardinBack());
  await h.waitFor('close', 5000);
  expect(h.ignored).toEqual([]);
  await h.close();

  // lien « ← » de l'en-tête -> close
  const h2 = await openEditor(browser, g, 'items');
  await h2.page.locator('.topbar a.btn-icon').click();
  await h2.waitFor('close', 5000);
  expect(h2.ignored).toEqual([]);
  await h2.close();
});

test('éditeur : flush immédiat à la sortie (pas de modification perdue dans le debounce)', async ({ browser }) => {
  const g = await richGarden();
  const h = await openEditor(browser, g, 'sun');
  await h.page.locator('input[name=sunlevel][value=partial]').check();
  await h.page.evaluate(() => window.__jardinFlush());                      // Kotlin l'appelle avant de quitter
  const c = await h.waitFor('change', 1000);                                // bien avant les 400 ms de debounce
  expect(c.garden.sun.uniform).toBe('partial');
  await h.page.evaluate(() => window.__jardinBack());
  await h.waitFor('close', 5000);
  expect(h.of('change')).toHaveLength(1);
  await h.close();
});

test('éditeur : jardin d’init illisible -> error init', async ({ browser }) => {
  const h = await openHost(browser, { page: 'editor-host.html', proto: 'editor', mobile: true, values: { getInit: '{nope', getText: '' } });
  await h.goto();
  const e = await h.waitFor('error', 10_000);
  expect(e.code).toBe('init');
  await h.close();
});

test('éditeur : jardin neuf (champs absents) -> décodable', async ({ browser }) => {
  const g = { id: 'g_new0001', name: 'Neuf' };                              // jardin minimal : tous les défauts de Model.kt
  const init = JSON.stringify({ step: 'boundary', steps: STEPS, garden: kotlinRoundTrip(g) });
  const h = await openHost(browser, { page: 'editor-host.html', proto: 'editor', mobile: true, values: { getInit: init, getText: init } });
  await h.goto(); await h.waitFor('ready', 20_000);
  await h.page.locator('.name-input').fill('Neuf 2');
  const c = await h.waitFor('change', 5000);
  const r = kotlinDecodes(c.garden); expect(r.ok, r.error).toBe(true);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});
