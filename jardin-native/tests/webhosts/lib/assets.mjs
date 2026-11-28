// Reproduit l'arborescence des assets de l'APK : assets de l'app + modules de jardin/ copiés comme la tâche Gradle `syncWebAssets`
// (app/build.gradle.kts : include *.js *.css ui/** data/** vendor/three/** vendor/qrcode.js ; exclude tests/** **/*.md sw.js ui/*.md).
// Copie faite ici (sans Gradle) avec le même filtre ; la lecture du build.gradle.kts garantit qu'on ne dérive pas.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const HERE = path.dirname(fileURLToPath(import.meta.url));
export const NATIVE = path.resolve(HERE, '../../..');
export const REPO = path.resolve(NATIVE, '..');
export const APP_ASSETS = path.join(NATIVE, 'app/src/main/assets');
export const JARDIN = path.join(REPO, 'jardin');
export const STAGE = path.join(HERE, '..', '.assets');

/** Lit les include/exclude de la tâche syncWebAssets dans build.gradle.kts (source de vérité). */
export function gradleFilter() {
  const src = fs.readFileSync(path.join(NATIVE, 'app/build.gradle.kts'), 'utf8');
  const block = /register<Sync>\("syncWebAssets"\)[\s\S]*?from\(jardinWebDir\)\s*\{([\s\S]*?)\n\s*\}/.exec(src);
  if (!block) throw new Error('tâche syncWebAssets introuvable dans build.gradle.kts');
  const list = (kw) => { const m = new RegExp(`${kw}\\(([^)]*)\\)`).exec(block[1]); return m ? [...m[1].matchAll(/"([^"]+)"/g)].map((x) => x[1]) : []; };
  return { include: list('include'), exclude: list('exclude') };
}

/** Motif Ant (`*`, `**`) -> RegExp sur un chemin relatif en `/`. */
export function antToRegExp(p) {
  let r = '';
  for (let i = 0; i < p.length; i++) {
    const c = p[i];
    if (c === '*' && p[i + 1] === '*') { if (p[i + 2] === '/') { r += '(?:.*/)?'; i += 2; } else { r += '.*'; i += 1; } }
    else if (c === '*') r += '[^/]*';
    else if (c === '?') r += '[^/]';
    else r += c.replace(/[.+^${}()|[\]\\]/g, '\\$&');
  }
  return new RegExp(`^${r}$`);
}

function walk(dir, rel = '') {
  const out = [];
  for (const e of fs.readdirSync(path.join(dir, rel), { withFileTypes: true })) {
    const r = rel ? `${rel}/${e.name}` : e.name;
    if (e.isDirectory()) out.push(...walk(dir, r)); else out.push(r);
  }
  return out;
}

/** (Re)construit le dossier d'assets simulé ; renvoie { dir, files }. */
export function stageAssets() {
  const { include, exclude } = gradleFilter();
  const inc = include.map(antToRegExp); const exc = exclude.map(antToRegExp);
  fs.rmSync(STAGE, { recursive: true, force: true });
  fs.mkdirSync(STAGE, { recursive: true });
  const files = [];
  const put = (from, rel) => { const to = path.join(STAGE, rel); fs.mkdirSync(path.dirname(to), { recursive: true }); fs.copyFileSync(from, to); files.push(rel); };
  for (const rel of walk(JARDIN)) if (inc.some((r) => r.test(rel)) && !exc.some((r) => r.test(rel))) put(path.join(JARDIN, rel), rel);
  for (const rel of walk(APP_ASSETS)) put(path.join(APP_ASSETS, rel), rel); // les assets de l'app priment (merge Android)
  return { dir: STAGE, files, include, exclude };
}

const MIME = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.svg': 'image/svg+xml', '.png': 'image/png', '.jpg': 'image/jpeg', '.webp': 'image/webp', '.woff2': 'font/woff2', '.webmanifest': 'application/manifest+json' };
export const mimeOf = (f) => MIME[path.extname(f).toLowerCase()] || 'application/octet-stream';
