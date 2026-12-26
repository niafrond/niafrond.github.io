// Date de prise de vue lue dans l'EXIF (JPEG ou PNG).

function tiffDate(d) {
  const v = new DataView(d.buffer, d.byteOffset, d.byteLength);
  const le = v.getUint16(0) === 0x4949;
  const find = (ifd, tag) => {
    const n = v.getUint16(ifd, le);
    for (let i = 0; i < n; i++) if (v.getUint16(ifd + 2 + i * 12, le) === tag) return ifd + 2 + i * 12;
    return 0;
  };
  const text = (e) => String.fromCharCode(...d.subarray(v.getUint32(e + 8, le), v.getUint32(e + 8, le) + 19));
  const root = v.getUint32(4, le), sub = find(root, 0x8769);
  const exif = sub ? v.getUint32(sub + 8, le) : 0;
  const e = (exif && (find(exif, 0x9003) || find(exif, 0x9004))) || find(root, 0x0132);
  const m = e && /^(\d{4}):(\d\d):(\d\d)/.exec(text(e));
  return m && +m[1] > 1900 && +m[2] ? `${m[1]}-${m[2]}-${m[3]}` : null;
}

/** 'AAAA-MM-JJ' ou null. */
export function photoDate(d) {
  try {
    const v = new DataView(d.buffer, d.byteOffset, d.byteLength);
    if (d[0] === 0xff) {
      for (let p = 2; d[p] === 0xff && d[p + 1] !== 0xda; p += 2 + v.getUint16(p + 2)) {
        if (d[p + 1] === 0xe1 && v.getUint32(p + 4) === 0x45786966) {
          return tiffDate(d.subarray(p + 10, p + 2 + v.getUint16(p + 2)));
        }
      }
    } else {
      for (let p = 8; p + 8 < d.length; p += 12 + v.getUint32(p)) {
        if (v.getUint32(p + 4) === 0x65584966) return tiffDate(d.subarray(p + 8, p + 8 + v.getUint32(p)));
      }
    }
  } catch { /* EXIF illisible : considéré comme sans date */ }
  return null;
}
