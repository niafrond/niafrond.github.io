import { optimise, Unsupported } from './jpeg.js';
import { photoDate } from './meta.js';
import { crc32 } from './zip.js';
import initPng, { optimise as optimisePng } from './vendor/oxipng/squoosh_oxipng.js';

let png;

async function pixels(bytes) {
  const bmp = await createImageBitmap(new Blob([bytes], { type: 'image/png' }));
  const c = new OffscreenCanvas(bmp.width, bmp.height), g = c.getContext('2d', { willReadFrequently: true });
  g.drawImage(bmp, 0, 0);
  bmp.close();
  return g.getImageData(0, 0, c.width, c.height);
}

function hasChunk(d, name) {
  const v = new DataView(d.buffer, d.byteOffset, d.byteLength);
  for (let p = 8; p + 8 < d.length; p += 12 + v.getUint32(p)) {
    if (String.fromCharCode(...d.subarray(p + 4, p + 8)) === name) return true;
  }
  return false;
}

async function lighterPng(d) {
  if (hasChunk(d, 'acTL')) throw new Unsupported('image animée');
  await (png ??= initPng());
  const out = optimisePng(d, 2, false, false);
  if (out.length >= d.length) return null;
  const a = await pixels(d), b = await pixels(out);
  const x = new Uint32Array(a.data.buffer), y = new Uint32Array(b.data.buffer);
  if (a.width !== b.width || x.length !== y.length || x.some((v, i) => v !== y[i])) throw new Unsupported('vérification échouée');
  return out;
}

onmessage = async ({ data: blob }) => {
  let date = null;
  try {
    const d = new Uint8Array(await blob.arrayBuffer());
    const isPng = d[0] === 0x89 && d[1] === 0x50;
    if (!isPng && !(d[0] === 0xff && d[1] === 0xd8)) throw new Unsupported('format non pris en charge');
    date = photoDate(d);
    const out = isPng ? await lighterPng(d) : optimise(d);
    postMessage(out
      ? { date, blob: new Blob([out], { type: isPng ? 'image/png' : 'image/jpeg' }), crc: crc32(out) }
      : { date });
  } catch (e) {
    postMessage({ date, error: e instanceof Unsupported ? e.message : 'fichier illisible' });
  }
};
