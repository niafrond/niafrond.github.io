// Les assets de l'APK : fichiers exigés par le noyau Kotlin présents, et aucun import relatif des modules copiés ne pointe hors des assets.
import { test, expect } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';
import { stageAssets, NATIVE, STAGE, antToRegExp } from './lib/assets.mjs';

const kt = (f) => fs.readFileSync(path.join(NATIVE, 'core/src/main/kotlin/fr/jardin/core', f), 'utf8');
const lists = () => {
  const out = {};
  const grab = (src, name) => { const m = new RegExp(`(?:val|const val) ${name}[^=]*=\\s*listOf\\(([\\s\\S]*?)\\)\\n`).exec(src); return m ? [...m[1].matchAll(/"([^"]+)"/g)].map((x) => x[1]) : null; };
  const v3 = kt('web3d/View3DBridge.kt'); const web = kt('web/WebEngine.kt'); const ed = kt('webedit/WebEditor.kt');
  out['View3DAssets.REQUIRED_ASSETS'] = grab(v3, 'REQUIRED_ASSETS');
  out['WebPages.PDF_REQUIRED_ASSETS'] = grab(web, 'PDF_REQUIRED_ASSETS');
  out['WebPages.RENDER_REQUIRED_ASSETS'] = grab(web, 'RENDER_REQUIRED_ASSETS');
  out['WebEditor.REQUIRED_ASSETS'] = grab(ed, 'REQUIRED_ASSETS');
  return out;
};

test('assets : les fichiers exigés par les listes Kotlin existent dans l’APK simulé (filtre syncWebAssets)', () => {
  const { files } = stageAssets();
  const set = new Set(files);
  for (const [name, list] of Object.entries(lists())) {
    expect(list, `liste ${name} introuvable dans le source Kotlin`).not.toBeNull();
    expect(list.length).toBeGreaterThan(3);
    expect(list.filter((f) => !set.has(f)), name).toEqual([]);
  }
  for (const page of ['view3d-host.html', 'render-host.html', 'pdf-host.html', 'editor-host.html', 'qr-host.html']) expect(set.has(page), page).toBe(true);
  // exclusions de la tâche : ni tests, ni .md, ni service worker
  expect(files.filter((f) => /^tests\//.test(f) || /\.md$/.test(f) || f === 'sw.js')).toEqual([]);
});

test('assets : le filtre Ant reproduit celui de Gradle (include/exclude)', () => {
  const m = (p, f) => antToRegExp(p).test(f);
  expect(m('*.js', 'model.js')).toBe(true); expect(m('*.js', 'ui/draw.js')).toBe(false);
  expect(m('ui/**', 'ui/a/b.js')).toBe(true); expect(m('**/*.md', 'ui/SPECS.md')).toBe(true); expect(m('**/*.md', 'SPECS.md')).toBe(true);
  expect(m('tests/**', 'tests/e2e/a.js')).toBe(true);
});

test('assets : tous les imports relatifs des modules copiés se résolvent dans les assets', () => {
  const { files } = stageAssets();
  const set = new Set(files);
  // import volontairement hors APK, protégé par try/catch (`ui/pdf-dialog.js` : version du site, remplacée par `getAppVersion()` du pont)
  const OPTIONAL = new Set(['../version.js']);
  const bad = [];
  const re = /(?:\bfrom\s*|\bimport\s*\(\s*|\bimport\s+)['"](\.{1,2}\/[^'"]+)['"]/g;
  for (const f of files.filter((x) => /\.(js|mjs|html)$/.test(x) && !x.startsWith('vendor/'))) {
    const src = fs.readFileSync(path.join(STAGE, f), 'utf8');
    for (const m of src.matchAll(re)) {
      const target = path.posix.normalize(path.posix.join(path.posix.dirname(f), m[1].split('?')[0]));
      if (OPTIONAL.has(target)) continue;
      if (!set.has(target)) bad.push(`${f} -> ${m[1]}`);
    }
  }
  expect(bad).toEqual([]);
});
