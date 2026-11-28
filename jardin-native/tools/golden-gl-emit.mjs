// Golden du cœur 3D (gl-worker-core.js + jobsForGarden) : placement, instances par port (somme de contrôle + premières valeurs).
import { writeGolden, writeFixtures } from './golden-lib.mjs';
import { getPlant, allPlants } from '../../jardin/catalog.js';
import { jobsForGarden } from '../../jardin/render-gl.js';
import { runJob, LAWN_PLANT } from '../../jardin/gl-worker-core.js';
import { glGardens } from './fixtures-gl.mjs';

const { gardens } = writeFixtures();
const gs = glGardens(gardens.main, allPlants());
const out = { gardens: gs, cases: [] };
const sum = (a) => { let s = 0; for (const v of a) s += v; return s; };
for (const [name, g] of Object.entries(gs)) {
  for (const [age, density] of [[1, 1], [0.5, 0.35], [0.8, 1.6]]) {
    const jobs = jobsForGarden(g, getPlant, { age, density });
    const res = jobs.map((j) => {
      const r = runJob(j);
      return {
        zoneId: r.zoneId, count: r.count, ids: r.ids, rec: Array.from(r.rec).slice(0, 36),
        groups: r.groups.map((x) => ({ plantId: x.plantId, part: x.part, n: x.n, mSum: sum(x.matrices), tSum: sum(x.tints), mFirst: Array.from(x.matrices.slice(0, 32)) })),
      };
    });
    out.cases.push({ name, age, density, res });
  }
}
writeGolden('gl-emit', out);
