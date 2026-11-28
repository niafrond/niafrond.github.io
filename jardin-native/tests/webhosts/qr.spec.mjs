// qr-host.html : QR code du lien de partage (jardin/qr.js) — protocole de WebEditor.kt (QrMessage) / EditorHost.kt (QrCodeView).
import { test, expect } from '@playwright/test';
import { openHost, unexpectedErrors } from './lib/harness.mjs';
import { richGarden, asKotlinSends } from './lib/garden.mjs';

const open = async (browser, text) => {
  const h = await openHost(browser, { page: 'qr-host.html', proto: 'qr', values: { getText: text, getInit: text }, viewport: { width: 240, height: 240 }, mobile: true });
  await h.goto();
  return h;
};

test('qr : un lien de partage est dessiné (SVG, modules sombres, carré, plein cadre)', async ({ browser }) => {
  const text = `https://niafrond.github.io/jardin/#/import/${'abcdefghij'.repeat(30)}`;
  const h = await open(browser, text);
  const m = await h.waitFor('qr', 10_000);
  expect(m.ok).toBe(true);
  expect(h.ignored).toEqual([]);
  expect(await h.page.evaluate(() => window.__hostCalls)).toEqual(['getText']);
  const info = await h.page.evaluate(() => {
    const s = document.querySelector('#qr svg'); const r = s.getBoundingClientRect();
    return { w: r.width, h: r.height, vb: s.getAttribute('viewBox'), paths: s.querySelectorAll('path,rect').length, len: s.outerHTML.length };
  });
  expect(info.w).toBeGreaterThan(200); expect(Math.abs(info.w - info.h)).toBeLessThan(2);
  expect(info.len).toBeGreaterThan(2000);
  // vrai rendu : pixels sombres ET clairs en proportion plausible d'un QR (20-60 % sombres)
  const png = await h.page.screenshot();
  const stats = await h.page.evaluate(async (b64) => {
    const img = new Image(); img.src = `data:image/png;base64,${b64}`; await img.decode();
    const c = document.createElement('canvas'); c.width = img.width; c.height = img.height; const x = c.getContext('2d'); x.drawImage(img, 0, 0);
    const d = x.getImageData(0, 0, c.width, c.height).data; let dark = 0;
    for (let i = 0; i < d.length; i += 4) if (d[i] < 100) dark++;
    return dark / (d.length / 4);
  }, png.toString('base64'));
  expect(stats).toBeGreaterThan(0.2); expect(stats).toBeLessThan(0.65);
  expect(unexpectedErrors(h)).toEqual([]);
  await h.close();
});

test('qr : un vrai code de partage de jardin (Transfer) tient ou renvoie too-big, jamais d’erreur', async ({ browser }) => {
  const { encodeGarden } = await import('../../../jardin/transfer.js');
  const g = await richGarden();
  const code = await encodeGarden(asKotlinSends(g)).catch(() => null);
  test.skip(!code, 'encodeGarden indisponible sous Node');
  const h = await open(browser, `https://niafrond.github.io/jardin/#/import/${code}`);
  const m = await h.waitFor('qr', 10_000);
  expect([true, false]).toContain(m.ok);
  if (!m.ok) expect(m.reason).toBe('too-big');
  await h.close();
});

test('qr : texte trop long -> {ok:false, reason:too-big}, rien dessiné', async ({ browser }) => {
  const h = await open(browser, 'x'.repeat(2500));
  const m = await h.waitFor('qr', 10_000);
  expect(m).toMatchObject({ ok: false, reason: 'too-big' });
  expect(await h.page.locator('#qr svg').count()).toBe(0);
  expect(h.ignored).toEqual([]);
  await h.close();
});

test('qr : texte vide -> too-big (qrSvg renvoie null), limite exacte QR_MAX_BYTES', async ({ browser }) => {
  const empty = await open(browser, '');
  expect(await empty.waitFor('qr')).toMatchObject({ ok: false, reason: 'too-big' });
  await empty.close();
  const ok = await open(browser, 'a'.repeat(2000));                         // QR_MAX_BYTES = 2000 : accepté
  expect((await ok.waitFor('qr')).ok).toBe(true);
  await ok.close();
  const over = await open(browser, 'a'.repeat(2001));
  expect(await over.waitFor('qr')).toMatchObject({ ok: false, reason: 'too-big' });
  await over.close();
});

test('qr : caractères non ASCII (accents, emoji) acceptés', async ({ browser }) => {
  const h = await open(browser, 'https://niafrond.github.io/jardin/#/x?n=Jardin%20de%20Léa 😀 « é »');
  const m = await h.waitFor('qr', 10_000);
  expect(m.ok).toBe(true);
  await h.close();
});
