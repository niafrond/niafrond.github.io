// Golden de gl-labels.js (groupes d'étiquettes, croissance, fiche, désencombrement, occultation).
import { writeGolden, writeFixtures } from './golden-lib.mjs';
import { getPlant, allPlants } from '../../jardin/catalog.js';
import * as L from '../../jardin/gl-labels.js';
import { glGardens } from './fixtures-gl.mjs';

const { gardens } = writeFixtures();
const gs = glGardens(gardens.main, allPlants());
const out = { gardens: gs, cases: [] };
const num = (v) => v;
for (const [name, g] of Object.entries(gs)) {
  for (const [age, month] of [[1, null], [0.4, 1], [0.7, 7], [1, 11]]) {
    const groups = L.buildLabelGroups(g, { plantsById: getPlant, age, month });
    const c = { name, age, month, groups, fiche: groups.map((x) => L.ficheRows(x)), ess: {} };
    for (const e of new Set(groups.map((x) => x.essence))) c.ess[e] = [...L.renderIdsOfEssence(groups, e)];
    // projection synthétique déterministe
    const proj = {};
    groups.forEach((x, i) => { proj[x.key] = { x: 80 + ((i * 137) % 1100), y: 60 + ((i * 89) % 680) }; });
    if (groups[1]) proj[groups[1].key] = { x: 5, y: 5 };
    if (groups[2]) proj[groups[2].key] = { behind: true, x: 300, y: 300 };
    const opts = [{}, { latin: true, maxLabels: 30 }, { mobile: true }, { distance: 4 }, { dense: true, safe: [{ x: 0, y: 0, w: 1280, h: 50 }] }];
    c.declutter = opts.map((o) => L.declutter(groups, proj, { ...o }).map((p) => ({ key: p.key, ax: p.ax, ay: p.ay, rect: p.rect, lines: p.lines, latin: p.latin, slot: p.slot })));
    const prev = c.declutter[1].map((p) => ({ key: p.key, slot: (p.slot + 1) % 4 }));
    c.hyst = L.declutter(groups, proj, { latin: true, maxLabels: 30, previous: prev }).map((p) => ({ key: p.key, rect: p.rect, slot: p.slot }));
    c.cams = [{ x: -10, y: 1.7, z: 6 }, { x: 10, y: 12, z: 30 }, { x: 5, y: 0.5, z: 5 }].map((cam) => ({ cam, occ: [...L.occludedKeys(groups, cam)], keep: groups[0] ? [...L.occludedKeys(groups, cam, { keep: groups[0].key })] : [] }));
    out.cases.push(c);
  }
}
out.est = [['Lavande', 12, false], ['Lavandula angustifolia', 10.5, true], ['', 12, false]].map(([t, size, italic]) => ({ t, size, italic, r: L.estimateWidth(t, { size, italic }) }));
out.consts = { MERGE_DISTANCE: L.MERGE_DISTANCE, LABEL: L.LABEL, MAX_LABELS: L.MAX_LABELS };
writeGolden('gl-labels', out);
