// Golden de gl-season.js et gl-quality.js.
import { writeGolden } from './golden-lib.mjs';
import { allPlants } from '../../jardin/catalog.js';
import * as S from '../../jardin/gl-season.js';
import * as Q from '../../jardin/gl-quality.js';
import { slimPlant } from '../../jardin/gl-worker-core.js';

const all = allPlants();
const sample = all.filter((_, i) => i % 7 === 0).slice(0, 60);
const doys = [1, 15, 59.5, 60, 85, 105, 120, 135, 172, 200, 217, 250, 272, 288, 300, 310, 320, 335, 340, 365, 366];
const out = { plants: [], doys };
for (const p of sample) {
  const s = slimPlant(p);
  out.plants.push({ id: p.id, states: doys.map((d) => S.plantSeasonState(s, d)), fruit: doys.map((d) => S.fruitAmount(s, d)), hue: S.autumnHue(s) });
}
out.flower = [[[3, 4, 5], 1], [[3, 4, 5], 62], [[3, 4, 5], 90], [[3, 4, 5], 100], [[12, 1], 1], [[12, 1], 360], [[], 100], [[6], 160], [[6], 172], [[6], 185]].map(([b, d]) => ({ b, d, r: S.flowerAmount(b, d) }));
out.dorm = doys.map((d) => S.dormancy(d));
out.ground = doys.flatMap((d) => [0, 0.4, 1].map((dry) => ({ d, dry, r: S.groundState(d, dry) })));
out.warm = doys.map((d) => [S.seasonWarmth(d), S.leafFall(d)]);
out.names = [-33, 46.5, 0].flatMap((lat) => [1, 15, 79, 80, 105, 171, 172, 265, 266, 288, 355, 356, 365].map((d) => ({ lat, d, n: S.seasonName(d, lat), sd: S.seasonDoy(d, lat) })));
out.labels = [[2025, 3, 15, 46], [2025, 0, 1, -30], [2024, 11, 31, 46.5]].map(([y, m, d, lat]) => ({ y, m, d, lat, label: S.seasonLabel(new Date(y, m, d), lat), doy: S.dayOfYear(new Date(y, m, d)) }));
out.mix = [['#000000', '#ffffff', 0.5], ['#e2c13a', '#a3a69e', 0.55], ['#4f8a3c', '#e8d48c', 0.123]].map(([a, b, t]) => ({ a, b, t, r: S.mixHex(a, b, t) }));
const gpus = ['', null, 'NVIDIA GeForce RTX 4070', 'GeForce GTX 1060', 'Intel(R) UHD Graphics 620', 'Apple M2', 'Apple M1', 'Adreno (TM) 740', 'Adreno (TM) 618', 'Mali-G78', 'Mali-G52', 'SwiftShader', 'llvmpipe', 'AMD Radeon RX 6800', 'Radeon(TM) RX 580', 'Quadro P2000'];
out.auto = gpus.flatMap((g) => [false, true].map((mobile) => ({ g, mobile, r: Q.autoQuality(g, { mobile }) })));
out.resolve = ['low', 'medium', 'high', 'ultra', 'zzz'].flatMap((id) => [{}, { maxTextureSize: 2048, dpr: 3 }, { mobile: true, dpr: 3, strongGpu: true }, { mobile: true, dpr: 1.5 }].map((o) => ({ id, o, r: Q.resolveQuality(id, o) })));
out.lower = Q.QUALITY_ORDER.map((q) => Q.lowerQuality(q));
writeGolden('gl-season', out);
