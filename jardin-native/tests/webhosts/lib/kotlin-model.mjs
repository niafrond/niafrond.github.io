// Décodeur/encodeur « à la Kotlin » piloté par core/.../Model.kt (sans Gradle) : relit les `data class` @Serializable du fichier source
// et applique les règles de JardinJson (ignoreUnknownKeys, coerceInputValues, encodeDefaults, isLenient) pour vérifier qu'un jardin du web
// est décodable par l'app native, et reproduire ce que Kotlin renvoie au web (champs inconnus perdus, valeurs par défaut, null explicites).
import fs from 'node:fs';
import path from 'node:path';
import { NATIVE } from './assets.mjs';

const SRC = path.join(NATIVE, 'core/src/main/kotlin/fr/jardin/core/Model.kt');

/** { classes: {Name: {fields:[{name,type,nullable,hasDefault,def,lenientInt}]}}, shapes: {kind: className} } */
export function loadModel(src = fs.readFileSync(SRC, 'utf8')) {
  const classes = {}; const shapes = {};
  const re = /@Serializable(?:\s+@SerialName\("(\w+)"\))?\s*\n\s*data class (\w+)\(([\s\S]*?)\)(?:\s*:\s*(\w+))?\s*(?:\{[^}]*\})?\s*\n/g;
  let m;
  while ((m = re.exec(src))) {
    const [, serialName, name, body, parent] = m;
    // retire commentaires `/** ... */` et `// ...`
    const clean = body.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');
    const fields = [];
    // découpe au niveau 0 de parenthèses/chevrons
    let depth = 0; let cur = ''; const parts = [];
    for (const ch of clean) { if ('(<'.includes(ch)) depth++; if (')>'.includes(ch)) depth--; if (ch === ',' && depth === 0) { parts.push(cur); cur = ''; } else cur += ch; }
    if (cur.trim()) parts.push(cur);
    for (const p of parts) {
      const mm = /(?:@Serializable\(with = (\w+)::class\)\s*)?val (\w+): ([\w<>?]+)(?:\s*=\s*([\s\S]+))?$/.exec(p.trim());
      if (!mm) continue;
      const [, withSer, fname, t, def] = mm;
      fields.push({ name: fname, type: t.replace('?', ''), nullable: t.endsWith('?'), hasDefault: def !== undefined, def: def?.trim(), lenientInt: withSer === 'LenientIntSerializer' });
    }
    classes[name] = { fields, parent };
    if (parent === 'Shape' && serialName) shapes[serialName] = name;
  }
  return { classes, shapes };
}

const MODEL = loadModel();
const listOf = (t) => /^List<(\w+)>$/.exec(t)?.[1];

function defaultValue(f, M) {
  const d = f.def;
  if (d === undefined) return undefined;
  if (d === 'null') return null;
  if (d === 'emptyList()') return [];
  if (d === 'JsonObject(emptyMap())') return {};
  if (/^".*"$/.test(d)) return JSON.parse(d);
  if (/^-?[\d.]+$/.test(d)) return Number(d);
  if (d === 'true' || d === 'false') return d === 'true';
  const c = /^(\w+)\(\)$/.exec(d); if (c) return decodeClass(c[1], {}, `${c[1]}()`, M);
  throw new Error(`défaut non géré : ${d}`);
}

class DecodeError extends Error {}
const fail = (where, msg) => { throw new DecodeError(`${where}: ${msg}`); };

function decodeValue(f, type, v, where, M) {
  if (type === 'JsonElement') return v;
  if (type === 'JsonObject') { if (v === null || typeof v !== 'object' || Array.isArray(v)) fail(where, 'objet attendu'); return v; }
  if (type === 'String') { if (typeof v === 'object') fail(where, 'chaîne attendue'); return String(v); } // isLenient : nombres/booléens acceptés
  if (type === 'Boolean') { if (typeof v === 'boolean') return v; if (v === 'true' || v === 'false') return v === 'true'; fail(where, 'booléen attendu'); }
  if (type === 'Double') { const n = typeof v === 'number' ? v : (typeof v === 'string' && v.trim() !== '' ? Number(v) : NaN); if (!Number.isFinite(n)) fail(where, `nombre attendu (reçu ${JSON.stringify(v)})`); return n; }
  if (type === 'Int') { if (f?.lenientInt) { const n = Number(v); return Number.isFinite(n) ? Math.round(n) : 0; } if (!Number.isInteger(v)) fail(where, `entier attendu (reçu ${JSON.stringify(v)})`); return v; }
  const inner = listOf(type);
  if (inner) { if (!Array.isArray(v)) fail(where, 'liste attendue'); return v.map((x, i) => decodeValue(null, inner, x, `${where}[${i}]`, M)); }
  if (type === 'Shape') {
    if (v === null || typeof v !== 'object') fail(where, 'forme attendue');
    const cls = M.shapes[v.kind]; if (!cls) fail(where, `kind de forme inconnu « ${v.kind} »`);
    return { kind: v.kind, ...decodeClass(cls, v, where, M) };
  }
  if (M.classes[type]) { if (v === null || typeof v !== 'object' || Array.isArray(v)) fail(where, `objet ${type} attendu`); return decodeClass(type, v, where, M); }
  fail(where, `type non géré ${type}`);
}

function decodeClass(name, obj, where, M = MODEL) {
  const out = {};
  for (const f of M.classes[name].fields) {
    const here = `${where}.${f.name}`;
    let v = obj[f.name];
    if (v === undefined) {
      if (!f.hasDefault) fail(here, 'champ requis absent');
      out[f.name] = defaultValue(f, M); continue;
    }
    if (v === null) {
      if (f.nullable) { out[f.name] = null; continue; }
      if (f.hasDefault) { out[f.name] = defaultValue(f, M); continue; } // coerceInputValues
      fail(here, 'null pour un champ non nul sans défaut');
    }
    out[f.name] = decodeValue(f, f.type, v, here, M);
  }
  return out;
}

/** Décode `json` (objet) comme `JardinJson.decodeGarden` ; renvoie l'objet normalisé (= ce que Kotlin ré-encoderait). Lève DecodeError sinon. */
export function kotlinRoundTrip(garden) { return decodeClass('Garden', garden, 'Garden'); }
export function kotlinDecodes(garden) { try { return { ok: true, value: kotlinRoundTrip(garden) }; } catch (e) { if (e instanceof DecodeError) return { ok: false, error: e.message }; throw e; } }
export { MODEL };

/** Chemins présents dans `web` mais perdus par le décodage Kotlin (champs que le modèle natif ne connaît pas). */
export function lostFields(web, kotlin, p = '') {
  const out = [];
  if (Array.isArray(web)) { web.forEach((v, i) => out.push(...lostFields(v, kotlin?.[i], `${p}[]`))); return [...new Set(out)]; }
  if (web && typeof web === 'object') {
    for (const [k, v] of Object.entries(web)) {
      if (v === undefined) continue;
      if (kotlin == null || typeof kotlin !== 'object' || !(k in kotlin)) { out.push(`${p}.${k}`); continue; }
      out.push(...lostFields(v, kotlin[k], `${p}.${k}`));
    }
  }
  return [...new Set(out)];
}
