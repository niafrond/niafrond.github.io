// Calculs purs : débit visé, définition, risque de perte de qualité.
export const DEFS = ['auto', 'orig', '1080', '720'];
export const MIN_R = 10, MAX_R = 90, STEP = 5;

const HEVC_GAIN = 1.6;        // à qualité égale, le HEVC demande environ 1,6 fois moins de débit que le H.264
const GOOD_BPP = 0.065;       // bits par pixel d'une bonne qualité HEVC en 1080p à 30 images/s
const MIN_VIDEO_BPS = 150_000;
const EFFICIENT = /hevc|hvc|av01|av1|vp9|dolby/i;

const even = n => Math.max(2, Math.round(n / 2) * 2);
const fpsOf = v => (v.fps > 0 ? v.fps : 30);

/** Débit (HEVC équivalent) à partir duquel la perte ne se voit pas. */
function goodBps(px, fps) {
  return GOOD_BPP * (px / 2_073_600) ** -0.25 * (fps / 30) ** -0.35 * px * fps;
}

/** Résultat prévu pour une définition précise (petit côté en pixels, 0 = inchangée). */
function at(v, reduction, side, hevc) {
  const short = Math.min(v.width, v.height);
  const scale = side && side < short ? side / short : 1;
  const width = scale === 1 ? v.width : even(v.width * scale);
  const height = scale === 1 ? v.height : even(v.height * scale);
  const fps = fpsOf(v);
  const total = (v.size * 8 / v.duration) * (1 - reduction / 100);
  const bitrate = Math.max(MIN_VIDEO_BPS, Math.round(total - v.audioBps));
  const eq = hevc ? bitrate : bitrate / HEVC_GAIN;
  const q = eq / goodBps(width * height, fps);

  let level = q >= 1 ? 0 : q >= 0.5 ? 1 : 2;
  const srcBps = Math.max(1, v.size * 8 / v.duration - v.audioBps);
  const srcEq = EFFICIENT.test(v.codec) ? srcBps : srcBps / HEVC_GAIN;
  // Source déjà peu détaillée : garder un débit équivalent ne l'abîme guère plus.
  if (level === 2 && scale === 1 && eq >= srcEq) level = 1;
  if (scale <= 0.7) level = Math.max(level, 1);
  if (scale < 0.4) level = 2;

  const outSize = Math.min(v.size, Math.round((bitrate + v.audioBps) * v.duration / 8));
  return { width, height, bitrate, level, outSize, scaled: scale !== 1 };
}

/** level : 0 = invisible, 1 = légère, 2 = forte perte. */
export function plan(v, reduction, def = 'auto', hevc = true) {
  if (def === 'orig') return at(v, reduction, 0, hevc);
  if (def !== 'auto') return at(v, reduction, Number(def), hevc);
  return [0, 1080, 720].map(s => at(v, reduction, s, hevc)).reduce((a, b) => (b.level < a.level ? b : a));
}

/** Taux le plus fort qui reste sans perte visible pour toutes les vidéos, sinon sans forte perte, sinon null. */
export function advise(videos, def = 'auto', hevc = true) {
  if (!videos.length) return null;
  for (const max of [0, 1]) {
    for (let r = MAX_R; r >= MIN_R; r -= STEP) {
      if (videos.every(v => plan(v, r, def, hevc).level <= max)) return r;
    }
  }
  return null;
}

export function fmtSize(b) {
  const units = ['o', 'Ko', 'Mo', 'Go'];
  let i = 0;
  while (b >= 1000 && i < 3) { b /= 1000; i++; }
  const digits = i < 2 || b >= 100 ? 0 : i === 3 && b < 10 ? 2 : 1;
  return b.toLocaleString('fr-FR', { maximumFractionDigits: digits }) + ' ' + units[i];
}

export function fmtDuration(s) {
  s = Math.round(s);
  const p = n => String(n).padStart(2, '0');
  const h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60;
  return h ? `${h}:${p(m)}:${p(s % 60)}` : `${m}:${p(s % 60)}`;
}

export function fmtDef(w, h) {
  const s = Math.min(w, h);
  return s >= 2100 ? '4K' : `${s}p`;
}
