// Jardins de test construits avec les VRAIS modules de jardin/ (model, catalog, existing), puis passés par le décodeur Kotlin simulé
// (kotlin-model.mjs) exactement comme l'app : ce que reçoit la page hôte est le JSON ré-encodé par Kotlin (champs inconnus perdus,
// défauts et null explicites, `plan.views` retiré).
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { JARDIN } from './assets.mjs';
import { kotlinRoundTrip } from './kotlin-model.mjs';

const load = (f) => import(pathToFileURL(path.join(JARDIN, f)).href);

const r = (x, y, w, h) => ({ kind: 'polygon', points: [{ x, y }, { x: x + w, y }, { x: x + w, y: y + h }, { x, y: y + h }] });

/** Jardin riche : contour, maison, terrasse, massifs, pelouse, arbres, haie, potager, verger, mare, piscine, mobilier, existants, ouvertures. */
export async function richGarden({ heavy = false } = {}) {
  const { createGarden, createZone, createItem, createOpening } = await load('model.js');
  const { allPlants } = await load('catalog.js');
  const ex = await load('existing.js');
  const P = allPlants();
  const g = createGarden('Jardin de Léa');
  g.id = 'g_webhosts0001'; g.createdAt = '2026-01-01T10:00:00.000Z'; g.updatedAt = '2026-01-02T10:00:00.000Z';
  g.context = { ...g.context, location: { lat: 45.76, lon: 4.84 }, departement: '69', region: 'Auvergne-Rhône-Alpes', commune: 'Lyon', altitude: 200, soil: 'loam', northAngle: 20, orientation: 'S', maintenance: 'low' };
  const W = heavy ? 30 : 16; const H = heavy ? 20 : 12;
  g.boundary = [{ x: 0, y: 0 }, { x: W, y: 0 }, { x: W, y: H }, { x: 0, y: H }]; g.boundaryClosed = true;
  g.boundaryEdges = [{ kind: 'fence', material: 'wood' }, { kind: 'wall', material: 'stone' }, { kind: 'hedge' }, { kind: 'open' }];
  g.sun = { mode: 'uniform', uniform: 'full', regions: [] };
  const ok = (p) => p.flowerColor && p.bloom && p.bloom.length && typeof p.priceEur === 'number';
  const by = (c, n = 0, k = 4) => P.filter((p) => p.category === c && ok(p)).slice(n, n + k);
  const zone = (type, shape, label, plants = [], count = 5) => { const z = createZone(type, shape); z.label = label; z.plantings = plants.map((p, i) => ({ plantId: p.id, count: count + i })); return z; };
  const ter = zone('terrace', r(10, 6, 5, 4), 'Terrasse');
  const mas = zone('midplants', r(0.5, 0.5, 8, 3), 'Massif de vivaces', [...by('perennial'), ...by('grass', 0, 1)]); mas.ambiance = 'bucolique';
  const pel = zone('lawn', r(0.5, 4.5, 9, 6.5), 'Pelouse', [P.find((p) => p.category === 'lawn' && p.priceEur != null)], 1);
  const arb = zone('trees', { kind: 'circle', center: { x: 13, y: 2.5 }, radius: 2 }, 'Arbres', by('tree', 0, 2), 1);
  const hai = zone('hedge', { kind: 'line', points: [{ x: 0.5, y: 11.5 }, { x: 9, y: 11.5 }], width: 1 }, 'Haie', by('hedge', 0, 1), 8);
  const pot = zone('vegetable', r(10, 0.5, 2.5, 4), 'Potager', by('vegetable', 0, 3), 6);
  const pond = createZone('pond', { kind: 'circle', center: { x: 5, y: 8 }, radius: 1.5 }); pond.label = 'Mare';
  const path = createZone('path', { kind: 'line', points: [{ x: 9.8, y: 5 }, { x: 9.8, y: 11 }], width: 0.8 });
  g.zones = [ter, mas, pel, arb, hai, pot, pond, path];
  if (heavy) {
    const plants = P.filter((p) => !['aquatic', 'lawn'].includes(p.category) && typeof p.priceEur === 'number');
    for (let i = 0; i < 6; i++) g.zones.push(zone(['midplants', 'tallplants', 'lowplants', 'vegetable', 'orchard', 'midplants'][i], r(17 + (i % 3) * 4, 1 + Math.floor(i / 3) * 9, 3.5, 7), `Massif lourd ${i + 1}`, plants.slice(i * 12, i * 12 + 12), 9));
  }
  const pool = createZone('pool', r(11, 10, 2.5, 1.5)); g.zones.push(pool);
  g.obstacles = [{ id: 'mais', kind: 'house', points: r(9.5, 6.2, 4.5, 3.6).points, height: 6 }];
  g.items = [createItem('table_round', 12, 8), createItem('bench', 3, 4), createItem('pergola', 11, 6.8), createItem('composter', 1, 1.5)];
  g.existing = [ex.createExisting('tree', { x: 6.5, y: 5 }), ex.createExisting('hedge', [{ x: 0, y: 12 }, { x: 6, y: 12 }]), ex.createExisting('fence', [{ x: W, y: 0 }, { x: W, y: 4 }])];
  g.existing[0].keep = false;
  g.openings = [createOpening('gate', { type: 'boundary', side: 3 }, 0.5)];
  g.status = 'validated'; g.plan = { svg: null, validatedAt: '2026-01-02T10:00:00.000Z' };
  return g;
}

/** Jardin « comme Kotlin le donne au web » : décodé puis ré-encodé par JardinJson ; `views` retiré (WebEngine.gardenJson). */
export function asKotlinSends(g, { editor = false } = {}) {
  const k = kotlinRoundTrip(g);
  k.plan = editor ? { ...k.plan, svg: null, views: null } : { ...k.plan, views: null };
  return k;
}

/** Jardin vide (plan dégénéré) pour les cas limites. */
export async function emptyGarden() {
  const { createGarden } = await load('model.js');
  const g = createGarden('Vide'); g.id = 'g_empty0001';
  return g;
}
