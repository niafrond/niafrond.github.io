import { plan, advise, fmtSize, fmtDuration, fmtDef } from '../../core.js';

const phone = { size: 412e6, duration: 194, width: 1920, height: 1080, fps: 30, codec: 'video/avc', audioBps: 128000 };
const uhd = { size: 1240e6, duration: 221, width: 3840, height: 2160, fps: 30, codec: 'video/hevc', audioBps: 128000 };
const chat = { size: 19e6, duration: 104, width: 1280, height: 720, fps: 30, codec: 'video/avc', audioBps: 128000 };

describe('plan', () => {
  test('vise la taille demandée', () => {
    expect(plan(phone, 50, 'orig').outSize / phone.size).toBeCloseTo(0.5, 2);
  });
  test('une compression modérée préserve la qualité, une extrême prévient', () => {
    expect(plan(phone, 50, 'orig').level).toBe(0);
    expect(plan(phone, 90, 'orig').level).toBe(2);
  });
  test('une vidéo déjà légère est signalée bien plus tôt', () => {
    expect(plan(chat, 60).level).toBe(2);
  });
  test('la perte prévue ne diminue jamais quand le taux monte', () => {
    for (const v of [phone, uhd, chat]) for (const d of ['orig', 'auto', '720']) {
      let last = 0;
      for (let r = 10; r <= 90; r += 5) {
        const { level } = plan(v, r, d);
        expect(level).toBeGreaterThanOrEqual(last);
        last = level;
      }
    }
  });
  test('auto réduit la 4K quand le débit ne suffit plus', () => {
    expect(plan(uhd, 50).height).toBe(2160);
    expect(plan(uhd, 90)).toMatchObject({ width: 1920, height: 1080, level: 1 });
  });
  test('portrait : le petit côté sert de référence, dimensions paires, jamais agrandies', () => {
    expect(plan({ ...phone, width: 1080, height: 1920 }, 50, '720')).toMatchObject({ width: 720, height: 1280 });
    expect(plan(chat, 30, '1080')).toMatchObject({ width: 1280, height: 720, scaled: false });
  });
  test('le H.264 demande plus de débit que le HEVC', () => {
    expect(plan(phone, 70, 'orig', false).level).toBeGreaterThan(plan(phone, 70, 'orig', true).level);
  });
});

test('advise reste sous le seuil de forte perte', () => {
  const r = advise([phone, uhd, chat]);
  for (const v of [phone, uhd, chat]) expect(plan(v, r).level).toBeLessThan(2);
  expect(advise([phone])).toBeGreaterThanOrEqual(60);
  expect(advise([])).toBeNull();
});

test('formats', () => {
  expect(fmtSize(1.24e9)).toBe('1,24 Go');
  expect(fmtSize(412e6)).toBe('412 Mo');
  expect(fmtDuration(3725)).toBe('1:02:05');
  expect(fmtDef(2160, 3840)).toBe('4K');
});
