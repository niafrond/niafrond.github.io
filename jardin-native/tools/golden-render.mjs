// Golden du rendu 2D (render.js / render-common.js / render3d.js) : le web produit du SVG, le noyau Kotlin des primitives.
// On compare ce qui est comparable : placement des plants, emprise/échelle du plan, cotes, noms de zones, comptages et
// projection isométrique du terrain. Les motifs et détails de dessin des symboles ne sont pas comparés.
import { writeFileSync, mkdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';
import { freezeNow } from './golden-lib.mjs';
import { placePlants } from '../../jardin/render-common.js';
import { renderPlanSVG } from '../../jardin/render.js';
import { renderViewSVG } from '../../jardin/render3d.js';
import { makeGardens, SYNTH, plantsMap } from './fixtures-jardins.mjs';

freezeNow();
const here = dirname(fileURLToPath(import.meta.url));
const gardens = makeGardens();
const map = plantsMap();
const lookup = (id) => map.get(id) || null;
const r6 = (n) => Math.round(n * 1e6) / 1e6;
const count = (s, re) => (s.match(re) || []).length;
const texts = (s, re) => [...s.matchAll(re)].map((m) => m[1].replace(/&amp;/g, '&').replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>'));

const out = gardens.map((g) => {
  const placements = g.zones.map((z) => ({
    zoneId: z.id,
    plants: placePlants(g, z, lookup, { age: 'adult' }).map((p) => ({ id: p.plant.id, x: r6(p.x), y: r6(p.y), r: r6(p.r), fill: !!p.fill, family: p.family || null, rand: r6(p.rand) })),
  }));
  const svg = renderPlanSVG(g, { view: 'plan', width: 1000, height: 760, plantLookup: lookup, layers: { dims: true, legend: true, names: true } });
  const terrain = /<polygon points="([^"]+)" fill="#fafaf5"/.exec(svg);
  const plan = {
    terrain: terrain ? terrain[1].split(' ').map((p) => p.split(',').map(Number)) : null,
    zoneCount: count(svg, /data-zone="/g),
    plantCount: count(svg, /<g data-plant="/g),
    dims: texts(svg, /fill="#0d47a1" stroke="#fff"[^>]*>([^<]*)<\/text>/g),
    zoneNames: texts(svg, /font-size="12" font-weight="700" text-anchor="middle" fill="#14210f"[^>]*>([^<]*)<\/text>/g),
  };
  let iso = null;
  const closed = g.boundaryClosed !== false && (g.boundary || []).length >= 3;
  if (closed) {
    const s2 = renderViewSVG(g, { view: 'iso-se', width: 1000, height: 760, plantLookup: lookup, layers: { legend: false, cartouche: false } });
    const lot = /<polygon points="([^"]+)" fill="url\(#[^)]*-lot\)"|<polygon points="([^"]+)" fill="#8fbf62"/.exec(s2);
    const raw = lot ? (lot[1] || lot[2]) : null;
    iso = raw ? raw.split(' ').map((p) => p.split(',').map(Number)) : null;
  }
  return { placements, plan, iso };
});
mkdirSync(resolve(here, '../golden'), { recursive: true });
writeFileSync(resolve(here, '../golden/render.json'), JSON.stringify({ gardens, synth: SYNTH, out }));
console.log('golden render ok');
