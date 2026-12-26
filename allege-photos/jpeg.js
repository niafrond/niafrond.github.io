// Réécriture JPEG sans perte : les coefficients DCT quantifiés sont décodés puis
// recodés en progressif avec des tables de Huffman optimales (comme `jpegtran
// -progressive -optimize`). Aucun pixel n'est recalculé, toutes les métadonnées
// sont recopiées. Tout ce qui sort de l'ordinaire lève une erreur : l'appelant
// conserve alors l'original.

export class Unsupported extends Error {}
const no = (msg) => { throw new Unsupported(msg); };
const MAX_PIXELS = 120e6;

// ── Lecture ────────────────────────────────────────────────────────────────

class Bits {
  constructor(data, pos) { this.d = data; this.pos = pos; this.buf = 0; this.cnt = 0; this.pad = 0; }
  fill() {
    const d = this.d;
    while (this.cnt <= 24) {
      let b = 0;
      if (this.pos >= d.length) this.pad += 8;
      else {
        b = d[this.pos];
        if (b !== 0xff) this.pos++;
        else if (d[this.pos + 1] === 0) this.pos += 2;
        else { b = 0; this.pad += 8; } // marqueur : on ne le franchit pas
      }
      this.buf = (this.buf << 8) | b;
      this.cnt += 8;
    }
  }
  sym(table) {
    if (this.cnt < 16) this.fill();
    const e = table[(this.buf >>> (this.cnt - 16)) & 0xffff];
    if (e === 0) no('code Huffman invalide');
    this.cnt -= e & 31;
    return e >> 5;
  }
  get(n) {
    if (n === 0) return 0;
    if (this.cnt < n) this.fill();
    this.cnt -= n;
    return (this.buf >>> this.cnt) & ((1 << n) - 1);
  }
  signed(n) {
    if (n === 0) return 0;
    const v = this.get(n);
    return v < (1 << (n - 1)) ? v - (1 << n) + 1 : v;
  }
  // Fin de segment : des bits lus au-delà du marqueur signalent un fichier tronqué.
  end() {
    if (this.pad > this.cnt) no('données tronquées');
    this.buf = this.cnt = this.pad = 0;
  }
}

function lookup(counts, symbols) {
  const t = new Uint16Array(65536);
  let code = 0, k = 0;
  for (let len = 1; len <= 16; len++) {
    for (let i = 0; i < counts[len - 1]; i++) {
      const from = code << (16 - len), to = (code + 1) << (16 - len);
      if (to > 65536) no('table de Huffman invalide');
      t.fill((symbols[k++] << 5) | len, from, to);
      code++;
    }
    code <<= 1;
  }
  return t;
}

function readFrame(d, p, marker) {
  if (d[p] !== 8) no('profondeur non prise en charge');
  const height = (d[p + 1] << 8) | d[p + 2], width = (d[p + 3] << 8) | d[p + 4], n = d[p + 5];
  if (!height || !width) no('dimensions absentes');
  if (width * height > MAX_PIXELS) no('photo trop grande');
  if (n < 1 || n > 4) no('nombre de composantes');
  const comps = [];
  for (let i = 0; i < n; i++) {
    const q = p + 6 + i * 3;
    comps.push({ id: d[q], h: d[q + 1] >> 4, v: d[q + 1] & 15 });
  }
  const hmax = Math.max(...comps.map((c) => c.h)), vmax = Math.max(...comps.map((c) => c.v));
  if (comps.some((c) => c.h < 1 || c.h > 4 || c.v < 1 || c.v > 4)) no('échantillonnage');
  if (n > 1 && comps.reduce((s, c) => s + c.h * c.v, 0) > 10) no('échantillonnage');
  const mcusX = Math.ceil(width / (8 * hmax)), mcusY = Math.ceil(height / (8 * vmax));
  for (const c of comps) {
    c.bw = Math.ceil((width * c.h) / (8 * hmax));  // blocs réels
    c.bh = Math.ceil((height * c.v) / (8 * vmax));
    c.stride = mcusX * c.h;                        // blocs avec remplissage de MCU
    c.coef = new Int16Array(c.stride * mcusY * c.v * 64); // ordre zigzag
  }
  return { width, height, comps, mcusX, mcusY, progressive: marker === 0xc2 };
}

// Parcourt les blocs d'un balayage. `restart` est appelé tous les `ri` MCU.
function walk(f, comps, fn, ri = 0, restart = null) {
  let n = 0;
  if (comps.length === 1) {
    const c = comps[0];
    for (let y = 0; y < c.bh; y++) for (let x = 0; x < c.bw; x++) {
      if (ri && n && n % ri === 0) restart();
      fn(c, (y * c.stride + x) * 64);
      n++;
    }
    return;
  }
  for (let my = 0; my < f.mcusY; my++) for (let mx = 0; mx < f.mcusX; mx++) {
    if (ri && n && n % ri === 0) restart();
    for (const c of comps) for (let v = 0; v < c.v; v++) for (let h = 0; h < c.h; h++) {
      fn(c, ((my * c.v + v) * c.stride + mx * c.h + h) * 64);
    }
    n++;
  }
}

function readScan(d, pos, f, dc, ac, ri) {
  const n = d[pos], comps = [];
  for (let i = 0; i < n; i++) {
    const c = f.comps.find((x) => x.id === d[pos + 1 + i * 2]);
    if (!c || comps.includes(c)) no('balayage invalide');
    c.dc = dc[d[pos + 2 + i * 2] >> 4];
    c.ac = ac[d[pos + 2 + i * 2] & 15];
    c.pred = 0;
    comps.push(c);
  }
  if (!n) no('balayage invalide');
  let p = pos + 1 + n * 2;
  const ss = d[p], se = d[p + 1], ah = d[p + 2] >> 4, al = d[p + 2] & 15;
  p += 3;
  const b = new Bits(d, p);
  let eob = 0, fn;
  const need = (key) => { if (comps.some((c) => !c[key])) no('table de Huffman absente'); };

  if (!f.progressive) {
    need('dc'); need('ac');
    fn = (c, o) => {
      const q = c.coef;
      c.pred += b.signed(b.sym(c.dc));
      q[o] = c.pred;
      for (let k = 1; k < 64; k++) {
        const rs = b.sym(c.ac), s = rs & 15, r = rs >> 4;
        if (s === 0) { if (r < 15) break; k += 15; continue; }
        k += r;
        if (k > 63) no('coefficient hors bloc');
        q[o + k] = b.signed(s);
      }
    };
  } else if (ss === 0) {
    if (se !== 0) no('balayage invalide');
    if (ah === 0) {
      need('dc');
      fn = (c, o) => { c.pred += b.signed(b.sym(c.dc)); c.coef[o] = c.pred << al; };
    } else fn = (c, o) => { if (b.get(1)) c.coef[o] |= 1 << al; };
  } else {
    if (n !== 1 || se > 63 || ss > se) no('balayage invalide');
    need('ac');
    if (ah === 0) {
      fn = (c, o) => {
        if (eob > 0) { eob--; return; }
        for (let k = ss; k <= se; k++) {
          const rs = b.sym(c.ac), s = rs & 15, r = rs >> 4;
          if (s === 0) {
            if (r < 15) { eob = (1 << r) - 1 + b.get(r); break; }
            k += 15;
            continue;
          }
          k += r;
          if (k > 63) no('coefficient hors bloc');
          c.coef[o + k] = b.signed(s) * (1 << al);
        }
      };
    } else {
      const p1 = 1 << al;
      fn = (c, o) => {
        const q = c.coef;
        let k = ss;
        if (eob === 0) {
          for (; k <= se; k++) {
            const rs = b.sym(c.ac), s = rs & 15;
            let r = rs >> 4, val = 0;
            if (s) val = b.get(1) ? p1 : -p1;
            else if (r < 15) { eob = (1 << r) + b.get(r); break; }
            for (; k <= se; k++) {
              const x = q[o + k];
              if (x !== 0) { if (b.get(1)) q[o + k] = x + (x > 0 ? p1 : -p1); }
              else if (--r < 0) break;
            }
            if (val) { if (k > se) no('coefficient hors bloc'); q[o + k] = val; }
          }
        }
        if (eob > 0) {
          for (; k <= se; k++) {
            const x = q[o + k];
            if (x !== 0 && b.get(1)) q[o + k] = x + (x > 0 ? p1 : -p1);
          }
          eob--;
        }
      };
    }
  }

  walk(f, comps, fn, ri, () => {
    b.end();
    while (d[b.pos] === 0xff && d[b.pos + 1] === 0xff) b.pos++;
    if (d[b.pos] !== 0xff || d[b.pos + 1] < 0xd0 || d[b.pos + 1] > 0xd7) no('marqueur de reprise absent');
    b.pos += 2;
    eob = 0;
    for (const c of comps) c.pred = 0;
  });
  b.end();
  p = b.pos;
  while (p < d.length && !(d[p] === 0xff && d[p + 1] !== 0 && d[p + 1] !== 0xff && !(d[p + 1] >= 0xd0 && d[p + 1] <= 0xd7))) p++;
  return p;
}

/** Décode un JPEG jusqu'à ses coefficients. `end` = position juste après EOI. */
export function decode(d) {
  if (d[0] !== 0xff || d[1] !== 0xd8) no('pas un JPEG');
  const dc = [], ac = [], segments = [];
  let p = 2, frame = null, ri = 0, scans = 0;
  for (;;) {
    if (p + 1 >= d.length) no('fin de fichier inattendue');
    if (d[p] !== 0xff) no('structure inattendue');
    const m = d[p + 1];
    if (m === 0xff) { p++; continue; }
    if (m === 0xd9) { p += 2; break; }
    const len = (d[p + 2] << 8) | d[p + 3], s = p + 4, e = p + 2 + len;
    if (len < 2 || e > d.length) no('segment tronqué');
    if (m === 0xda) {
      if (!frame) no('image absente');
      p = readScan(d, s, frame, dc, ac, ri);
      scans++;
      continue;
    }
    if (m === 0xc4) {
      for (let q = s; q < e;) {
        const id = d[q], counts = d.subarray(q + 1, q + 17), n = counts.reduce((a, x) => a + x, 0);
        (id >> 4 ? ac : dc)[id & 15] = lookup(counts, d.subarray(q + 17, q + 17 + n));
        q += 17 + n;
      }
    } else if (m === 0xdd) ri = (d[s] << 8) | d[s + 1];
    else if (m >= 0xc0 && m <= 0xc2) {
      if (frame) no('plusieurs images');
      frame = readFrame(d, s, m);
      segments.push({ m, start: p, end: e });
    } else if (m === 0xdb || m === 0xfe || (m >= 0xe0 && m <= 0xef)) {
      if (scans) no('segment après le premier balayage');
      segments.push({ m, start: p, end: e });
    } else no('type de JPEG non pris en charge');
    p = e;
  }
  if (!scans) no('image absente');
  return { ...frame, segments, end: p };
}

// ── Écriture ───────────────────────────────────────────────────────────────

class TooBig extends Error {}

class Out {
  constructor(size) { this.a = new Uint8Array(size); this.n = 0; }
  bytes(src) {
    if (this.n + src.length > this.a.length) throw new TooBig();
    this.a.set(src, this.n);
    this.n += src.length;
  }
}

// Jeton 32 bits : table(1) symbole présent(1) symbole(8) nb bits(4) bits(16)
const HAS = 1 << 28, TABLE1 = 1 << 29;

class Tokens {
  constructor() { this.a = new Uint32Array(1 << 20); this.n = 0; }
  push(t) {
    if (this.n === this.a.length) {
      const b = new Uint32Array(this.a.length * 2);
      b.set(this.a);
      this.a = b;
    }
    this.a[this.n++] = t;
  }
}

// Algorithme de l'annexe K.2 (codes limités à 16 bits, code « tout à 1 » réservé).
function optimalTable(freqIn) {
  const freq = new Float64Array(257), size = new Uint8Array(257), next = new Int16Array(257).fill(-1);
  freq.set(freqIn);
  freq[256] = 1;
  for (;;) {
    let c1 = -1, c2 = -1, v = Infinity;
    for (let i = 0; i <= 256; i++) if (freq[i] && freq[i] <= v) { v = freq[i]; c1 = i; }
    v = Infinity;
    for (let i = 0; i <= 256; i++) if (freq[i] && freq[i] <= v && i !== c1) { v = freq[i]; c2 = i; }
    if (c2 < 0) break;
    freq[c1] += freq[c2];
    freq[c2] = 0;
    size[c1]++;
    while (next[c1] >= 0) { c1 = next[c1]; size[c1]++; }
    next[c1] = c2;
    size[c2]++;
    while (next[c2] >= 0) { c2 = next[c2]; size[c2]++; }
  }
  const bits = new Int32Array(258);
  for (let i = 0; i <= 256; i++) if (size[i]) bits[size[i]]++;
  for (let i = 257; i > 16; i--) {
    while (bits[i] > 0) {
      let j = i - 2;
      while (bits[j] === 0) j--;
      bits[i] -= 2; bits[i - 1]++; bits[j + 1] += 2; bits[j]--;
    }
  }
  let last = 16;
  while (bits[last] === 0) last--;
  bits[last]--;
  const symbols = [];
  for (let len = 1; len <= 257; len++) for (let s = 0; s < 256; s++) if (size[s] === len) symbols.push(s);
  const code = new Uint16Array(256), length = new Uint8Array(256);
  let c = 0, k = 0;
  for (let len = 1; len <= 16; len++) {
    for (let i = 0; i < bits[len]; i++) { code[symbols[k]] = c++; length[symbols[k++]] = len; }
    c <<= 1;
  }
  return { counts: bits.slice(1, 17), symbols, code, length };
}

const nbits = (x) => 32 - Math.clz32(x);

function scanTokens(f, { comps, ss, se, ah, al }) {
  const t = new Tokens();
  if (ss === 0) {
    const table = (c) => (c === f.comps[0] ? 0 : TABLE1);
    if (ah === 0) {
      for (const c of comps) c.pred = 0;
      walk(f, comps, (c, o) => {
        const v = c.coef[o] >> al, diff = v - c.pred, s = nbits(Math.abs(diff));
        c.pred = v;
        t.push(HAS | table(c) | (s << 20) | (s << 16) | ((diff < 0 ? diff - 1 : diff) & ((1 << s) - 1)));
      });
    } else walk(f, comps, (c, o) => t.push((1 << 16) | ((c.coef[o] >> al) & 1)));
    return t;
  }
  let run = 0;
  let held = [], own = [];
  const flush = () => {
    if (!run) return;
    const s = nbits(run) - 1;
    t.push(HAS | (s << 24) | (s << 16) | (run & ((1 << s) - 1)));
    run = 0;
    for (const x of held) t.push((1 << 16) | x);
    held = [];
  };
  const release = () => { for (const x of own) t.push((1 << 16) | x); own = []; };

  walk(f, comps, ah === 0
    ? (c, o) => {
      const q = c.coef;
      let r = 0;
      for (let k = ss; k <= se; k++) {
        const v = q[o + k], a = (v < 0 ? -v : v) >> al;
        if (a === 0) { r++; continue; }
        if (run) flush();
        while (r > 15) { t.push(HAS | (0xf0 << 20)); r -= 16; }
        const s = nbits(a);
        t.push(HAS | (((r << 4) | s) << 20) | (s << 16) | ((v < 0 ? ~a : a) & ((1 << s) - 1)));
        r = 0;
      }
      if (r > 0 && ++run === 0x7fff) flush();
    }
    : (c, o) => {
      const q = c.coef;
      let r = 0, lastNew = 0;
      for (let k = se; k >= ss; k--) {
        const v = q[o + k];
        if ((v < 0 ? -v : v) >> al === 1) { lastNew = k; break; }
      }
      for (let k = ss; k <= se; k++) {
        const v = q[o + k], a = (v < 0 ? -v : v) >> al;
        if (a === 0) { r++; continue; }
        while (r > 15 && k <= lastNew) { flush(); t.push(HAS | (0xf0 << 20)); r -= 16; release(); }
        if (a > 1) { own.push(a & 1); continue; }
        flush();
        t.push(HAS | (((r << 4) | 1) << 20) | (1 << 16) | (v < 0 ? 0 : 1));
        release();
        r = 0;
      }
      if (r > 0 || own.length) {
        run++;
        for (const x of own) held.push(x);
        own = [];
        if (run === 0x7fff || held.length > 900) flush();
      }
    });
  flush();
  return t;
}

function writeScan(out, f, scan) {
  const t = scanTokens(f, scan), a = t.a, n = t.n;
  const freq = [new Uint32Array(256), new Uint32Array(256)];
  for (let i = 0; i < n; i++) if (a[i] & HAS) freq[(a[i] >>> 29) & 1][(a[i] >>> 20) & 255]++;
  const tables = freq.map((q) => (q.some(Boolean) ? optimalTable(q) : null));
  tables.forEach((h, i) => {
    if (!h) return;
    const len = 19 + h.symbols.length;
    out.bytes([0xff, 0xc4, len >> 8, len & 255, (scan.ss ? 0x10 : 0) | i, ...h.counts, ...h.symbols]);
  });
  const cs = scan.comps;
  out.bytes([0xff, 0xda, 0, 6 + 2 * cs.length, cs.length,
    ...cs.flatMap((c) => [c.id, scan.ss === 0 && c !== f.comps[0] ? 0x10 : 0]),
    scan.ss, scan.se, (scan.ah << 4) | scan.al]);

  const o = out.a, max = o.length - 8;
  let pos = out.n, buf = 0, cnt = 0;
  const put = (v, l) => {
    buf = (buf << l) | v; cnt += l; // cnt ≤ 7 + 16
    while (cnt >= 8) {
      cnt -= 8;
      const b = (buf >>> cnt) & 255;
      o[pos++] = b;
      if (b === 255) o[pos++] = 0;
    }
  };
  for (let i = 0; i < n; i++) {
    if (pos > max) throw new TooBig();
    const x = a[i];
    if (x & HAS) {
      const h = tables[(x >>> 29) & 1], s = (x >>> 20) & 255;
      put(h.code[s], h.length[s]);
    }
    const l = (x >>> 16) & 15;
    if (l) put(x & 0xffff, l);
  }
  if (cnt) put((1 << (8 - cnt)) - 1, 8 - cnt);
  out.n = pos;
}

function script(f) {
  const all = f.comps, [y, cb, cr] = all;
  const s = (comps, ss, se, ah, al) => ({ comps, ss, se, ah, al });
  if (all.length === 3) {
    return [s(all, 0, 0, 0, 1), s([y], 1, 5, 0, 2), s([cr], 1, 63, 0, 1), s([cb], 1, 63, 0, 1),
      s([y], 6, 63, 0, 2), s([y], 1, 63, 2, 1), s(all, 0, 0, 1, 0),
      s([cr], 1, 63, 1, 0), s([cb], 1, 63, 1, 0), s([y], 1, 63, 1, 0)];
  }
  const each = (...a) => all.map((c) => s([c], ...a));
  return [s(all, 0, 0, 0, 1), ...each(1, 5, 0, 2), ...each(6, 63, 0, 2), ...each(1, 63, 2, 1),
    s(all, 0, 0, 1, 0), ...each(1, 63, 1, 0)];
}

// Index multi-images (MPF, utilisé par la HDR « Ultra HDR ») : ses décalages
// pointent vers des images placées après la principale, qui vient de rétrécir.
function patchMpf(a, base, end, { oldBase, oldTail, newTail }) {
  const v = new DataView(a.buffer, a.byteOffset, a.byteLength);
  const le = v.getUint16(base) === 0x4949;
  const u16 = (p) => { if (p + 2 > end) no('index MPF invalide'); return v.getUint16(p, le); };
  const u32 = (p) => { if (p + 4 > end) no('index MPF invalide'); return v.getUint32(p, le); };
  const ifd = base + u32(base + 4), n = u16(ifd);
  for (let i = 0; i < n; i++) {
    const e = ifd + 2 + i * 12;
    if (u16(e) !== 0xb002) continue;
    const count = u32(e + 4) / 16, list = base + u32(e + 8);
    for (let j = 0; j < count; j++) {
      const p = list + j * 16, size = u32(p + 4), off = u32(p + 8);
      if (off === 0) { if (size) v.setUint32(p + 4, size + newTail - oldTail, le); }
      else {
        if (oldBase + off < oldTail) no('index MPF inattendu');
        v.setUint32(p + 8, off + oldBase - oldTail + newTail - base, le);
      }
    }
  }
}

const isMpf = (d, s) => s.m === 0xe2 && d[s.start + 4] === 0x4d && d[s.start + 5] === 0x50 && d[s.start + 6] === 0x46 && d[s.start + 7] === 0;

function sameImage(a, b) {
  if (a.width !== b.width || a.height !== b.height || a.comps.length !== b.comps.length) return false;
  return a.comps.every((c, i) => {
    const e = b.comps[i];
    if (c.id !== e.id || c.h !== e.h || c.v !== e.v) return false;
    for (let y = 0; y < c.bh; y++) {
      const from = y * c.stride * 64, to = from + c.bw * 64;
      for (let k = from; k < to; k++) if (c.coef[k] !== e.coef[k]) return false;
    }
    return true;
  });
}

/**
 * Renvoie un JPEG plus léger strictement identique à l'image, ou `null` s'il n'y
 * a rien à gagner. Lève `Unsupported` si le fichier sort des cas maîtrisés.
 */
export function optimise(d) {
  const f = decode(d);
  const out = new Out(d.length);
  const mpf = [];
  try {
    out.bytes([0xff, 0xd8]);
    for (const s of f.segments) {
      if (isMpf(d, s)) mpf.push({ base: out.n + 8, end: out.n + s.end - s.start, oldBase: s.start + 8 });
      const at = out.n;
      out.bytes(d.subarray(s.start, s.end));
      if (s.m >= 0xc0 && s.m <= 0xc2) out.a[at + 1] = 0xc2;
    }
    for (const s of script(f)) writeScan(out, f, s);
    out.bytes([0xff, 0xd9]);
    const newTail = out.n;
    // Photo animée, carte HDR… : la suite du fichier est recopiée telle quelle.
    out.bytes(d.subarray(f.end));
    for (const m of mpf) patchMpf(out.a, m.base, m.end, { oldBase: m.oldBase, oldTail: f.end, newTail });
  } catch (e) {
    if (e instanceof TooBig) return null;
    throw e;
  }
  if (out.n >= d.length) return null;
  const result = out.a.slice(0, out.n);
  if (!sameImage(f, decode(result))) no('vérification échouée');
  return result;
}
