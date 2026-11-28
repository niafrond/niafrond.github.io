// Jardins de test pour la 3D : le jardin principal + un jardin « laboratoire » (beaucoup d'arbres, palmier, bambou, haie existante).
import { createZone } from '../../jardin/model.js';
import { createExisting } from '../../jardin/existing.js';

export function glGardens(main, all) {
  const g = JSON.parse(JSON.stringify(main));
  const find = (re) => all.find((p) => re.test(p.latinName));
  const pal = find(/trachycarpus/i); const bam = find(/phyllostachys/i); const sal = find(/salix/i); const thuja = find(/thuja|cupressus/i);
  const trees = all.filter((p) => p.category === 'tree').slice(0, 6);
  const lab = JSON.parse(JSON.stringify(main));
  lab.id = 'g_lab'; lab.name = 'Labo';
  const sq = (x, y, w, h) => [{ x, y }, { x: x + w, y }, { x: x + w, y: y + h }, { x, y: y + h }];
  const mk = (id, type, shape, plantings) => Object.assign(createZone(type, shape), { id, plantings });
  lab.zones.push(
    mk('lz_trees', 'trees', { kind: 'polygon', points: sq(1, 1, 7, 5) }, trees.slice(0, 4).map((p, i) => ({ plantId: p.id, count: 2 + i }))),
    mk('lz_trees2', 'trees', { kind: 'circle', center: { x: 15, y: 11 }, radius: 2 }, [{ plantId: trees[0].id, count: 2 }]),
    mk('lz_exo', 'midplants', { kind: 'polygon', points: sq(10, 8, 4, 3) }, [pal, bam, sal, thuja].filter(Boolean).map((p) => ({ plantId: p.id, count: 3 })))
  );
  const e1 = createExisting('tree', { x: 3, y: 12 }); e1.id = 'e_a'; e1.plantId = trees[0].id;
  const e2 = createExisting('tree', { x: 4, y: 12.5 }); e2.id = 'e_b'; e2.plantId = trees[0].id;
  const e3 = createExisting('shrub', { x: 6, y: 12 }); e3.id = 'e_c'; e3.label = 'Mon laurier'; e3.keep = false;
  lab.existing = [...(lab.existing || []), e1, e2, e3];
  return { main, lab };
}
