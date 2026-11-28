// Miroir JS fidèle des décodeurs Kotlin du pont : tout message que Kotlin ignorerait (parse -> null) est signalé par les tests.
//   BridgeMessage.parse        : core/.../web3d/View3DBridge.kt      (vue 3D)
//   HostMessage.parse          : core/.../web/WebEngine.kt           (rendu, PDF)
//   EditorMessage / QrMessage  : core/.../webedit/WebEditor.kt       (éditeur, QR)
//   FileAssembler / StreamingAssembler : assemblage des fichiers par tronçons base64.
export const WIZARD_STEPS = ['context', 'boundary', 'wished', 'sun', 'items', 'zones', 'beds', 'plants', 'render'];
const MAX_CHUNKS = 2000;

// JsonPrimitive.contentOrNull / intOrNull de kotlinx.serialization
const prim = (v) => v === null || ['string', 'number', 'boolean'].includes(typeof v);
const contentOrNull = (o, k) => (k in o && o[k] !== null && prim(o[k]) ? String(o[k]) : null);
const intOrNull = (o, k) => { const c = contentOrNull(o, k); return c !== null && /^[+-]?\d+$/.test(c) && Math.abs(Number(c)) <= 2147483647 ? Number(c) : null; };
const obj = (text) => { try { const v = JSON.parse(text); return v && typeof v === 'object' && !Array.isArray(v) ? v : null; } catch { return null; } };

export function sanitizeName(n) {
  let base = String(n ?? '').split('/').pop().split('\\').pop().replace(/[^A-Za-z0-9._-]/g, '_').replace(/^[._]+|[._]+$/g, '');
  if (!base) base = 'jardin-3d.png';
  return base.slice(0, 80);
}

export function parseBridge(text) {
  const o = obj(text); if (!o) return null;
  const s = (k) => contentOrNull(o, k); const i = (k) => intOrNull(o, k);
  switch (s('t')) {
    case 'ready': return { t: 'ready' };
    case 'close': return { t: 'close' };
    case 'error': return { t: 'error', code: s('code') ?? 'js', message: s('message') ?? '' };
    case 'file-begin': { const id = s('id'); const n = i('chunks'); if (id === null || n === null || n < 0 || n > MAX_CHUNKS) return null; return { t: 'file-begin', id, name: sanitizeName(s('name')), mime: s('mime') ?? 'application/octet-stream', chunks: n }; }
    case 'file-chunk': { const id = s('id'); const idx = i('i'); const b64 = s('b64'); if (id === null || idx === null || b64 === null) return null; return { t: 'file-chunk', id, index: idx, b64 }; }
    case 'file-end': { const id = s('id'); return id === null ? null : { t: 'file-end', id }; }
    default: return null;
  }
}

export function parseHost(text) {
  const o = obj(text); if (!o) return null;
  const s = (k) => contentOrNull(o, k); const i = (k) => intOrNull(o, k);
  switch (s('t')) {
    case 'progress': return { t: 'progress', pct: Math.min(100, Math.max(0, i('pct') ?? 0)), label: (s('label') ?? '').slice(0, 120) };
    case 'pdf-done': return { t: 'pdf-done', filename: s('filename') ?? '', pages: i('pages') ?? 0 };
    case 'pdf-error': return { t: 'pdf-error', message: (s('message') ?? 'erreur').slice(0, 300), step: (s('step') ?? '').slice(0, 120), cancelled: o.cancelled === true || o.cancelled === 'true', diag: (s('diag') ?? '').slice(0, 1500) };
    case 'validated': { const v = s('validatedAt'); return { t: 'validated', validatedAt: v && v.trim() ? v : null }; }
    case 'back': return { t: 'back' };
    case 'pdf': return { t: 'pdf' };
    case 'view3d': return { t: 'view3d' };
    case 'advice': return { t: 'advice' };
    default: return parseBridge(text);
  }
}

export function parseEditor(text) {
  const o = obj(text); if (!o) return null;
  const s = (k) => contentOrNull(o, k);
  switch (s('t')) {
    case 'ready': return { t: 'ready' };
    case 'close': return { t: 'close' };
    case 'change': { const g = o.garden; if (!g || typeof g !== 'object' || Array.isArray(g)) return null; const txt = JSON.stringify(g); return txt.length > 8_000_000 ? null : { t: 'change', garden: g }; }
    case 'step': { const id = s('id'); return id && WIZARD_STEPS.includes(id) ? { t: 'step', id } : null; }
    case 'leave': { const to = s('to'); return to && (WIZARD_STEPS.includes(to) || ['advice', 'home'].includes(to)) ? { t: 'leave', to } : null; }
    case 'error': return { t: 'error', code: s('code') ?? 'js', message: (s('message') ?? '').slice(0, 300) };
    default: return null;
  }
}

export function parseQr(text) {
  const o = obj(text); if (!o || contentOrNull(o, 't') !== 'qr') return null;
  return { t: 'qr', ok: contentOrNull(o, 'ok') === 'true', reason: contentOrNull(o, 'reason') };
}

/**
 * Reconstitue UN fichier à partir des messages `file-*` (déjà décodés), comme Kotlin :
 * `streaming` = StreamingAssembler (ordre strict, PDF/exports du rendu) ; sinon FileAssembler (vue 3D, ordre libre).
 * Lève une Error si le flux est incohérent (Kotlin lèverait IllegalStateException). Base64 strict (java.util.Base64.getDecoder()).
 */
export function assemble(msgs, { streaming = true } = {}) {
  const files = []; let begin = null; let next = 0; const parts = new Map();
  const dec = (b64) => { if (!/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(b64)) throw new Error('base64 invalide (Kotlin Base64.getDecoder() lèverait)'); return Buffer.from(b64, 'base64'); };
  for (const m of msgs) {
    if (m.t === 'file-begin') { if (streaming && begin) throw new Error('fichier déjà en cours'); begin = m; next = 0; parts.clear(); }
    else if (m.t === 'file-chunk') {
      if (!begin || begin.id !== m.id) throw new Error('tronçon sans début');
      if (streaming) { if (m.index !== next || m.index >= begin.chunks) throw new Error(`tronçon hors ordre (${m.index}, attendu ${next})`); next++; }
      else if (m.index < 0 || m.index >= begin.chunks) throw new Error('tronçon hors bornes');
      parts.set(m.index, dec(m.b64));
    } else if (m.t === 'file-end') {
      if (!begin || begin.id !== m.id) throw new Error('fin sans début');
      const bufs = [];
      for (let k = 0; k < begin.chunks; k++) { if (!parts.has(k)) throw new Error(`tronçon ${k} manquant`); bufs.push(parts.get(k)); }
      files.push({ name: begin.name, mime: begin.mime, chunks: begin.chunks, bytes: Buffer.concat(bufs) });
      begin = null; parts.clear();
    }
  }
  if (begin) throw new Error('fichier inachevé (file-end manquant)');
  return files;
}
