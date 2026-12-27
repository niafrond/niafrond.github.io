import { plan, advise, fmtSize, fmtDuration, fmtDef } from './core.js';
import { engine, isApp } from './native.js';

const $ = id => document.getElementById(id);
const el = (tag, cls, text) => {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text != null) e.textContent = text;
  return e;
};
const plural = (n, one, many) => `${n} ${n > 1 ? many : one}`;
const LEVELS = ['Qualité préservée', 'Légère perte', 'Forte perte'];
const DEF_LABELS = { auto: 'Auto', orig: 'Originale', 1080: '1080p', 720: '720p' };

let videos = [], jobs = [], thumbs = {}, already = [];
let def = 'auto', touched = false, hevc = true;
let startedAt = 0, finished = false;

const show = view => { $('app').dataset.view = view; scrollTo(0, 0); };
const reduction = () => Number($('slider').value);
const planOf = v => plan(v, reduction(), def, hevc);

let toastTimer;
function toast(text, label, action) {
  $('toast').replaceChildren(el('span', '', text));
  if (action) {
    const b = el('button', '', label);
    b.onclick = () => { $('toast').hidden = true; action(); };
    $('toast').append(b);
  }
  $('toast').hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { $('toast').hidden = true; }, action ? 9000 : 4500);
}

function thumbEl(id) {
  const src = thumbs[id];
  const e = el(src ? 'img' : 'div', 'thumb');
  if (src) { e.src = src; e.alt = ''; }
  return e;
}

// ── Réglage ──
function renderEdit() {
  if (!videos.length) return show('home');
  if (!touched) $('slider').value = advise(videos, def, hevc) ?? 10;
  const r = reduction();
  $('slider').style.setProperty('--v', (r - 10) / 80 * 100 + '%');
  $('slider').setAttribute('aria-valuetext', `moins ${r} %`);

  const plans = videos.map(planOf);
  const before = videos.reduce((s, v) => s + v.size, 0);
  const after = plans.reduce((s, p) => s + p.outSize, 0);
  $('gain').textContent = fmtSize(before - after);
  $('sizes').textContent = `${fmtSize(before)} → ${fmtSize(after)}`;
  $('rate').textContent = `−${r} %`;
  $('count').textContent = videos.length;
  $('go').textContent = `Compresser ${plural(videos.length, 'vidéo', 'vidéos')}`;
  for (const b of $('defs').children) b.setAttribute('aria-pressed', b.dataset.def === def);

  const risky = plans.filter(p => p.level === 2).length;
  const advice = advise(videos, def, hevc);
  $('warn').hidden = !risky;
  if (risky) {
    $('warn').querySelector('b').textContent = 'Risque de forte perte de qualité';
    $('warn').querySelector('p').textContent =
      `${plural(risky, 'vidéo sera', 'vidéos seront')} nettement moins ${risky > 1 ? 'belles' : 'belle'} à −${r} % : image floue ou en gros carrés.`;
    $('use-advice').hidden = advice == null;
    $('use-advice').textContent = `Passer à −${advice} %`;
    $('drop-risky').hidden = risky === videos.length;
    $('drop-risky').textContent = risky > 1 ? `Retirer ces ${risky} vidéos` : 'Retirer cette vidéo';
  }

  $('videos').replaceChildren(...videos.map((v, i) => {
    const p = plans[i], li = el('li'), text = el('div', 'text');
    const from = fmtDef(v.width, v.height);
    text.append(
      el('div', 'name', v.name),
      el('div', 'meta', `${fmtDuration(v.duration)} · ${p.scaled ? `${from} → ${fmtDef(p.width, p.height)}` : from}`),
      el('div', 'meta', `${fmtSize(v.size)} → ${fmtSize(p.outSize)}`),
      el('div', 'pill l' + p.level, LEVELS[p.level]));
    const x = el('button');
    x.setAttribute('aria-label', `Retirer ${v.name}`);
    x.innerHTML = '<svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6L6 18"/></svg>';
    x.onclick = () => { videos = videos.filter(o => o !== v); renderEdit(); };
    li.append(thumbEl(v.id), text, x);
    return li;
  }));
}

async function pick() {
  $('pick').disabled = $('add').disabled = true;
  already = [];
  try {
    const { failed } = await engine.pick();
    const notes = [];
    if (already.length) notes.push(plural(already.length, 'vidéo déjà allégée ignorée', 'vidéos déjà allégées ignorées') + '.');
    if (failed) notes.push(plural(failed, 'fichier illisible ignoré', 'fichiers illisibles ignorés') + '.');
    const list = already;
    if (notes.length) toast(notes.join(' '), 'Ajouter quand même', list.length ? () => list.forEach(addVideo) : null);
  } catch (e) {
    toast(e.message || 'Impossible d’ouvrir le sélecteur.');
  } finally {
    $('pick').disabled = $('add').disabled = false;
  }
}

function useAdvice() {
  $('slider').value = advise(videos, def, hevc);
  touched = true;
  renderEdit();
}

function askStart() {
  const risky = videos.filter(v => planOf(v).level === 2).length;
  if (!risky) return start();
  const advice = advise(videos, def, hevc);
  $('confirm-text').textContent =
    `À −${reduction()} %, ${plural(risky, 'vidéo perdra', 'vidéos perdront')} beaucoup en netteté. Une vidéo compressée ne retrouve jamais sa qualité d’origine.`;
  $('confirm-advice').hidden = advice == null;
  $('confirm-advice').textContent = `Passer à −${advice} %`;
  $('confirm').showModal();
}

// ── Compression ──
async function start() {
  const list = videos.map(v => {
    const p = planOf(v);
    return {
      id: v.id, uri: v.uri, name: v.name, size: v.size, duration: v.duration, date: v.date || 0,
      height: p.scaled ? p.height : 0, bitrate: p.bitrate, target: p.outSize,
    };
  });
  $('go').disabled = true;
  try {
    await engine.start({ jobs: list });
    jobs = list.map(j => ({ ...j, status: 'waiting', progress: 0 }));
    startedAt = Date.now();
    finished = false;
    show('run');
    renderRun();
  } catch (e) {
    toast(e.message || 'La compression n’a pas pu démarrer.');
  } finally {
    $('go').disabled = false;
  }
}

const isOver = j => !['waiting', 'running', 'saving'].includes(j.status);

function jobRow(j) {
  const li = el('li'), text = el('div', 'text');
  text.append(el('div', 'name', j.name));
  const line = (cls, t) => text.append(el('div', cls, t));
  if (j.status === 'done') {
    line('meta', `${fmtSize(j.size)} → ${fmtSize(j.outSize)}`);
    line('pill l0', `${fmtSize(j.size - j.outSize)} gagnés`);
  } else if (j.status === 'useless') line('meta', 'Déjà bien compressée : original gardé.');
  else if (j.status === 'cancelled') line('meta', 'Arrêtée.');
  else if (j.status === 'error') line('pill l2', j.error || 'Échec de la compression.');
  else if (j.status === 'saving') line('meta', 'Enregistrement…');
  else if (j.status === 'running') {
    line('meta', `${Math.round(j.progress)} %`);
    const m = el('div', 'mini'), u = el('u');
    u.style.width = j.progress + '%';
    m.append(u);
    text.append(m);
  } else line('meta', 'En attente');
  li.append(thumbEl(j.id), text);
  if (j.status === 'done') {
    const b = el('button', 'see', 'Voir');
    b.setAttribute('aria-label', `Voir ${j.name}`);
    b.onclick = () => engine.open({ uri: j.out }).catch(e => toast(e.message));
    li.append(b);
  }
  return li;
}

function renderRun() {
  const done = jobs.filter(j => j.status === 'done');
  const total = jobs.reduce((s, j) => s + j.duration, 0) || 1;
  const work = jobs.reduce((s, j) => s + j.duration * (isOver(j) ? 1 : j.progress / 100), 0) / total;
  $('cancel').hidden = finished;
  $('again').hidden = !finished;
  if (finished) {
    $('run-title').textContent = 'Terminé';
    $('run-label').textContent = 'Espace gagné sur les copies';
    $('run-main').textContent = fmtSize(done.reduce((s, j) => s + j.size - j.outSize, 0));
    $('run-sub').textContent = done.length
      ? `${plural(done.length, 'vidéo enregistrée', 'vidéos enregistrées')} dans Movies/Allège vidéos. Les originaux sont toujours là : supprimez-les pour libérer la place.`
      : 'Aucune vidéo enregistrée.';
  } else {
    $('run-title').textContent = 'Compression en cours';
    $('run-label').textContent = `${jobs.filter(isOver).length} sur ${jobs.length}`;
    $('run-main').textContent = `${Math.floor(work * 100)} %`;
    const elapsed = (Date.now() - startedAt) / 1000;
    const left = work > 0.03 && elapsed > 4 ? elapsed / work * (1 - work) : 0;
    $('run-sub').textContent = !left ? 'Vous pouvez quitter l’application, la compression continue.'
      : left < 60 ? 'Moins d’une minute restante' : `Environ ${Math.round(left / 60)} min restantes`;
  }
  $('run-bar').style.width = (finished ? 100 : work * 100) + '%';
  $('jobs').replaceChildren(...jobs.map(jobRow));
}

/** Resynchronise l'écran avec le moteur, qui continue quand l'application est fermée. */
async function sync() {
  const s = await engine.state();
  if (!s.jobs.length) return false;
  jobs = s.jobs;
  startedAt = s.startedAt || startedAt || Date.now();
  finished = !s.running;
  renderRun();
  return true;
}

function addVideo(v) {
  if (videos.some(o => o.uri === v.uri)) return;
  if (v.thumb) thumbs[v.id] = v.thumb;
  videos.push(v);
  if ($('app').dataset.view !== 'edit') show('edit');
  renderEdit();
}
engine.addListener('video', v => {
  if (!v.already) addVideo(v);
  else if (!videos.some(o => o.uri === v.uri)) already.push(v);
});
engine.addListener('job', j => {
  const cur = jobs.find(o => o.id === j.id);
  if (!cur) return;
  Object.assign(cur, j);
  renderRun();
});
engine.addListener('finished', () => { finished = true; renderRun(); });

for (const d of ['auto', 'orig', '1080', '720']) {
  const b = el('button', '', DEF_LABELS[d]);
  b.dataset.def = d;
  b.onclick = () => { def = d; renderEdit(); };
  $('defs').append(b);
}
$('pick').onclick = $('add').onclick = pick;
$('back').onclick = () => { videos = []; touched = false; show('home'); };
$('slider').oninput = () => { touched = true; renderEdit(); };
$('use-advice').onclick = useAdvice;
$('drop-risky').onclick = () => { videos = videos.filter(v => planOf(v).level < 2); touched = true; renderEdit(); };
$('go').onclick = askStart;
$('confirm-advice').onclick = () => { $('confirm').close(); useAdvice(); };
$('confirm-go').onclick = () => { $('confirm').close(); start(); };
$('confirm-no').onclick = () => $('confirm').close();
$('cancel').onclick = () => engine.cancel();
$('again').onclick = async () => { await engine.clear(); jobs = []; videos = []; thumbs = {}; touched = false; show('home'); };

if (!isApp) {
  $('demo').hidden = $('apk').hidden = false;
  $('pick').textContent = 'Essayer la démonstration';
}
engine.info().then(i => { hevc = i.hevc; if (videos.length) renderEdit(); });
sync().then(active => { if (active) show('run'); });
document.addEventListener('visibilitychange', () => {
  if (!document.hidden && $('app').dataset.view === 'run') sync();
});
