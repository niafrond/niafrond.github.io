// Contrôles d'un PDF produit par la page hôte : structure brute + outils poppler s'ils sont installés (pdfinfo, pdftotext, pdftoppm…).
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';

const has = (bin) => { try { execFileSync(bin, ['-v'], { stdio: 'ignore' }); return true; } catch (e) { return e.code !== 'ENOENT'; } };
export const TOOLS = { pdfinfo: has('pdfinfo'), pdftotext: has('pdftotext'), pdftoppm: has('pdftoppm'), pdfimages: has('pdfimages'), qpdf: has('qpdf') };

export function inspect(bytes, name = 'x.pdf') {
  const text = bytes.toString('latin1');
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'webhosts-pdf-'));
  const file = path.join(dir, name); fs.writeFileSync(file, bytes);
  if (process.env.WEBHOSTS_KEEP) { fs.mkdirSync(path.join(path.dirname(new URL(import.meta.url).pathname), '../out'), { recursive: true }); fs.copyFileSync(file, path.join(path.dirname(new URL(import.meta.url).pathname), '../out', name)); }
  const r = { file, size: bytes.length, header: text.slice(0, 8), eof: /%%EOF\s*$/.test(text.slice(-32)), text };
  r.ocg = /\/OCProperties/.test(text); r.outlines = /\/Outlines/.test(text) && /\/Type\s*\/Outlines/.test(text);
  r.links = (text.match(/\/Subtype\s*\/Link/g) || []).length;
  r.ocgCount = (text.match(/\/Type\s*\/OCG/g) || []).length;
  r.imagesXObj = (text.match(/\/Subtype\s*\/Image/g) || []).length;
  r.countDecl = Number(/\/Type\s*\/Pages[^>]*?\/Count\s+(\d+)/.exec(text)?.[1] || /\/Count\s+(\d+)[^>]*?\/Type\s*\/Pages/.exec(text)?.[1] || 0);
  if (TOOLS.pdfinfo) {
    r.info = execFileSync('pdfinfo', ['-f', '1', '-l', '9999', file], { encoding: 'utf8' });
    r.pages = Number(/Pages:\s+(\d+)/.exec(r.info)[1]);
    r.sizes = [...r.info.matchAll(/Page\s+\d+ size:\s+([\d.]+) x ([\d.]+) pts/g)].map((m) => [Number(m[1]), Number(m[2])]);
    r.title = /Title:\s+(.*)/.exec(r.info)?.[1];
  }
  if (TOOLS.pdfimages) { const rows = execFileSync('pdfimages', ['-list', file], { encoding: 'utf8' }).split('\n').slice(2).filter(Boolean).map((l) => l.trim().split(/\s+/)); r.photos = rows.filter((c) => c[2] === 'image' && Number(c[3]) <= 128 && Number(c[4]) <= 128).length; r.bigImages = rows.filter((c) => c[2] === 'image' && Number(c[3]) > 128).length; }
  if (TOOLS.pdftotext) r.plain = execFileSync('pdftotext', ['-layout', file, '-'], { encoding: 'utf8', maxBuffer: 64 << 20 });
  r.stderr = '';
  return r;
}

/** Rend la page n en PNG (poppler) et renvoie { w, h, nonWhite } (part de pixels non blancs, 0..1). */
export function rasterPage(file, n = 1, dpi = 40) {
  if (!TOOLS.pdftoppm) return null;
  const out = file.replace(/\.pdf$/, `-p${n}`);
  execFileSync('pdftoppm', ['-png', '-r', String(dpi), '-f', String(n), '-l', String(n), '-singlefile', file, out]);
  const png = fs.readFileSync(`${out}.png`);
  return { png, w: png.readUInt32BE(16), h: png.readUInt32BE(20), path: `${out}.png` };
}
export const cleanup = (r) => { try { fs.rmSync(path.dirname(r.file), { recursive: true, force: true }); } catch { /* ok */ } };
