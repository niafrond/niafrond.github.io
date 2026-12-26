// Lecture (ZIP / ZIP64, entrées stockées ou deflate) et écriture (stockées) d'archives.

const view = async (file, from, to) => new DataView(await file.slice(from, to).arrayBuffer());

/** Liste les fichiers d'un ZIP sans le charger en mémoire : [{ path, size, open }]. */
export async function readZip(file) {
  const tailAt = Math.max(0, file.size - 65557 - 20), tail = await view(file, tailAt, file.size);
  let p = tail.byteLength - 22;
  while (p >= 0 && tail.getUint32(p, true) !== 0x06054b50) p--;
  if (p < 0) throw new Error('archive ZIP illisible ou incomplète');
  let count = tail.getUint16(p + 10, true), size = tail.getUint32(p + 12, true), at = tail.getUint32(p + 16, true);
  const big = (v, o) => Number(v.getBigUint64(o, true));
  if (p >= 20 && tail.getUint32(p - 20, true) === 0x07064b50) {
    const end = big(tail, p - 12), e = await view(file, end, end + 56);
    count = big(e, 32); size = big(e, 40); at = big(e, 48);
  }
  const dir = await view(file, at, at + size), utf8 = new TextDecoder(), entries = [];
  for (let q = 0, i = 0; i < count; i++) {
    if (dir.getUint32(q, true) !== 0x02014b50) throw new Error('archive ZIP illisible ou incomplète');
    const flags = dir.getUint16(q + 8, true), method = dir.getUint16(q + 10, true);
    let packed = dir.getUint32(q + 20, true), full = dir.getUint32(q + 24, true), head = dir.getUint32(q + 42, true);
    const nl = dir.getUint16(q + 28, true), xl = dir.getUint16(q + 30, true), cl = dir.getUint16(q + 32, true);
    const path = utf8.decode(new Uint8Array(dir.buffer, q + 46, nl));
    for (let x = q + 46 + nl; x < q + 46 + nl + xl; x += 4 + dir.getUint16(x + 2, true)) {
      if (dir.getUint16(x, true) !== 1) continue;
      let y = x + 4;
      if (full === 0xffffffff) { full = big(dir, y); y += 8; }
      if (packed === 0xffffffff) { packed = big(dir, y); y += 8; }
      if (head === 0xffffffff) head = big(dir, y);
    }
    q += 46 + nl + xl + cl;
    if (path.endsWith('/')) continue;
    const pos = head, len = packed, total = full;
    entries.push({
      path, size: total,
      async open() {
        if (flags & 1 || (method !== 0 && method !== 8)) throw new Error('archive protégée ou compression inconnue');
        const h = await view(file, pos, pos + 30);
        const start = pos + 30 + h.getUint16(26, true) + h.getUint16(28, true);
        const raw = file.slice(start, start + len);
        const blob = method === 0 ? raw
          : await new Response(raw.stream().pipeThrough(new DecompressionStream('deflate-raw'))).blob();
        if (blob.size !== total) throw new Error('fichier incomplet dans le ZIP');
        return blob;
      },
    });
  }
  return entries;
}

const CRC = new Uint32Array(256).map((_, i) => {
  let c = i;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c;
});
export function crc32(d) {
  let c = -1;
  for (let i = 0; i < d.length; i++) c = CRC[(c ^ d[i]) & 255] ^ (c >>> 8);
  return (c ^ -1) >>> 0;
}

/** Assemble un ZIP (< 4 Go) à partir de [{ name, blob, crc }]. */
export function writeZip(files) {
  const parts = [], dir = [], now = new Date();
  const time = (now.getHours() << 11) | (now.getMinutes() << 5) | (now.getSeconds() >> 1);
  const day = ((now.getFullYear() - 1980) << 9) | ((now.getMonth() + 1) << 5) | now.getDate();
  let at = 0, dirSize = 0;
  for (const { name, blob, crc } of files) {
    const n = new TextEncoder().encode(name);
    const common = (v, o) => {
      v.setUint16(o, 20, true); v.setUint16(o + 2, 0x800, true); v.setUint16(o + 6, time, true);
      v.setUint16(o + 8, day, true); v.setUint32(o + 10, crc, true); v.setUint32(o + 14, blob.size, true);
      v.setUint32(o + 18, blob.size, true); v.setUint16(o + 22, n.length, true);
    };
    const l = new DataView(new ArrayBuffer(30)), c = new DataView(new ArrayBuffer(46));
    l.setUint32(0, 0x04034b50, true); common(l, 4);
    c.setUint32(0, 0x02014b50, true); c.setUint16(4, 20, true); common(c, 6); c.setUint32(42, at, true);
    parts.push(l, n, blob);
    dir.push(c, n);
    at += 30 + n.length + blob.size;
    dirSize += 46 + n.length;
  }
  const e = new DataView(new ArrayBuffer(22));
  e.setUint32(0, 0x06054b50, true); e.setUint16(8, files.length, true); e.setUint16(10, files.length, true);
  e.setUint32(12, dirSize, true); e.setUint32(16, at, true);
  return new Blob([...parts, ...dir, e], { type: 'application/zip' });
}
