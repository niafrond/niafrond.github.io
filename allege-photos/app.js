import { readZip, writeZip } from './zip.js';

const $ = (id) => document.getElementById(id);
const PAGE = 100, ZIP_MAX = 1e9;
const embedded = window.self !== window.top;
const nf = (n, d = 0) => n.toLocaleString('fr-FR', { maximumFractionDigits: d });
const size = (n) => (n >= 1e9 ? `${nf(n / 1e9, 2)} Go` : n >= 1e6 ? `${nf(n / 1e6, 1)} Mo` : `${nf(n / 1e3)} ko`);
const plural = (n, one, many) => `${nf(n)} ${n > 1 ? many : one}`;

let items = [];      // { path, name, size, open, state: wait|run|done, blob, crc, date, error }
let queue = [], workers = [], tab = 'all', shown = PAGE, dirty = false, saving = false;

// ── Ajout de fichiers ──
const TREATED = /\.(jpe?g|png)$/i, IGNORED = /(^|\/)(\.|__MACOSX)|\.(json|html|txt|ini|db)$/i;

function add({ path, size: bytes, open }) {
  if (IGNORED.test(path)) return;
  const it = { path, name: path.split('/').pop(), size: bytes, open, state: 'wait' };
  if (TREATED.test(path)) queue.push(it);
  else { it.state = 'done'; it.error = 'HEIC, vidéo ou autre format : laissé tel quel'; }
  items.push(it);
}

async function addFiles(list) {
  $('message').textContent = 'Lecture des fichiers…';
  const problems = [], before = items.length;
  for (const { file, path } of list) {
    if (/\.zip$/i.test(file.name)) {
      try { (await readZip(file)).forEach(add); } catch (e) { problems.push(`${file.name} : ${e.message}`); }
    } else add({ path, size: file.size, open: async () => file });
  }
  if (items.length === before && !problems.length) problems.push('Aucune photo trouvée dans cette sélection.');
  $('message').textContent = problems.join(' ');
  if (items.length > before) stale();
  start();
  draw();
}

async function walkEntry(entry, out) {
  if (entry.isFile) {
    const file = await new Promise((ok, ko) => entry.file(ok, ko));
    out.push({ file, path: entry.fullPath.slice(1) });
  } else if (entry.isDirectory) {
    const r = entry.createReader();
    for (;;) {
      const batch = await new Promise((ok, ko) => r.readEntries(ok, ko));
      if (!batch.length) break;
      for (const e of batch) await walkEntry(e, out);
    }
  }
}

// La liste ne correspond plus au dossier enregistré : supprimer d'après elle serait risqué.
function stale() {
  if (!$('saved').textContent || embedded) return;
  $('saved').textContent = 'La liste a changé depuis le dernier enregistrement. Enregistrez à nouveau avant de supprimer des originaux.';
  dirty = true;
}

// ── Traitement en parallèle ──
const lanes = Math.max(1, Math.min(4, (navigator.hardwareConcurrency || 2) - 1, (navigator.deviceMemory || 4) >= 8 ? 4 : 2));

function run(worker, blob) {
  return new Promise((ok, ko) => {
    worker.onmessage = (e) => ok(e.data);
    worker.onerror = (e) => { e.preventDefault(); ko(new Error('mémoire insuffisante ou erreur interne')); };
    worker.stop = () => ko(new Error('arrêt'));
    worker.postMessage(blob);
  });
}

async function lane() {
  const make = () => { const w = new Worker(new URL('worker.js', import.meta.url), { type: 'module' }); workers.push(w); return w; };
  const drop = (w) => { w.terminate(); workers = workers.filter((x) => x !== w); };
  let w = make();
  while (queue.length) {
    const it = queue.shift();
    it.state = 'run';
    try {
      const r = await run(w, await it.open());
      Object.assign(it, r);
      if (r.blob) dirty = true;
    } catch (e) {
      it.error = e.message;
      drop(w);
      if (e.message === 'arrêt') { it.state = 'done'; it.error = 'Non traitée'; return; }
      w = make();
    }
    it.state = 'done';
    later();
  }
  drop(w);
  later();
}

let active = 0;
function start() {
  while (active < lanes && active < queue.length + workers.length) {
    active++;
    lane().finally(() => { active--; if (queue.length) start(); draw(); });
  }
}

function stop() {
  for (const it of queue) { it.state = 'done'; it.error = 'Non traitée'; }
  queue = [];
  for (const w of workers) w.stop?.();
  draw();
}

// ── Décision par photo : null = à remplacer, sinon la raison de garder l'original ──
function reason(it) {
  if (it.error) return it.error;
  if (!it.blob) return 'Déjà aussi légère que possible';
  if (100 * (1 - it.blob.size / it.size) < +$('min').value) return 'Gain sous le minimum choisi';
  if (!it.date && !$('undated').checked) return 'Sans date de prise de vue : Google Photos pourrait la ranger au mauvais jour';
  if (it.date && it.date < '2021-06-01' && $('skip-old').checked) return 'Prise avant juin 2021';
  return null;
}

// ── Affichage ──
let timer = 0;
function later() { timer ||= setTimeout(draw, 150); }

function draw() {
  clearTimeout(timer);
  timer = 0;
  $('results').hidden = !items.length;
  if (!items.length) return;
  const done = items.filter((i) => i.state === 'done');
  for (const it of done) it.why = reason(it);
  const swap = done.filter((i) => !i.why), keep = done.filter((i) => i.why);
  const before = swap.reduce((s, i) => s + i.size, 0), after = swap.reduce((s, i) => s + i.blob.size, 0);
  const busy = done.length < items.length;
  $('gain').textContent = swap.length ? `${size(before - after)} à gagner sur ${plural(swap.length, 'photo', 'photos')}`
    : busy ? 'Compression en cours' : 'Rien à remplacer dans ce lot';
  $('bars').hidden = !swap.length;
  $('before').textContent = size(before);
  $('after').textContent = size(after);
  $('bar-before').style.width = '100%';
  $('bar-after').style.width = `${before ? (100 * after) / before : 0}%`;
  $('progress').max = items.length;
  $('progress').value = done.length;
  $('count').textContent = busy ? `${nf(done.length)} sur ${nf(items.length)}` : `${plural(items.length, 'fichier examiné', 'fichiers examinés')}`;
  $('stop').hidden = !busy;
  $('save').disabled = busy || saving || !swap.length || embedded;
  if (embedded) $('saved').textContent = 'Aperçu : l’enregistrement ne fonctionne que sur le site, pas dans ce cadre.';
  const old = swap.filter((i) => i.date && i.date < '2021-06-01').length;
  $('old-note').hidden = !old;
  $('old-note').textContent = `${plural(old, 'photo date', 'photos datent')} d’avant juin 2021. Vérifiez dans Google Photos, avec le bouton Infos, qu’elles occupent bien de l’espace avant de les remplacer.`;

  const groups = { all: items, swap, keep }, names = { all: 'Tout', swap: 'À remplacer', keep: 'À garder' };
  for (const b of document.querySelectorAll('[data-tab]')) {
    b.textContent = `${names[b.dataset.tab]} (${nf(groups[b.dataset.tab].length)})`;
    b.setAttribute('aria-pressed', b.dataset.tab === tab);
  }
  $('copy').hidden = tab === 'all' || !groups[tab].length;
  const rows = groups[tab];
  $('list').replaceChildren(...rows.slice(0, shown).map((it) => {
    const li = document.createElement('li');
    const cell = (tag, text, cls) => { const e = document.createElement(tag); e.textContent = text; if (cls) e.className = cls; li.append(e); };
    cell('span', it.name);
    const lighter = it.state === 'done' && it.blob;
    cell('span', lighter ? `${size(it.size)} → ${size(it.blob.size)}` : size(it.size), 'size');
    cell('span', lighter ? `−${nf(100 * (1 - it.blob.size / it.size), 1)} %` : '', 'pct');
    if (it.state !== 'done') cell('small', it.state === 'run' ? 'En cours…' : 'En attente');
    else if (it.why) cell('small', `À garder. ${it.why[0].toUpperCase()}${it.why.slice(1)}`);
    return li;
  }));
  $('more').hidden = rows.length <= shown;
}

// ── Enregistrement ──
function uniqueNames(list) {
  const used = new Set();
  return list.map((it) => {
    const dot = it.name.lastIndexOf('.');
    let name = it.name;
    for (let n = 2; used.has(name.toLowerCase()); n++) name = `${it.name.slice(0, dot)} (${n})${it.name.slice(dot)}`;
    used.add(name.toLowerCase());
    return { name, blob: it.blob, crc: it.crc };
  });
}

async function save() {
  const files = uniqueNames(items.filter((i) => i.state === 'done' && !i.why));
  const d = new Date(), z = (n) => String(n).padStart(2, '0');
  const base = `photos-allegees-${d.getFullYear()}${z(d.getMonth() + 1)}${z(d.getDate())}-${z(d.getHours())}${z(d.getMinutes())}${z(d.getSeconds())}`;
  saving = true;
  try {
    if (window.showDirectoryPicker) {
      const root = await window.showDirectoryPicker({ mode: 'readwrite' });
      $('save').disabled = true;
      const dir = await root.getDirectoryHandle(base, { create: true });
      for (const [i, f] of files.entries()) {
        const w = await (await dir.getFileHandle(f.name, { create: true })).createWritable();
        await w.write(f.blob);
        await w.close();
        $('saved').textContent = `Enregistrement : ${nf(i + 1)} sur ${nf(files.length)}`;
      }
      $('saved').textContent = `${plural(files.length, 'photo enregistrée', 'photos enregistrées')} dans le dossier « ${base} ».`;
    } else {
      const lots = [[]];
      let total = 0;
      for (const f of files) {
        if (total && (total + f.blob.size > ZIP_MAX || lots.at(-1).length >= 60000)) { lots.push([]); total = 0; }
        lots.at(-1).push(f);
        total += f.blob.size;
      }
      for (const [i, lot] of lots.entries()) {
        const a = document.createElement('a'), url = URL.createObjectURL(writeZip(lot));
        a.href = url;
        a.download = `${base}${lots.length > 1 ? `-${i + 1}` : ''}.zip`;
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 600000);
        await new Promise((r) => setTimeout(r, 800));
      }
      $('saved').textContent = `${plural(lots.length, 'ZIP envoyé', 'ZIP envoyés')} vers vos téléchargements. Décompressez avant de renvoyer les photos.`;
    }
    dirty = false;
  } catch (e) {
    $('saved').textContent = e.name === 'AbortError' ? '' : `Enregistrement interrompu (${e.message}). Ne supprimez aucun original et recommencez.`;
  }
  saving = false;
  draw();
}

// ── Commandes ──
$('pick').onclick = () => $('files').click();
$('pick-dir').onclick = () => $('dir').click();
for (const id of ['files', 'dir']) {
  $(id).onchange = (e) => {
    const list = [...e.target.files].map((file) => ({ file, path: file.webkitRelativePath || file.name }));
    e.target.value = '';
    addFiles(list);
  };
}
addEventListener('dragover', (e) => { e.preventDefault(); $('drop').classList.add('over'); });
addEventListener('dragleave', (e) => { if (!e.relatedTarget) $('drop').classList.remove('over'); });
addEventListener('drop', async (e) => {
  e.preventDefault();
  $('drop').classList.remove('over');
  const entries = [...e.dataTransfer.items].map((i) => i.webkitGetAsEntry?.()).filter(Boolean), out = [];
  try {
    for (const x of entries) await walkEntry(x, out);
  } catch { $('message').textContent = 'Un des éléments déposés est illisible.'; return; }
  addFiles(out);
});
$('stop').onclick = stop;
$('save').onclick = save;
$('clear').onclick = () => {
  if (dirty && !embedded && !confirm('Des photos allégées ne sont pas enregistrées. Vider la liste ?')) return;
  stop();
  items = [];
  dirty = false;
  shown = PAGE;
  $('saved').textContent = $('message').textContent = '';
  draw();
};
$('more').onclick = () => { shown += PAGE; draw(); };
$('copy').onclick = async () => {
  const names = items.filter((i) => i.state === 'done' && (tab === 'keep') === !!i.why).map((i) => i.name).join('\n');
  try { await navigator.clipboard.writeText(names); $('copy').textContent = 'Noms copiés'; } catch { $('copy').textContent = 'Copie refusée'; }
  setTimeout(() => { $('copy').textContent = 'Copier les noms'; }, 2000);
};
for (const b of document.querySelectorAll('[data-tab]')) b.onclick = () => { tab = b.dataset.tab; shown = PAGE; draw(); };

const KEY = 'allege-photos:v1';
try {
  const s = JSON.parse(localStorage.getItem(KEY)) || {};
  if (['0', '3', '5', '10'].includes(s.min)) $('min').value = s.min;
  $('undated').checked = !!s.undated;
  $('skip-old').checked = !!s.old;
} catch { /* réglages par défaut */ }
for (const id of ['min', 'undated', 'skip-old']) {
  $(id).onchange = () => {
    try { localStorage.setItem(KEY, JSON.stringify({ min: $('min').value, undated: $('undated').checked, old: $('skip-old').checked })); } catch { /* facultatif */ }
    stale();
    draw();
  };
}
addEventListener('beforeunload', (e) => { if (dirty && !embedded) e.preventDefault(); });
