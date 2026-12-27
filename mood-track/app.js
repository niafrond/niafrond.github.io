'use strict';
/* Mood Track : tout est stocké dans localStorage (clé unique), effaçable d'un clic avec annulation possible. */
const KEY = 'suivi-psy:v1';
const DEFAULT_TAGS = ['Traitement pris', 'Sport', 'Café', 'Alcool', 'Sortie', 'Séance psy', 'Crise'];

const L5 = (...l) => l;
/* Catalogue des indicateurs. pal : neg = plus haut = plus pénible, pos = plus haut = mieux, mid = le milieu est la normale. */
const IND = {
  a: { title: 'Anxiété', ask: 'Dans l’ensemble, ton anxiété aujourd’hui ?', labels: L5('Très calme', 'Calme', 'Moyen', 'Tendu', 'Très tendu'), c: '--anx', t: '--w4', pal: 'neg' },
  r: { title: 'Pensées en boucle', ask: 'Tes pensées tournaient en boucle ?', labels: L5('Pas du tout', 'Un peu', 'Moyen', 'Souvent', 'Sans arrêt'), c: '--pink', t: '--w5', pal: 'neg' },
  t: { title: 'Tensions du corps', ask: 'Ton corps était…', labels: L5('Détendu', 'Plutôt bien', 'Moyen', 'Tendu', 'Très crispé'), c: '--sky', t: '--w2', pal: 'neg' },
  d: { title: 'Tâches importantes', ask: 'Ce qui comptait aujourd’hui, tu as pu l’accomplir ?', labels: L5('Très difficile', 'Difficile', 'Partiellement réalisé', 'Plutôt bien réalisé', 'Très bien réalisé'), c: '--drv', t: '--w1', pal: 'pos' },
  f: { title: 'Concentration', ask: 'Garder ta concentration aujourd’hui ?', labels: L5('Impossible', 'Dur', 'Moyen', 'Plutôt facile', 'Facile'), c: '--slp', t: '--w3', pal: 'pos' },
  g: { title: 'Agitation intérieure', ask: 'Ton agitation intérieure ?', labels: L5('Aucune', 'Légère', 'Moyenne', 'Forte', 'Très forte'), c: '--anx', t: '--w4', pal: 'neg' },
  m: { title: 'Humeur', ask: 'Ton humeur aujourd’hui ?', labels: L5('Très basse', 'Basse', 'Équilibrée', 'Haute', 'Très haute'), c: '--slp', t: '--w3', pal: 'mid' },
  p: { title: 'Envie', ask: 'Ton envie de faire des choses ?', labels: L5('Aucune', 'Peu', 'Moyenne', 'Plutôt oui', 'Beaucoup'), c: '--drv', t: '--w1', pal: 'pos' },
  e: { title: 'Énergie', ask: 'Ton niveau d’énergie ?', labels: L5('Épuisement', 'Bas', 'Normal', 'Haut', 'Débordant'), c: '--sky', t: '--w2', pal: 'mid' },
  v: { title: 'Rythme des pensées', ask: 'Tes pensées allaient…', labels: L5('Très lentement', 'Lentement', 'Normalement', 'Vite', 'Très vite'), c: '--pink', t: '--w5', pal: 'mid' },
  i: { title: 'Irritabilité', ask: 'Ton irritabilité aujourd’hui ?', labels: L5('Aucune', 'Un peu', 'Moyenne', 'Forte', 'Très forte'), c: '--anx', t: '--w4', pal: 'neg' },
  s: { title: 'Sommeil', ask: 'Cette nuit, tu as dormi…', labels: L5('Moins de 5 h', '5 à 6 h', '6 à 7 h', '7 à 8 h', 'Plus de 8 h'), hours: [4.5, 5.5, 6.5, 7.5, 8.5], c: '--slp', t: '--w3', pal: 'pos' },
  q: { ask: 'Et c’était un sommeil…', labels: ['Agité', 'Moyen', 'Réparateur'] }
};
Object.assign(IND, {
  o: { title: 'Moral', ask: 'Ton moral et ta confiance en l’avenir ?', labels: L5('Très bas', 'Bas', 'Moyen', 'Bon', 'Très bon'), c: '--drv', t: '--w1', pal: 'pos' },
  x: { title: 'Idées sombres', ask: 'As-tu eu des pensées sombres aujourd’hui ?', labels: L5('Aucune', 'Furtives', 'Présentes', 'Fréquentes', 'Envahissantes'), c: '--slp', t: '--w3', pal: 'neg' },
  u: { title: 'Impulsivité', ask: 'Achats, décisions rapides, prises de risque ?', labels: L5('Aucune', 'Un peu', 'Moyenne', 'Forte', 'Très forte'), c: '--anx', t: '--w5', pal: 'neg' },
  c: { title: 'Niveau d’activité', ask: 'Ton niveau d’activité et de projets ?', labels: L5('Très ralenti', 'Ralenti', 'Habituel', 'Très actif', 'Débordant'), c: '--sky', t: '--w2', pal: 'mid' },
  h: { title: 'Vie sociale', ask: 'Ta vie sociale aujourd’hui ?', labels: L5('Isolement', 'Retrait', 'Habituelle', 'Très sociable', 'Besoin excessif'), c: '--pink', t: '--w5', pal: 'mid' },
  l: { title: 'Relations', ask: 'Tes relations avec les autres ?', labels: L5('Très sereines', 'Sereines', 'Moyennes', 'Tendues', 'Conflictuelles'), c: '--anx', t: '--w4', pal: 'neg' },
  z: { title: 'Estime de soi', ask: 'Comment tu te vois aujourd’hui ?', labels: L5('Très bas', 'Bas', 'Correcte', 'Haut', 'Excessif'), c: '--slp', t: '--w3', pal: 'mid' },
  y: { title: 'Appétit', ask: 'Ton appétit aujourd’hui ?', labels: L5('Très diminué', 'Diminué', 'Habituel', 'Augmenté', 'Très augmenté'), c: '--drv', t: '--w1', pal: 'mid' },
  T: { title: 'Tristesse', ask: 'À quel point es-tu triste aujourd’hui ?', labels: L5('Pas du tout', 'Un peu', 'Moyennement', 'Beaucoup', 'Énormément'), c: '--slp', t: '--w3', pal: 'neg' },
  j: { title: 'Plaisir', ask: 'As-tu ressenti du plaisir aujourd’hui ?', labels: L5('Aucun', 'Très peu', 'Un peu', 'Assez', 'Beaucoup'), c: '--drv', t: '--w1', pal: 'pos' },
  w: { title: 'Charge mentale', ask: 'À quel point as-tu eu l’esprit surchargé ?', labels: L5('Pas du tout', 'Un peu', 'Moyennement', 'Beaucoup', 'Saturé'), c: '--pink', t: '--w5', pal: 'neg' },
  b: { title: 'Déclencheur', ask: 'Quelque chose a-t-il provoqué ou aggravé ton mal-être ?', labels: L5('Non, rien', 'Peu probable', 'Peut-être', 'Probablement', 'Oui, clairement'), c: '--anx', t: '--w4', pal: 'neg' },
  k: { title: 'Consommations', ask: 'Alcool, substances, excitants ?', labels: L5('Aucune', 'Très peu', 'Modérées', 'Importantes', 'Excessives'), c: '--sky', t: '--w2', pal: 'neg' }
});
/* Un suivi = une question distincte, « less is better » : quand un indicateur en couvre déjà d'autres, on garde celui-là et on retire les autres
   (leurs anciennes réponses restent enregistrées, juste masquées). Humeur couvre Moral, Tristesse et Estime de soi ; Énergie couvre Envie et Niveau d'activité ;
   Charge mentale couvre Concentration et Rythme des pensées ; Anxiété couvre Agitation intérieure ; Vie sociale couvre Relations. */
const CORE = ['a', 'r', 't', 'm', 'j', 'e', 'i', 'd', 'w', 's'];
const EXTRA = ['x', 'h', 'u', 'y', 'k', 'b'];
const CAT_ORDER = ['a', 'r', 't', 'm', 'j', 'e', 'i', 'd', 'w', ...EXTRA, 's'];
const RETIRED = { o: ['m'], T: ['m'], z: ['m'], p: ['e'], c: ['e'], g: ['a'], l: ['h'], f: ['w'], v: ['w'] };
const ALL_KEYS = [...CAT_ORDER, ...Object.keys(RETIRED)];
const migrateInd = p => { if (!p || !p.ind) return p; const set = new Set(p.ind); Object.entries(RETIRED).forEach(([o, to]) => { if (set.has(o)) to.forEach(k => set.add(k)); set.delete(o); }); return { ...p, ind: CAT_ORDER.filter(k => set.has(k)) }; };
const THEMES = [
  { id: 'anx', title: 'Mon anxiété', desc: 'Inquiétudes, pensées qui tournent, tensions dans le corps', ind: ['a', 'r', 't', 's'], t: '--w4' },
  { id: 'foc', title: 'Ma concentration', desc: 'Accomplir ce qui compte, charge mentale, sommeil', ind: ['d', 'w', 's'], t: '--w1' },
  { id: 'mor', title: 'Mon moral et mes envies', desc: 'Humeur, plaisir, énergie', ind: ['m', 'j', 'e', 's'], t: '--w2' },
  { id: 'hb', title: 'Mes hauts et mes bas', desc: 'Variations d’humeur, d’énergie et d’irritabilité d’un jour à l’autre', ind: ['m', 'e', 'i', 's'], t: '--w3' },
  { id: 'ess', title: 'Je ne sais pas encore', desc: 'On commence par l’essentiel : anxiété, sommeil, tâches importantes', ind: ['a', 's', 'd'], t: '--w5' }
];
const PAL = {
  neg: ['--w1', '--w2', '--w3', '--w4', '--w5'], pos: ['--w5', '--w4', '--w3', '--w2', '--w1'], mid: ['--sky', '--w2', '--w1', '--w4', '--w5']
};
/* Niveau en phrase explicite et peu jugeante : « Anxiété modérée » plutôt que « Plutôt moyen ». [bas, milieu, haut] */
const LV = {
  a: ['Anxiété faible', 'Anxiété modérée', 'Anxiété élevée'], r: ['Pensées en boucle rares', 'Pensées en boucle modérées', 'Pensées en boucle fréquentes'],
  t: ['Tensions du corps faibles', 'Tensions du corps modérées', 'Tensions du corps élevées'], d: ['Tâches importantes difficiles', 'Tâches importantes partiellement réalisées', 'Tâches importantes bien réalisées'],
  f: ['Concentration difficile', 'Concentration moyenne', 'Concentration facile'], g: ['Agitation intérieure faible', 'Agitation intérieure modérée', 'Agitation intérieure élevée'],
  m: ['Humeur plutôt basse', 'Humeur équilibrée', 'Humeur plutôt haute'], p: ['Envie faible', 'Envie modérée', 'Envie élevée'],
  e: ['Énergie basse', 'Énergie normale', 'Énergie haute'], v: ['Pensées plutôt lentes', 'Pensées à rythme normal', 'Pensées plutôt rapides'],
  i: ['Irritabilité faible', 'Irritabilité modérée', 'Irritabilité élevée'], o: ['Moral bas', 'Moral moyen', 'Moral bon'],
  x: ['Idées sombres absentes ou furtives', 'Idées sombres présentes', 'Idées sombres fréquentes'], u: ['Impulsivité faible', 'Impulsivité modérée', 'Impulsivité élevée'],
  c: ['Activité ralentie', 'Activité habituelle', 'Activité intense'], h: ['Vie sociale en retrait', 'Vie sociale habituelle', 'Vie sociale très active'],
  z: ['Estime de soi basse', 'Estime de soi correcte', 'Estime de soi haute'], y: ['Appétit diminué', 'Appétit habituel', 'Appétit augmenté'],
  T: ['Tristesse faible', 'Tristesse modérée', 'Tristesse élevée'], j: ['Plaisir faible', 'Plaisir modéré', 'Plaisir élevé'],
  w: ['Charge mentale faible', 'Charge mentale modérée', 'Charge mentale élevée'], b: ['Déclencheur absent', 'Déclencheur possible', 'Déclencheur identifié'],
  l: ['Relations plutôt sereines', 'Relations moyennes', 'Relations plutôt tendues'], k: ['Consommations faibles', 'Consommations modérées', 'Consommations élevées']
};
const fmtAvg = (k, v) => k === 's' ? num(v) + ' h de sommeil' : LV[k][v < 2.5 ? 0 : v <= 3.5 ? 1 : 2];
/* Un seul mot de l'échelle (réponse exacte), pour « Plus bas – plus haut ». */
const fmtHead = (k, v) => { const t = fmtAvg(k, v), ti = IND[k].title; return k !== 's' && t.toLowerCase().startsWith(ti.toLowerCase() + ' ') ? t.charAt(ti.length + 1).toUpperCase() + t.slice(ti.length + 2) : t; };
const fmtWord = (k, v) => k === 's' ? num(v) + ' h' : IND[k].labels[Math.max(1, Math.min(5, Math.round(v))) - 1];
const DEFAULT_IND = ['a', 's', 'd'];
const myInd = () => CAT_ORDER.filter(k => (state.profile ? state.profile.ind : DEFAULT_IND).includes(k));

/* ---------- Données ---------- */
const DEF_REM = () => ({ noon: { on: false, t: '12:30' }, eve: { on: false, t: '20:00' }, last: {} });
let state = load();
function blank() { return { entries: {}, tags: [], profile: null, reminders: DEF_REM(), priv: {}, lock: null, bilans: {}, gap: 1 }; }
function load() {
  try { const o = JSON.parse(localStorage.getItem(KEY)); if (o && o.entries) return { entries: o.entries, tags: o.tags || [], profile: migrateInd(o.profile) || (Object.keys(o.entries).length ? { ind: DEFAULT_IND } : null), reminders: Object.assign(DEF_REM(), o.reminders || {}), priv: o.priv || {}, lock: o.lock || null, bilans: o.bilans || {}, gap: o.gap || 1 }; } catch (e) {}
  return blank();
}
function save() { try { localStorage.setItem(KEY, JSON.stringify(state)); return true; } catch (e) { return false; } }

const pad = n => String(n).padStart(2, '0');
const iso = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const fromIso = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
const addDays = (s, n) => { const d = fromIso(s); d.setDate(d.getDate() + n); return iso(d); };
const todayIso = () => iso(new Date());
const fmtLong = s => fromIso(s).toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
const fmtShort = s => fromIso(s).toLocaleDateString('fr-FR', { day: 'numeric', month: 'short' });
const esc = t => String(t).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const num = v => v.toFixed(1).replace('.', ',');

/* Valeur numérique d'une mesure pour une entrée */
/* Une journée = réponses du matin/journée (e[k]) et, en option, du soir (e.ev[k] ; e.ev.n = ce qui a changé). */
const evOf = (e, k) => (e && e.ev && e.ev[k] != null) ? e.ev[k] : null;
const ans = (e, k) => !!e && (e[k] != null || evOf(e, k) != null);
const lastVal = (e, k) => evOf(e, k) ?? ((e && e[k]) ?? null);
function raw(e, k) {
  if (!e) return null;
  if (e.rl && k !== 's') { const vs = e.rl.map(x => x.r[k]).filter(v => v != null); return vs.length ? vs.reduce((a, b) => a + b, 0) / vs.length : null; }
  const a = e[k] == null ? null : e[k], b = evOf(e, k);
  return a != null && b != null ? (a + b) / 2 : a != null ? a : b;
}
function val(e, k) {
  if (!e) return null;
  if (k === 's') return e.s == null ? null : IND.s.hours[e.s];
  return raw(e, k);
}
const lblEntry = (e, k) => {
  if (k === 's') return e.s == null ? '' : IND.s.labels[e.s];
  const m = e[k] != null ? IND[k].labels[e[k] - 1] : null, v = evOf(e, k) != null ? IND[k].labels[evOf(e, k) - 1] : null;
  return m && v ? (m === v ? m : `${m} → ${v}`) : v ? `Soir : ${v}` : m || '';
};
function getEntry(day) { return state.entries[day]; }

/* ---------- Relevés de la journée ----------
   e.rl = [{ t: horodatage (null pour un ancien matin/soir), r: { indicateur: 1-5 }, l: libellé d'un ancien relevé }].
   Chaque relevé garde l'état de la journée à un moment donné ; e[k] (premier relevé) et e.ev[k] (dernier, s'il y en a plusieurs)
   en sont dérivés pour les courbes, le calendrier, le journal et le PDF. Sommeil (s, q) : une réponse par jour, hors relevés. */
const gapH = () => state.gap || 1;
const hhmm = t => { const d = new Date(t); return `${d.getHours()} h ${pad(d.getMinutes())}`; };
function relevesOf(e) {
  if (e && e.rl) return e.rl;
  const h = [], m = {}, v = {};
  ALL_KEYS.forEach(k => { if (k === 's' || k === 'q') return; if (e && e[k] != null) m[k] = e[k]; if (e && e.ev && e.ev[k] != null) v[k] = e.ev[k]; });
  if (Object.keys(m).length) h.push({ t: null, r: m, l: 'Matin' });
  if (Object.keys(v).length) h.push({ t: null, r: v, l: 'Soir' });
  return h;
}
function syncEntry(e) {
  const ev = {};
  ALL_KEYS.forEach(k => {
    if (k === 's' || k === 'q') return;
    const vs = e.rl.filter(x => x.r[k] != null);
    if (vs.length) e[k] = vs[0].r[k]; else delete e[k];
    if (vs.length > 1) ev[k] = vs[vs.length - 1].r[k];
  });
  if (e.ev && e.ev.n) ev.n = e.ev.n;
  if (Object.keys(ev).length) e.ev = ev; else delete e.ev;
}
/* Modifie une réponse dans le dernier relevé (ou dans un nouveau relevé si add) */
function setRel(day, k, v, add) {
  const h = relevesOf(state.entries[day] || {}).map(x => ({ ...x, r: { ...x.r } }));
  let c = h[h.length - 1];
  if (add || !c) { c = { t: Date.now(), r: {} }; h.push(c); }
  if (v == null) delete c.r[k]; else c.r[k] = v;
  patch(day, { rl: h.filter(x => Object.keys(x.r).length) });
}
/* Relevés de la journée à afficher (journal, PDF) : seulement s'il y en a au moins deux */
function relsFor(e, ks) {
  const rs = relevesOf(e).filter(x => ks.some(k => x.r[k] != null));
  return rs.length < 2 ? null : rs.map(x => ({ t: x.t != null ? hhmm(x.t) : (x.l || 'Relevé'), r: x.r }));
}

function patch(day, change) {
  if (change.ev) {
    const ev = Object.assign({}, (state.entries[day] || {}).ev, change.ev);
    Object.keys(ev).forEach(k => (ev[k] == null || ev[k] === '') && delete ev[k]);
    change = Object.assign({}, change, { ev: Object.keys(ev).length ? ev : undefined });
  }
  const e = Object.assign({}, state.entries[day] || {}, change, { ts: Date.now() });
  if (e.rl) syncEntry(e);
  const empty = !ALL_KEYS.some(k => e[k] != null) && e.q == null && !(e.ev && Object.keys(e.ev).length) && !(e.rl && e.rl.length) && !(e.tags && e.tags.length) && !(e.note && e.note.trim());
  if (empty) delete state.entries[day]; else state.entries[day] = e;
  save();
}


/* ---------- Rappels (midi, puis soir si rien n'a été saisi) ---------- */
const hm = t => { const [h, m] = t.split(':').map(Number); return h * 60 + m; };
const nowMin = () => { const d = new Date(); return d.getHours() * 60 + d.getMinutes(); };
function doneToday() { const e = getEntry(todayIso()); return !!e && ALL_KEYS.some(k => ans(e, k)); }
function dueReminder() {
  const r = state.reminders; if (!state.profile || doneToday()) return null;
  const n = nowMin();
  if (r.eve.on && n >= hm(r.eve.t)) return 'eve';
  if (r.noon.on && n >= hm(r.noon.t)) return 'noon';
  return null;
}
const REM_TXT = {
  noon: ['C’est le moment de ton point', 'Deux minutes pour toi : comment se passe ta journée ?'],
  eve: ['Ton point du jour t’attend', 'Tu n’as pas encore répondu aujourd’hui. Quelques touches suffisent, sans pression.']
};
async function notify(kind) {
  if (!('Notification' in window) || Notification.permission !== 'granted') return;
  const [title, body] = REM_TXT[kind], opts = { body, icon: 'icon.svg', tag: 'mood-track-' + kind };
  try { const reg = navigator.serviceWorker && await navigator.serviceWorker.getRegistration(); reg ? reg.showNotification(title, opts) : new Notification(title, opts); } catch (e) {}
}
function tick() {
  const k = dueReminder(); if (!k) return;
  const t = todayIso();
  if (state.reminders.last[k] !== t) { state.reminders.last[k] = t; save(); notify(k); }
  if (appOpen && !$('view-today').hidden && !ob && cur === t && !$('remind')) renderToday();
}
async function askNotif() {
  if (!('Notification' in window) || Notification.permission !== 'default') return Notification && Notification.permission;
  try { return await Notification.requestPermission(); } catch (e) { return 'denied'; }
}
function remHtml(r, ids) {
  return `<label class="rem-row"><input type="checkbox" id="${ids}-noon-on" ${r.noon.on ? 'checked' : ''}><span>Rappel de midi</span><input type="time" id="${ids}-noon-t" value="${r.noon.t}" aria-label="Heure du rappel de midi"></label>
    <label class="rem-row"><input type="checkbox" id="${ids}-eve-on" ${r.eve.on ? 'checked' : ''}><span>Rappel du soir, seulement si rien n’a été saisi</span><input type="time" id="${ids}-eve-t" value="${r.eve.t}" aria-label="Heure du rappel du soir"></label>`;
}
function readRem(ids) {
  const g = i => $(`${ids}-${i}`);
  return { noon: { on: g('noon-on').checked, t: g('noon-t').value || '12:30' }, eve: { on: g('eve-on').checked, t: g('eve-t').value || '20:00' } };
}


/* ---------- Notes privées : chiffrées, lisibles seulement après déverrouillage du téléphone (WebAuthn) ---------- */
let unlocked = false, appOpen = !state.lock, appIdle = null, privIdle = null, privCache = {}, privSaving = Promise.resolve();
const b64 = buf => btoa(String.fromCharCode(...new Uint8Array(buf)));
const unb64 = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
const idb = () => new Promise((res, rej) => { const r = indexedDB.open('suivi-psy-keys', 1); r.onupgradeneeded = () => r.result.createObjectStore('k'); r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); });
async function idbOp(mode, fn) { const db = await idb(); return new Promise((res, rej) => { const tx = db.transaction('k', mode); const rq = fn(tx.objectStore('k')); tx.oncomplete = () => res(rq && rq.result); tx.onerror = () => rej(tx.error); }); }
async function cryptoKey() {
  let k = await idbOp('readonly', s => s.get('main'));
  if (!k) { k = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']); await idbOp('readwrite', s => s.put(k, 'main')); }
  return k;
}
async function encText(text) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, await cryptoKey(), new TextEncoder().encode(text));
  return { iv: b64(iv), ct: b64(ct) };
}
async function decText(o) {
  const pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: unb64(o.iv) }, await cryptoKey(), unb64(o.ct));
  return new TextDecoder().decode(pt);
}
const rnd = n => crypto.getRandomValues(new Uint8Array(n));
const lockSupported = () => !!(window.PublicKeyCredential && window.isSecureContext && crypto.subtle && window.indexedDB);
async function enrollLock() {
  const cred = await navigator.credentials.create({ publicKey: { challenge: rnd(32), rp: { name: 'Mood Track' }, user: { id: rnd(16), name: 'mood-track', displayName: 'Mood Track' },
    pubKeyCredParams: [{ type: 'public-key', alg: -7 }, { type: 'public-key', alg: -257 }], timeout: 60000,
    authenticatorSelection: { authenticatorAttachment: 'platform', userVerification: 'required', residentKey: 'discouraged' } } });
  state.lock = { id: b64(cred.rawId) }; save();
}
async function verifyUser() {
  await navigator.credentials.get({ publicKey: { challenge: rnd(32), allowCredentials: [{ type: 'public-key', id: unb64(state.lock.id) }], userVerification: 'required', timeout: 60000 } });
}
async function unlockNow() { await verifyUser(); unlocked = true; appOpen = true; bumpIdle(); }
function bumpIdle() {
  clearTimeout(appIdle); clearTimeout(privIdle);
  if (state.lock && appOpen) appIdle = setTimeout(lockApp, 3 * 60 * 1000);
  if (unlocked || logPriv) privIdle = setTimeout(() => lockPriv(true), 90 * 1000);
}
function lockPriv(render) {
  hideLogPriv(); if (appOpen && $('view-log') && !$('view-log').hidden && render) renderLog();
  unlocked = false; privCache = {}; clearTimeout(privIdle);
  if (render) privSaving.then(() => { if (!ob && appOpen && $('view-today') && !$('view-today').hidden) renderToday(); });
}
function lockApp() {
  hideLogPriv();
  lockPriv(false); clearTimeout(appIdle);
  if (!state.lock) return;
  appOpen = false;
  ['view-onboard', 'view-today', 'view-trends', 'view-log', 'view-settings', 'report', 'breath'].forEach(id => { const el = $(id); if (el) { el.innerHTML = ''; if (id === 'report' || id === 'breath') el.hidden = true; } });
  $('toast').hidden = true; document.body.classList.remove('printing');
  document.body.classList.add('locked'); $('lockscreen').hidden = false;
}
async function unlockApp(silent) {
  try { await verifyUser(); } catch (e) { if (!silent) $('lockmsg').textContent = 'Déverrouillage annulé. Réessaie quand tu veux.'; return; }
  appOpen = true; document.body.classList.remove('locked'); $('lockscreen').hidden = true; bumpIdle(); route();
}
const LOCK_SVG = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="5" y="11" width="14" height="9" rx="2.5"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg>';
function privCard() {
  const head = `<div class="priv-head">${LOCK_SVG}<div><h3>Note privée</h3><p>Jamais dans le PDF ni dans l’export. Lisible seulement après déverrouillage du téléphone.</p></div></div>`;
  if (!lockSupported()) return `<article class="card priv" id="privcard">${head}<p class="priv-msg">Indisponible ici : il faut ouvrir l’app en https dans un navigateur qui gère le verrouillage du téléphone.</p></article>`;
  if (!state.lock) return `<article class="card priv" id="privcard">${head}<button class="btn" id="privon">Activer avec le verrouillage du téléphone</button></article>`;
  if (!unlocked) return `<article class="card priv" id="privcard">${head}<p class="priv-msg">${state.priv[cur] ? 'Une note privée existe pour ce jour.' : 'Verrouillée.'}</p><button class="btn" id="privunlock">Déverrouiller</button></article>`;
  return `<article class="card priv" id="privcard">${head}<textarea id="privnote" aria-label="Note privée" placeholder="Ce que tu écris ici reste pour toi seul·e." disabled></textarea>
    <div class="data-actions" style="margin-top:10px"><button class="btn" id="privlock">Verrouiller</button></div></article>`;
}
async function bindPriv() {
  const day = cur, guard = fn => async () => { try { await fn(); } catch (e) { toast(e && e.name === 'NotAllowedError' ? 'Déverrouillage annulé' : 'Verrouillage du téléphone indisponible'); } };
  if ($('privon')) $('privon').onclick = guard(async () => { await enrollLock(); await unlockNow(); renderToday(); });
  if ($('privunlock')) $('privunlock').onclick = guard(async () => { await unlockNow(); renderToday(); });
  if ($('privlock')) $('privlock').onclick = () => lockPriv(true);
  const ta = $('privnote'); if (!ta) return;
  try { if (privCache[day] === undefined) privCache[day] = state.priv[day] ? await decText(state.priv[day]) : ''; } catch (e) { privCache[day] = ''; toast('Impossible de relire cette note sur cet appareil'); }
  if (cur !== day || !$('privnote')) return;
  ta.value = privCache[day]; ta.disabled = false;
  const flush = () => {
    const txt = privCache[day]; if (txt == null) return;
    privSaving = privSaving.then(async () => { if (!txt.trim()) delete state.priv[day]; else state.priv[day] = await encText(txt); save(); }).catch(() => {});
  };
  let t;
  ta.oninput = () => { privCache[day] = ta.value; bumpIdle(); clearTimeout(t); t = setTimeout(flush, 500); };
  ta.onblur = () => { clearTimeout(t); flush(); };
}

/* ---------- Vue Jour ---------- */
let cur = todayIso();
const $ = id => document.getElementById(id);

function opts(k, sel, key) {
  const labels = IND[k].labels;
  return `<div class="scale${labels.length === 3 ? ' three' : ''}" role="group">` +
    labels.map((l, i) => `<button type="button" class="opt" style="--n:${i + (labels.length === 3 ? 1 : 0) * 1}" data-key="${key}" data-i="${i}" aria-pressed="${sel === i}"><i></i>${esc(l)}</button>`).join('') + '</div>';
}


const CARE = `<article class="card care" role="note"><h3>Merci de l’avoir noté</h3><p>Si tu as envie de disparaître ou de te faire du mal, tu n’es pas seul·e. Appelle le <a href="tel:3114">3114</a> (gratuit, 24 h/24, 7 j/7). En cas de danger immédiat : <a href="tel:15">15</a> ou <a href="tel:112">112</a>. Parles-en aussi à ton psy dès que possible.</p></article>`;
const cs = k => `--c:var(${IND[k].c});--t:var(${IND[k].t})`;
const PROMPTS = ['Qu’est-ce qui t’a fait sourire aujourd’hui ?', 'Qu’est-ce qui t’a pesé aujourd’hui ?', 'De quoi aurais-tu besoin en ce moment ?', 'Une petite victoire à noter ?', 'Qu’est-ce qui t’a aidé à tenir ?'];
let pi = Math.floor(Date.now() / 864e5) % PROMPTS.length;

function weather(a) {
  const sun = '<circle class="sun" cx="38" cy="38" r="15"/><g stroke="#f7c95c" stroke-width="4" stroke-linecap="round"><path d="M38 10v6M38 60v6M10 38h6M60 38h6M18 18l4 4M54 54l4 4M58 18l-4 4M22 54l-4 4"/></g>';
  const cl = '<path class="cl" d="M22 62c-8 0-13-5-13-11s5-11 12-11c2-9 9-14 18-14 10 0 17 7 18 16 6 1 10 5 10 10 0 6-5 10-11 10z"/>';
  const rain = '<path class="rain" d="M28 66l-3 7M42 66l-3 7M56 66l-3 7"/>';
  let g;
  if (a == null) g = sun.replace('cx="38" cy="38"', 'cx="30" cy="32"') .replace(/<g.*<\/g>/, '') + '<g transform="translate(6 4) scale(.85)">' + cl + '</g>';
  else if (a <= 2) g = sun;
  else if (a === 3) g = '<g transform="translate(-6 -6) scale(.8)">' + sun + '</g><g transform="translate(8 6) scale(.9)">' + cl + '</g>';
  else if (a === 4) g = '<g transform="translate(0 -4)">' + cl + '</g>';
  else g = '<g transform="translate(0 -8)">' + cl + '</g>' + rain;
  return `<svg class="wx" viewBox="0 0 80 80" aria-hidden="true">${g}</svg>`;
}
const WX_TXT = ['Pas encore de météo : dis-moi comment ça va.', 'Grand ciel dégagé.', 'Plutôt dégagé.', 'Quelques nuages, ça passe.', 'Ciel chargé. Va doucement.', 'Averses. Tu as le droit de ralentir.'];

function greeting() {
  const h = new Date().getHours();
  return h < 5 ? 'Bonne nuit' : h < 12 ? 'Bonjour' : h < 18 ? 'Bon après-midi' : 'Bonsoir';
}
function daysSinceLast() {
  const ks = Object.keys(state.entries).sort(); if (!ks.length) return null;
  return Math.round((fromIso(todayIso()) - fromIso(ks[ks.length - 1])) / 864e5);
}

function breathe() {
  const el = $('breath'); el.hidden = false;
  el.innerHTML = '<div class="orb" id="orb"></div><div class="word" id="bw">Prépare-toi…</div><p class="hint">Inspire par le nez 4 secondes, expire doucement 6 secondes. Six respirations suffisent.</p><button class="btn" id="bstop">Terminer</button>';
  let n = 0, timers = [];
  const stop = () => { timers.forEach(clearTimeout); el.hidden = true; el.innerHTML = ''; };
  const cycle = () => {
    if (n >= 6) { $('bw').textContent = 'Bravo. Prends un instant.'; $('orb').className = 'orb out'; return; }
    $('bw').textContent = 'Inspire'; $('orb').className = 'orb in';
    timers.push(setTimeout(() => { $('bw').textContent = 'Expire'; $('orb').className = 'orb out'; }, 4000));
    timers.push(setTimeout(() => { n++; cycle(); }, 10000));
  };
  timers.push(setTimeout(cycle, 1200));
  $('bstop').onclick = stop; $('bstop').focus();
}

function dayCard(e, inds) {
  const ks = inds.filter(k => k !== 's' && k !== 'q'), all = relevesOf(e), h = all.filter(x => Object.keys(x.r).some(k => ks.includes(k)) || x.t != null);
  const row = x => { const i = all.indexOf(x), ch = ks.filter(k => x.r[k] != null);
    return `<li class="rel"><div class="rel-t">${x.t != null ? hhmm(x.t) : esc(x.l || 'Relevé')}</div><div class="rel-body">${ch.length ? ch.map(k => `<span class="rel-chip" style="${cs(k)}"><b>${esc(IND[k].title)}</b> ${esc(IND[k].labels[x.r[k] - 1])}</span>`).join('') : '<span class="hint">Pas encore de réponse</span>'}</div><button type="button" class="rel-del" data-del="${i}" aria-label="Supprimer ce relevé">×</button></li>`; };
  const moves = ks.map(k => { const vs = h.filter(x => x.r[k] != null).map(x => x.r[k]); if (new Set(vs).size < 2) return '';
    return `<li style="${cs(k)}"><b>${esc(IND[k].title)}</b> : ${vs.map(v => esc(IND[k].labels[v - 1])).filter((l, i, a) => i === 0 || l !== a[i - 1]).join(' → ')}</li>`; }).filter(Boolean);
  if (!h.length) return '';
  return `<article class="card" id="daycard"><h3 class="section-title">Ma journée</h3>
    <p class="hint" style="margin-bottom:10px">Si tu modifies tes réponses plus de ${gapH()} h après ton dernier relevé, un nouveau relevé est créé automatiquement. La croix supprime un relevé.</p>
    <ul class="rels">${h.map(row).join('')}</ul>
    ${moves.length ? `<h4 class="wk-h">Ce qui a bougé</h4><ul class="moves">${moves.join('')}</ul>` : ''}</article>`;
}
function renderToday() {
  const e = getEntry(cur) || {};
  const isToday = cur === todayIso();
  const allTags = [...DEFAULT_TAGS, ...state.tags];
  const rs0 = relevesOf(e), last0 = rs0[rs0.length - 1];
  /* seconde saisie du jour : le dernier relevé est assez ancien pour qu'une modification en crée un nouveau (la nuit n'a plus de sens) */
  const second = isToday && !!last0 && (last0.t == null || Date.now() - last0.t >= gapH() * 36e5);
  const inds = myInd().filter(k => !(second && k === 's' && (e.s != null || e.q != null)));
  const done = inds.filter(k => e[k] != null).length;
  const la = lastVal(e, 'a'), lm = lastVal(e, 'm');
  const wl = la != null ? la : lm != null ? [0, 5, 4, 2, 1, 1][lm] : null;
  const gap = daysSinceLast();
  const due = isToday ? dueReminder() : null;
  const banner = due ? `<article class="card remind" id="remind"><h3>${REM_TXT[due][0]}</h3><p>${REM_TXT[due][1]}</p></article>` : '';
  const hero = isToday ? `<article class="card hero">${weather(wl)}<div><h2>${greeting()} !</h2><p>${wl == null && gap > 2 ? 'Content de te revoir. Il n’y a pas de bonne ou de mauvaise réponse.' : esc(WX_TXT[wl == null ? 0 : wl])}</p>
      <div class="hero-actions"><button class="btn soft" id="breathe">Respirer 1 minute</button></div></div></article>` : '';
  $('view-today').innerHTML = `
    ${hero}
    ${banner}
    <div class="daynav">
      <button class="icon-btn" id="prev" aria-label="Jour précédent"><svg viewBox="0 0 24 24"><path d="M15 5l-7 7 7 7"/></svg></button>
      <h2>${isToday ? 'Ton check-in' : esc(fmtLong(cur))}<small>${isToday ? esc(fmtLong(cur)) + ' · ' : ''}${done} réponse${done > 1 ? 's' : ''} sur ${inds.length}, toutes facultatives</small></h2>
      <button class="icon-btn" id="next" aria-label="Jour suivant" ${isToday ? 'disabled' : ''}><svg viewBox="0 0 24 24"><path d="M9 5l7 7-7 7"/></svg></button>
    </div>
    ${inds.map(k => k === 's' ? `<article class="card metric" data-k="s" style="${cs('s')}"><p class="ask">${IND.s.ask}</p>${opts('s', e.s == null ? -1 : e.s, 's')}
      <p class="ask sub">${IND.q.ask}</p>${opts('q', e.q == null ? -1 : e.q, 'q')}</article>` : `<article class="card metric" data-k="${k}" style="${cs(k)}"><p class="ask">${IND[k].ask}</p>${opts(k, lastVal(e, k) == null ? -1 : lastVal(e, k) - 1, k)}</article>${k === 'x' && lastVal(e, 'x') >= 3 ? CARE : ''}`).join('')}
    ${dayCard(e, inds)}
    <article class="card"><h3 class="section-title">Repères du jour (facultatif)</h3>
      <div class="chips" id="chips">${allTags.map(t => `<button type="button" class="chip" aria-pressed="${(e.tags || []).includes(t)}" data-tag="${esc(t)}">${esc(t)}</button>`).join('')}<button type="button" class="chip add" id="addtag">+ Ajouter</button></div></article>
    <article class="card"><h3 class="section-title">Journal (facultatif)</h3>
      <div class="prompt-row"><p class="ask" id="prompt">${esc(PROMPTS[pi])}</p><button type="button" class="linkbtn" id="nextq">Autre question</button></div>
      <textarea id="note" aria-label="Note du jour" placeholder="Quelques mots suffisent, ou ce que tu veux dire à ton psy…">${esc(e.note || '')}</textarea>
      <p class="saved" id="saved">Enregistré uniquement sur cet appareil</p></article>
    ${privCard()}`;

  $('prev').onclick = () => { cur = addDays(cur, -1); renderToday(); };
  $('next').onclick = () => { cur = addDays(cur, 1); renderToday(); };

  document.querySelectorAll('.opt').forEach(b => b.onclick = () => {
    const key = b.dataset.key, i = +b.dataset.i, c = getEntry(cur) || {};
    if (key === 's' || key === 'q') { patch(cur, { [key]: c[key] === i ? null : i }); renderToday(); flash(); return; }
    const v = i + 1, rs = relevesOf(c), last = rs[rs.length - 1], cv = last ? last.r[key] : null;
    if (cv === v) setRel(cur, key, null);
    else setRel(cur, key, v, !!last && cur === todayIso() && (last.t == null || Date.now() - last.t >= gapH() * 36e5));
    renderToday(); flash();
  });
  document.querySelectorAll('.chip[data-tag]').forEach(b => b.onclick = () => {
    const c = getEntry(cur) || {}; const t = b.dataset.tag; const tags = new Set(c.tags || []);
    tags.has(t) ? tags.delete(t) : tags.add(t);
    patch(cur, { tags: [...tags] }); b.setAttribute('aria-pressed', tags.has(t)); flash();
  });
  $('addtag').onclick = () => {
    const inp = document.createElement('input'); inp.className = 'chip-input'; inp.placeholder = 'Nouveau repère'; inp.maxLength = 24; inp.setAttribute('aria-label', 'Nouveau repère'); inp.id = 'newtag';
    $('addtag').replaceWith(inp); inp.focus();
    const ok = () => {
      const t = inp.value.trim();
      if (t && ![...DEFAULT_TAGS, ...state.tags].includes(t)) { state.tags.push(t); const c = getEntry(cur) || {}; patch(cur, { tags: [...(c.tags || []), t] }); }
      renderToday();
    };
    inp.onkeydown = ev => { if (ev.key === 'Enter') ok(); if (ev.key === 'Escape') renderToday(); };
    inp.onblur = ok;
  };
  document.querySelectorAll('[data-del]').forEach(b => b.onclick = () => { const h = relevesOf(getEntry(cur) || {}).map(x => ({ ...x, r: { ...x.r } })); const backup = getEntry(cur) ? JSON.parse(JSON.stringify(getEntry(cur))) : null, day = cur; h.splice(+b.dataset.del, 1); patch(day, { rl: h, ev: undefined }); renderToday();
    toast('Relevé supprimé', 'Annuler', () => { if (backup) state.entries[day] = backup; else delete state.entries[day]; save(); if (cur === day && location.hash.replace('#', '') !== 'trends') renderToday(); }); });
  $('nextq').onclick = () => { pi = (pi + 1) % PROMPTS.length; $('prompt').textContent = PROMPTS[pi]; };
  if ($('breathe')) $('breathe').onclick = breathe;
  bindPriv();
  let t;
  $('note').oninput = ev => { clearTimeout(t); t = setTimeout(() => { patch(cur, { note: ev.target.value }); flash(); }, 400); };
}
let ft;
function flash() { const s = $('saved'); if (!s) return; s.textContent = 'Enregistré ✓'; clearTimeout(ft); ft = setTimeout(() => { if ($('saved')) $('saved').textContent = 'Enregistré uniquement sur cet appareil'; }, 1800); }

/* ---------- Tendances ---------- */
let range = 30;
function series(k, n) {
  const t = todayIso(); const days = [];
  for (let i = 0; i < n; i++) {
    const d = addDays(t, -(n - 1 - i)), e = getEntry(d);
    const mo = e ? (k === 's' ? (e.s == null ? null : IND.s.hours[e.s]) : (e[k] == null ? null : e[k])) : null, ev = e && k !== 's' ? evOf(e, k) : null;
    const mid = e && k !== 's' && ev != null ? relevesOf(e).map(x => x.r[k]).filter(v => v != null).slice(1, -1) : [];
    days.push({ d, mo, ev, mid, pts: [mo, ...mid, ev].filter(v => v != null) });
    days[days.length - 1].v = days[days.length - 1].pts.length ? mean(days[days.length - 1].pts) : null;
  }
  /* médiane glissante 7 jours : chaque point (matin, soir) compte pour une donnée */
  days.forEach((p, i) => { const w = days.slice(Math.max(0, i - 6), i + 1).flatMap(x => x.pts); p.m = w.length ? w.reduce((s, x) => s + x, 0) / w.length : null; });
  return days;
}
const allPts = arr => arr.flatMap(p => p.pts);
const median = a => { if (!a.length) return null; const b = [...a].sort((x, y) => x - y), h = b.length >> 1; return b.length % 2 ? b[h] : (b[h - 1] + b[h]) / 2; };
const mean = a => a.length ? a.reduce((s, x) => s + x, 0) / a.length : null;

/* Axe horizontal : deux créneaux par jour (matin puis soir). Créneau 2i = matin du jour i, 2i+1 = soir. */
const CH = { W: 600, L: 34, R: 10 };
/* Médiane glissante 7 jours par créneau (matin puis soir) : le trait passe ainsi par les deux points de chaque jour */
/* Bilan en dimensions : niveau habituel (médiane), variations (écart interquartile), évolution (7 derniers jours vs 7 précédents),
   part de jours difficiles / favorables. Une amélioration n'est pas forcément une baisse de tous les symptômes : « bien » dépend de l'indicateur. */
const quant = (a, q) => { const b = [...a].sort((x, y) => x - y), p = (b.length - 1) * q, f = Math.floor(p); return b[f] + (b[Math.min(f + 1, b.length - 1)] - b[f]) * (p - f); };
function bilan(k, pts) {
  const days = pts.filter(p => p.v != null);
  if (days.length < 3) return null;
  const vals = days.map(p => p.v), iqr = quant(vals, .75) - quant(vals, .25);
  const varia = days.length < 5 ? null : iqr < 1 ? 'faibles' : iqr < 2 ? 'modérées' : 'importantes';
  const s14 = series(k, 14), rec = allPts(s14.slice(7)), bef = allPts(s14.slice(0, 7));
  const dv = rec.length >= 3 && bef.length >= 3 ? median(rec) - median(bef) : null, thr = k === 's' ? 0.75 : 0.5;
  const evo = dv == null ? null : Math.abs(dv) < thr ? 'stable' : dv > 0 ? 'en hausse' : 'en baisse';
  const pal = k === 's' ? 'pos' : IND[k].pal;
  const good = evo == null || evo === 'stable' || pal === 'mid' ? null : (pal === 'neg') === (evo === 'en baisse');
  const T = k === 's' ? { hard: v => v < 6, fav: v => v >= 7, hl: ['courte nuit', 'courtes nuits'], fl: ['bonne nuit', 'bonnes nuits'] }
    : pal === 'neg' ? { hard: v => v >= 4, fav: v => v <= 2, hl: ['jour difficile', 'jours difficiles'], fl: ['jour plus serein', 'jours plus sereins'] }
    : pal === 'pos' ? { hard: v => v <= 2, fav: v => v >= 4, hl: ['jour difficile', 'jours difficiles'], fl: ['jour favorable', 'jours favorables'] }
    : { hard: v => v <= 2 || v >= 4, fav: null, hl: ['jour très haut ou très bas', 'jours très hauts ou très bas'], fl: null };
  const nd = days.length, hn = days.filter(p => T.hard(p.v)).length, fn = T.fav ? days.filter(p => T.fav(p.v)).length : null;
  return { varia, evo, good, nd, hn, fn, hl: T.hl, fl: T.fl, hp: Math.round(hn / nd * 100), fp: fn == null ? null : Math.round(fn / nd * 100) };
}
function slotMeans(pts) {
  const out = [];
  pts.forEach((p, i) => {
    const before = pts.slice(Math.max(0, i - 6), i).flatMap(x => x.pts);
    [[p.mo], [p.mo, ...(p.mid || []), p.ev]].forEach(cur => { const w = before.concat(cur.filter(v => v != null)); out.push(w.length ? median(w) : null); });
  });
  return out;
}
const slotX = (slot, n) => CH.L + (slot + 0.5) * (CH.W - CH.L - CH.R) / (2 * n);
function chartSvg(k, pts, mark) {
  const n = pts.length, { W, L, R } = CH, H = n <= 7 ? 204 : 190, T = 10, B = n <= 7 ? 42 : 28, [lo, hi] = k === 's' ? [4, 9] : [1, 5];
  const step = (W - L - R) / (2 * n), dayX = i => slotX(2 * i, n) + step / 2;
  const y = v => T + (hi - v) / (hi - lo) * (H - T - B);
  let g = (k === 's' ? [5, 7, 9] : [1, 3, 5]).map(t => `<line class="grid" x1="${L}" x2="${W - R}" y1="${y(t)}" y2="${y(t)}"/><text x="${L - 6}" y="${y(t) + 4}" text-anchor="end">${t}</text>`).join('');
  if (mark) g = pts.map((p, i) => ((getEntry(p.d) || {}).tags || []).includes(mark) ? `<rect class="mark" x="${(L + 2 * i * step).toFixed(1)}" y="${T}" width="${(2 * step).toFixed(1)}" height="${H - B - T}"/><rect class="mark-t" x="${(L + 2 * i * step + step * .3).toFixed(1)}" y="${H - B - 5}" width="${(step * 1.4).toFixed(1)}" height="5" rx="2"/>` : '').join('') + g;
  if (n <= 31) g += pts.map((p, i) => i ? `<line class="daysep" x1="${L + 2 * i * step}" x2="${L + 2 * i * step}" y1="${T}" y2="${H - B}"/>` : '').join('');
  const labDays = n <= 14 ? pts.map((p, i) => i) : [0, Math.floor((n - 1) / 2), n - 1];
  g += labDays.map((i, j) => `<text x="${dayX(i)}" y="${H - (n <= 7 ? 22 : 6)}" text-anchor="${n <= 14 ? 'middle' : j === 0 ? 'start' : j === 2 ? 'end' : 'middle'}">${fmtShort(pts[i].d)}</text>`).join('');
  if (n <= 7) g += pts.map((p, i) => `<text class="mom" x="${slotX(2 * i, n)}" y="${H - 6}" text-anchor="middle">matin</text><text class="mom" x="${slotX(2 * i + 1, n)}" y="${H - 6}" text-anchor="middle">soir</text>`).join('');
  const r = n > 45 ? 2.5 : n > 20 ? 3.5 : 5, sw = r < 4 ? 1.6 : 2.5;
  const midX = (i, j, m) => slotX(2 * i, n) + (j + 1) / (m + 1) * step;
  const dots = pts.map((p, i) => (p.mid || []).map((v, j) => `<circle class="dot mid" cx="${midX(i, j, p.mid.length)}" cy="${y(v)}" r="${r * .8}"/>`).join('') + (p.mo == null ? '' : `<circle class="dot" cx="${slotX(2 * i, n)}" cy="${y(p.mo)}" r="${r}"/>`) + (p.ev == null ? '' : `<circle class="dot ev" cx="${slotX(2 * i + 1, n)}" cy="${y(p.ev)}" r="${r}" style="stroke-width:${sw}"/>`)).join('');
  /* courbe point à point (jour le jour) : relie les réponses consécutives, coupée après plus d'un jour sans réponse */
  const raws = []; pts.forEach((p, i) => { if (p.mo != null) raws.push([2 * i, p.mo]); (p.mid || []).forEach((v, j) => raws.push([2 * i + (j + 1) / (p.mid.length + 1), v])); if (p.ev != null) raws.push([2 * i + 1, p.ev]); });
  const runs = []; raws.forEach((q, j) => { if (j && q[0] - raws[j - 1][0] <= 4) runs[runs.length - 1].push(q); else runs.push([q]); });
  const rawPath = runs.filter(rn => rn.length > 1).map(rn => `<path class="raw" d="M${rn.map(([sl, v]) => slotX(sl, n).toFixed(1) + ' ' + y(v).toFixed(1)).join(' L')}"/>`).join('');
  const sm = slotMeans(pts), seg = []; sm.forEach((m, j) => { if (m != null) seg.push([slotX(j, n), y(m)]); });
  const path = seg.length > 1 ? `<path class="avg" d="M${seg.map(s => s.map(v => v.toFixed(1)).join(' ')).join(' L')}"/>` : '';
  const lj = sm.map((m, j) => m != null ? j : -1).filter(j => j >= 0).pop();
  const end = lj != null ? `<circle class="end" cx="${slotX(lj, n)}" cy="${y(sm[lj])}" r="5.5"/>` : '';
  return `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Courbe ${IND[k].title}">${g}${path}${rawPath}${dots}${end}<line class="cross" y1="${T}" y2="${H - B}" x1="-10" x2="-10"/></svg><div class="tip" hidden></div>`;
}


const mainInd = () => { const l = myInd(); return l.includes('a') ? 'a' : l.includes('m') ? 'm' : (l.find(k => k !== 's') || 's'); };
function monthCal() {
  const mk = mainInd(), pal = PAL[IND[mk].pal];
  const t = fromIso(todayIso()), y = t.getFullYear(), m = t.getMonth();
  const first = new Date(y, m, 1), lead = (first.getDay() + 6) % 7, nd = new Date(y, m + 1, 0).getDate();
  let cells = ['L', 'M', 'M', 'J', 'V', 'S', 'D'].map(d => `<div class="dow">${d}</div>`).join('') + '<button class="pad" disabled aria-hidden="true"></button>'.repeat(lead);
  for (let d = 1; d <= nd; d++) {
    const k = `${y}-${pad(m + 1)}-${pad(d)}`, e = getEntry(k), future = k > todayIso();
    /* matin et soir sont deux données distinctes : moitié gauche = matin, moitié droite = soir */
    const mi = e ? (mk === 's' ? e.s : (e[mk] == null ? null : e[mk] - 1)) : null, ei = e && mk !== 's' && evOf(e, mk) != null ? evOf(e, mk) - 1 : null;
    const cv = i => `var(${pal[i]})`;
    const bg = mi != null && ei != null ? `linear-gradient(90deg, ${cv(mi)} 50%, ${cv(ei)} 50%)` : mi != null ? cv(mi) : ei != null ? `linear-gradient(90deg, #fff 50%, ${cv(ei)} 50%)` : null;
    const col = bg ? ` style="background:${bg};color:#231f2e;font-weight:700"` : '';
    const desc = [mi != null ? 'matin : ' + IND[mk].labels[mi] : '', ei != null ? 'soir : ' + IND[mk].labels[ei] : ''].filter(Boolean).join(', ');
    cells += `<button type="button" data-d="${k}"${col} class="${e ? 'has' : ''}${k === todayIso() ? ' today' : ''}" ${future ? 'disabled' : ''} aria-label="${esc(fmtLong(k))}${desc ? ', ' + esc(desc) : ''}">${d}</button>`;
  }
  return `<article class="card sky"><h3 class="section-title">${esc(t.toLocaleDateString('fr-FR', { month: 'long', year: 'numeric' }))} · ${esc(IND[mk].title.toLowerCase())}</h3><div class="cal">${cells}</div>
    <div class="legend">${esc(IND[mk].labels[0])} ${pal.map(v => `<i style="background:var(${v})"></i>`).join('')} ${esc(IND[mk].labels[4])}</div><p class="hint" style="margin:8px 0 0">Un jour renseigné matin et soir est coupé en deux : moitié gauche le matin, moitié droite le soir.</p></article>`;
}

function plant(n) {
  const base = '<ellipse class="soil" cx="20" cy="35" rx="13" ry="4"/>';
  if (!n) return `<svg class="plant" viewBox="0 0 40 40" aria-hidden="true">${base}</svg>`;
  let g = '<path class="st" d="M20 34V' + (n === 1 ? 26 : n === 2 ? 18 : 14) + '"/>';
  if (n === 1) g += '<ellipse class="lf" cx="16" cy="26" rx="4.5" ry="2.8" transform="rotate(-25 16 26)"/><ellipse class="lf" cx="24" cy="26" rx="4.5" ry="2.8" transform="rotate(25 24 26)"/>';
  if (n >= 2) g += '<ellipse class="lf" cx="14" cy="26" rx="5.5" ry="3" transform="rotate(-25 14 26)"/><ellipse class="lf" cx="26" cy="22" rx="5.5" ry="3" transform="rotate(25 26 22)"/>';
  if (n === 2) g += '<path class="bud" d="M20 9.5C17 12.5 16.5 15.5 17.5 17.5Q20 19 22.5 17.5C23.5 15.5 23 12.5 20 9.5Z"/><path class="bud-s" d="M16.5 17.5Q20 20 23.5 17.5"/>';
  if (n === 3) g += '<g class="fl"><circle cx="20" cy="9" r="4"/><circle cx="14.5" cy="13" r="4"/><circle cx="25.5" cy="13" r="4"/><circle cx="16.5" cy="19" r="0"/></g><circle class="ct" cx="20" cy="12.5" r="3"/>';
  return `<svg class="plant" viewBox="0 0 40 40" aria-hidden="true">${base}${g}</svg>`;
}
function garden() {
  const t = todayIso(); let cells = '', n3 = 0;
  for (let i = 27; i >= 0; i--) {
    const d = addDays(t, -i), e = getEntry(d) || {};
    const tot = myInd().length, an = myInd().filter(k => ans(e, k)).length;
    const n = !an ? 0 : an === tot ? 3 : an / tot >= .5 ? 2 : 1; if (n === 3) n3++;
    cells += `<div title="${esc(fmtShort(d))}">${plant(n)}</div>`;
  }
  return `<article class="card sunny"><h3 class="section-title">Mon jardin · 28 derniers jours</h3><div class="garden">${cells}</div>
    <p class="hint" style="margin-top:10px">Chaque réponse fait pousser la plante du jour. Un bouton se forme quand tu réponds à plus de la moitié des questions, la fleur s'ouvre quand tu réponds à toutes. Les jours vides restent simplement de la terre, sans pression.${n3 ? ' ' + n3 + ' fleur' + (n3 > 1 ? 's' : '') + ' ce mois-ci.' : ''}</p></article>`;
}
function insight() {
  const rows = Object.values(state.entries).filter(e => e.s != null);
  const good = rows.filter(e => e.s >= 3), poor = rows.filter(e => e.s <= 1);
  if (good.length < 3 || poor.length < 3) return '';
  const m = (r, k) => median(r.flatMap(e => [e[k], evOf(e, k)]).filter(v => v != null));
  const out = myInd().filter(k => k !== 's' && k !== 'x').map(k => ({ k, g: m(good, k), p: m(poor, k) })).filter(o => o.g != null && o.p != null && Math.abs(o.g - o.p) >= 0.6)
    .sort((x, y) => Math.abs(y.g - y.p) - Math.abs(x.g - x.p)).slice(0, 2);
  if (!out.length) return '';
  const lb = (k, v) => IND[k].labels[Math.max(0, Math.min(4, Math.round(v) - 1))];
  const txt = out.map(o => `<li><b>${esc(IND[o.k].title)}</b> : en général « ${esc(lb(o.k, o.g))} » après une bonne nuit, « ${esc(lb(o.k, o.p))} » après une courte nuit.</li>`).join('');
  return `<article class="card rosy insight"><h3 class="section-title">Une tendance</h3><p>Ton sommeil semble compter. Bonne nuit = 7 h ou plus, courte nuit = moins de 6 h.</p><ul class="ins-list">${txt}</ul><p class="hint">C’est ce qui revient dans tes réponses, pas un diagnostic.</p></article>`;
}

/* ---------- Liens entre indicateurs (corrélations de rang, 90 derniers jours) ---------- */
let corrSel = null;
const CORR_MIN = 8;
function ranks(a) {
  const idx = a.map((v, i) => [v, i]).sort((x, y) => x[0] - y[0]), r = new Array(a.length);
  for (let i = 0; i < idx.length;) { let j = i; while (j + 1 < idx.length && idx[j + 1][0] === idx[i][0]) j++; const av = (i + j) / 2 + 1; for (let q = i; q <= j; q++) r[idx[q][1]] = av; i = j + 1; }
  return r;
}
function pearson(x, y) {
  const n = x.length, mx = mean(x), my = mean(y); let sxy = 0, sxx = 0, syy = 0;
  for (let i = 0; i < n; i++) { sxy += (x[i] - mx) * (y[i] - my); sxx += (x[i] - mx) ** 2; syy += (y[i] - my) ** 2; }
  return sxx && syy ? sxy / Math.sqrt(sxx * syy) : null;
}
function corrCompute() {
  const t = todayIso(), ks = myInd().filter(k => k !== 'x'), rows = [];
  for (let i = 0; i < 90; i++) { const e = getEntry(addDays(t, -i)); if (e) rows.push(e); }
  const col = {}; ks.forEach(k => col[k] = rows.map(e => val(e, k)));
  const pairs = {};
  for (let i = 0; i < ks.length; i++) for (let j = i + 1; j < ks.length; j++) {
    const a = ks[i], b = ks[j], xs = [], ys = [];
    rows.forEach((_, q) => { if (col[a][q] != null && col[b][q] != null) { xs.push(col[a][q]); ys.push(col[b][q]); } });
    const r = xs.length >= CORR_MIN ? pearson(ranks(xs), ranks(ys)) : null;
    pairs[a + b] = pairs[b + a] = { a, b, n: xs.length, r, xs, ys };
  }
  return { ks, pairs };
}
const strength = r => { const v = Math.abs(r); return v < .2 ? 'quasi inexistant' : v < .4 ? 'léger' : v < .6 ? 'net' : 'très net'; };
const rword = r => { const v = Math.abs(r); return v < .2 ? 'Aucun' : v < .4 ? 'Léger' : v < .6 ? 'Net' : 'Très net'; };
const rcol = r => r == null ? 'var(--soft)' : `color-mix(in srgb, var(${r >= 0 ? '--slp' : '--anx'}) ${Math.round(18 + Math.min(1, Math.abs(r)) * 72)}%, #fff)`;
function corrSentence(p) {
  const A = IND[p.a], B = IND[p.b], hi = k => IND[k].labels[4], lo = k => IND[k].labels[0];
  return `Les jours où « ${A.title.toLowerCase()} » est du côté « ${hi(p.a)} », « ${B.title.toLowerCase()} » est souvent du côté « ${p.r > 0 ? hi(p.b) : lo(p.b)} ».`;
}
function scatterSvg(p) {
  const W = 600, H = 300, L = 46, R = 14, T = 12, B = 44, A = p.a, Bk = p.b;
  const dom = k => k === 's' ? [4, 9] : [1, 5], [ax0, ax1] = dom(A), [by0, by1] = dom(Bk);
  const X = v => L + (v - ax0) / (ax1 - ax0) * (W - L - R), Y = v => T + (by1 - v) / (by1 - by0) * (H - T - B);
  const q = v => Math.round(v * 2) / 2, cnt = {};
  p.xs.forEach((v, i) => { const key = q(v) + '|' + q(p.ys[i]); cnt[key] = (cnt[key] || 0) + 1; });
  const ticks = k => k === 's' ? [5, 7, 9] : [1, 3, 5];
  let g = ticks(Bk).map(t => `<line class="grid" x1="${L}" x2="${W - R}" y1="${Y(t)}" y2="${Y(t)}"/><text x="${L - 8}" y="${Y(t) + 4}" text-anchor="end">${t}</text>`).join('');
  g += ticks(A).map(t => `<line class="grid" y1="${T}" y2="${H - B}" x1="${X(t)}" x2="${X(t)}"/><text x="${X(t)}" y="${H - B + 18}" text-anchor="middle">${t}</text>`).join('');
  const bub = Object.entries(cnt).map(([key, c]) => { const [xv, yv] = key.split('|').map(Number); return `<circle class="bub" cx="${X(xv)}" cy="${Y(yv)}" r="${(5 + 3.2 * Math.sqrt(c)).toFixed(1)}"><title>${c} jour${c > 1 ? 's' : ''}</title></circle>`; }).join('');
  const mx = mean(p.xs), my = mean(p.ys); let sxy = 0, sxx = 0; p.xs.forEach((v, i) => { sxy += (v - mx) * (p.ys[i] - my); sxx += (v - mx) ** 2; });
  let line = '';
  if (sxx) { const sl = sxy / sxx, f = v => my + sl * (v - mx), x0 = Math.min(...p.xs), x1 = Math.max(...p.xs); const cl = v => Math.max(by0, Math.min(by1, v)); line = `<line class="trend ${p.r >= 0 ? 'pos' : 'neg'}" x1="${X(x0)}" y1="${Y(cl(f(x0)))}" x2="${X(x1)}" y2="${Y(cl(f(x1)))}"/>`; }
  const axA = `<text x="${(L + W - R) / 2}" y="${H - 6}" text-anchor="middle" class="axt">${esc(IND[A].title)} : ${esc(IND[A].labels[0])} → ${esc(IND[A].labels[4])}</text>`;
  const axB = `<text transform="translate(12 ${(T + H - B) / 2}) rotate(-90)" text-anchor="middle" class="axt">${esc(IND[Bk].title)}</text>`;
  return `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Graphique ${esc(IND[A].title)} et ${esc(IND[Bk].title)}">${g}${bub}${line}${axA}${axB}</svg>`;
}
function corrSection() {
  const { ks, pairs } = corrCompute();
  if (ks.length < 2) return '';
  const uniq = []; ks.forEach((a, i) => ks.slice(i + 1).forEach(b => uniq.push(pairs[a + b])));
  const ranked = uniq.filter(p => p.r != null).sort((x, y) => Math.abs(y.r) - Math.abs(x.r));
  const intro = `<h3 class="section-title" style="margin:6px 0 -6px">Ce qui va avec quoi</h3>`;
  if (!ranked.length) return intro + `<article class="card"><p class="empty-note">Il faut au moins ${CORR_MIN} jours avec les deux réponses pour repérer un lien. Continue quelques jours, les liens apparaîtront ici.</p></article>`;
  if (!corrSel || !pairs[corrSel[0] + corrSel[1]] || pairs[corrSel[0] + corrSel[1]].r == null) corrSel = [ranked[0].a, ranked[0].b];
  const sel = pairs[corrSel[0] + corrSel[1]];
  const strong = ranked.filter(p => Math.abs(p.r) >= .4).slice(0, 6);
  const chip = (k, up) => `<span class="lk-chip" style="${cs(k)}"><b>${esc(IND[k].title)}</b><em class="${up ? 'up' : 'down'}">${up ? '▲ monte' : '▼ baisse'}</em></span>`;
  const bars = strong.map(p => `<button type="button" class="corr-row" data-a="${p.a}" data-b="${p.b}" aria-pressed="${(p.a === sel.a && p.b === sel.b) || (p.a === sel.b && p.b === sel.a)}" aria-label="Quand ${esc(IND[p.a].title)} monte, ${esc(IND[p.b].title)} ${p.r > 0 ? 'monte' : 'baisse'}">
      ${chip(p.a, true)}<span class="lk-q" aria-hidden="true">→</span>${chip(p.b, p.r > 0)}</button>`).join('') || '<p class="empty-note">Aucun lien net pour l’instant. Continue à répondre, ils apparaîtront ici.</p>';
  const N = ks.length;
  const head = `<span></span>` + ks.map((k, i) => `<span class="mx-h">${i + 1}</span>`).join('');
  const rowsH = ks.map((a, i) => `<span class="mx-l">${i + 1} ${esc(IND[a].title)}</span>` + ks.map((b, j) => {
    if (i === j) return `<span class="mx-c diag"></span>`;
    const p = pairs[a + b];
    return `<button type="button" class="mx-c" data-a="${a}" data-b="${b}" style="background:${rcol(p.r)}" aria-label="${esc(IND[a].title)} et ${esc(IND[b].title)} : ${p.r == null ? 'pas assez de jours' : 'lien ' + strength(p.r)}"></button>`;
  }).join('')).join('');
  return intro + `
    <article class="card corr"><h3 class="section-title">Ce qui va ensemble</h3>
      <p class="hint" style="margin:-4px 0 10px">Se lit ainsi : quand le premier change, le second suit. Vu sur tes 90 derniers jours. Touche un schéma pour le voir en détail.</p>
      <div class="corr-list">${bars}</div></article>
    <article class="card corr"><h3 class="section-title">${esc(IND[sel.a].title)} et ${esc(IND[sel.b].title)}</h3>
      <div class="chart scatter">${scatterSvg(sel)}</div>
      <p class="corr-text"><b>Lien ${strength(sel.r)}</b>, vu sur ${sel.n} jours. ${esc(corrSentence(sel))}</p>
      <p class="hint">Chaque rond représente des jours où tu as répondu pareil (plus il est gros, plus il y en a). La ligne montre le sens général. Ce n’est pas une explication : l’un ne provoque pas forcément l’autre, et sur peu de jours ça peut être un hasard.</p></article>
    <article class="card corr"><h3 class="section-title">Vue d’ensemble</h3>
      <div class="mx" style="--n:${N}">${head}${rowsH}</div>
      <div class="corr-legend"><span><i class="neg"></i>L’un monte, l’autre baisse</span><span><i class="pos"></i>Ils évoluent ensemble</span></div>
      <p class="hint" style="margin-top:8px">Plus la case est foncée, plus le lien est net. Touche une case pour la voir en détail. Case grise : pas assez de jours pour savoir.</p></article>`;
}

/* ---------- Repères cochés et ressentis : jours avec / jours sans ----------
   Un jour « sans » est un jour renseigné où le repère n'est pas coché, compté seulement à partir de la première utilisation du repère
   (avant, on ne sait pas s'il était absent ou pas encore suivi) ; aujourd'hui n'est pas compté « sans », la journée n'étant pas finie.
   La réponse « sommeil » d'un jour décrit la nuit qui le précède : l'effet d'un repère se lit donc sur la réponse du lendemain.
   lag 0 = le jour même (et la nuit suivante), lag 1 = le lendemain. z = |r|·√(n-1) : seuil élevé car on teste beaucoup de couples. */
const TAG_MIN = 4;
let tagSel = null, tagLag = 0, markTag; /* markTag : undefined = choix automatique, '' = aucun */
const tagsUsed = n => { const from = addDays(todayIso(), -(n - 1)), c = {}; Object.keys(state.entries).forEach(d => { if (d >= from && d <= todayIso()) (state.entries[d].tags || []).forEach(g => c[g] = (c[g] || 0) + 1); }); return Object.entries(c).sort((a, b) => b[1] - a[1]).map(x => x[0]); };
function tagDays(tag, n) {
  const t = todayIso(), has = d => ((getEntry(d) || {}).tags || []).includes(tag);
  const first = Object.keys(state.entries).filter(has).sort()[0], out = [];
  if (!first) return out;
  for (let i = n - 1; i >= 0; i--) { const d = addDays(t, -i); if (d >= first && getEntry(d) && (d !== t || has(d))) out.push({ d, on: has(d) }); }
  return out;
}
function tagLink(tag, k, lag, days) {
  const w = [], wo = [], shift = k === 's' ? 1 : lag;
  days.forEach(x => { const v = val(getEntry(shift ? addDays(x.d, shift) : x.d), k); if (v != null) (x.on ? w : wo).push(v); });
  const o = { tag, k, lag, nw: w.length, no: wo.length, mw: mean(w), mo: mean(wo), r: null, z: 0 };
  if (w.length < TAG_MIN || wo.length < TAG_MIN) return o;
  const n = w.length + wo.length;
  o.r = pearson([...w.map(() => 1), ...wo.map(() => 0)], ranks([...w, ...wo])) || 0;
  o.z = Math.abs(o.r) * Math.sqrt(n - 1);
  /* le sens affiché est celui des moyennes : si les rangs disent l'inverse, le lien n'est pas lisible */
  if (o.r * (o.mw - o.mo) <= 0) o.z = 0;
  return o;
}
const tagKs = lag => myInd().filter(k => k !== 'x' && !(lag && k === 's'));
const tagLinks = (tag, lag, n) => { const days = tagDays(tag, n); return tagKs(lag).map(k => tagLink(tag, k, lag, days)); };
/* Liens assez nets, tous repères confondus ; un seul (le plus net) par couple repère / indicateur */
function tagRanked(n) {
  const best = {};
  tagsUsed(n).forEach(g => [0, 1].forEach(lag => tagLinks(g, lag, n).forEach(o => { const id = g + '|' + o.k; if (o.z >= 3 && (!best[id] || o.z > best[id].z)) best[id] = o; })));
  return Object.values(best).sort((a, b) => b.z - a.z);
}
/* Repères souvent cochés les mêmes jours : leurs effets ne peuvent pas être séparés */
function tagTwins(tag, n) {
  return tagsUsed(n).filter(g => g !== tag).filter(g => {
    const ds = tagDays(tag, n), other = new Map(tagDays(g, n).map(x => [x.d, x.on])), both = ds.filter(x => other.has(x.d));
    const a = both.map(x => +x.on), b = both.map(x => +other.get(x.d));
    if ([a, b].some(v => { const c = v.reduce((p, q) => p + q, 0); return c < TAG_MIN || v.length - c < TAG_MIN; })) return false;
    return pearson(a, b) >= .5;
  });
}
const tagWhen = o => o.k === 's' ? 'la nuit suivante' : o.lag ? 'le lendemain' : 'le jour même';
const tagNum = (k, v) => k === 's' ? num(v) + ' h' : num(v);
const tagWord = o => o.z >= 3 ? 'Lien net' : o.z >= 2 ? 'À confirmer' : 'Pas de différence claire';
const autoMark = () => { const r = tagRanked(90)[0], u = tagsUsed(range); return r && u.includes(r.tag) ? r.tag : u[0] || ''; };
const curMark = () => markTag === undefined ? autoMark() : tagsUsed(range).includes(markTag) ? markTag : '';
function markBar(sel) {
  const u = tagsUsed(range);
  if (!u.length) return '';
  return `<article class="card markbar"><h3 class="section-title">Repères sur les courbes</h3><div class="chips"><button type="button" class="chip" data-mark="" aria-pressed="${!sel}">Aucun</button>${u.map(g => `<button type="button" class="chip" data-mark="${esc(g)}" aria-pressed="${g === sel}">${esc(g)}</button>`).join('')}</div>
    ${sel ? `<p class="hint mark-key"><i></i>Jours où « ${esc(sel)} » est coché</p>` : ''}</article>`;
}
function dumbRow(o) {
  const [lo, hi] = o.k === 's' ? [4, 9] : [1, 5], x = v => ((v - lo) / (hi - lo) * 100).toFixed(1), ends = o.k === 's' ? ['4 h', '9 h'] : [IND[o.k].labels[0], IND[o.k].labels[4]];
  const title = o.k === 's' ? 'Sommeil (nuit suivante)' : IND[o.k].title;
  if (o.r == null) return `<li class="db"><div class="db-h"><b>${esc(title)}</b><span>Pas assez de jours</span></div></li>`;
  const a = +x(o.mo), b = +x(o.mw);
  return `<li class="db${o.z >= 3 ? ' on' : ''}"><div class="db-h"><b>${esc(title)}</b><span>${tagWord(o)}</span></div>
    <div class="db-t" aria-hidden="true"><i class="ln" style="left:${Math.min(a, b)}%;width:${Math.abs(a - b).toFixed(1)}%"></i><i class="wo" style="left:${a}%"></i><i class="wi" style="left:${b}%"></i></div>
    <div class="db-e" aria-hidden="true"><span>${esc(ends[0])}</span><span>${esc(ends[1])}</span></div>
    <p class="db-v">Avec : <b>${tagNum(o.k, o.mw)}</b> (${o.nw} j) · Sans : <b>${tagNum(o.k, o.mo)}</b> (${o.no} j)</p></li>`;
}
function tagSection() {
  const used = tagsUsed(90), intro = `<h3 class="section-title" style="margin:6px 0 -6px">Tes repères et tes ressentis</h3>`;
  if (!used.length) return intro + `<article class="card"><p class="empty-note">Coche tes repères du jour (café, sport, traitement…) dans l’onglet Jour : tu verras ici ce qui change les jours avec et les jours sans.</p></article>`;
  const ranked = tagRanked(90);
  if (!used.includes(tagSel)) { tagSel = ranked[0] ? ranked[0].tag : used[0]; tagLag = ranked[0] ? ranked[0].lag : 0; }
  const list = ranked.slice(0, 6).map(o => `<button type="button" class="corr-row tag-row" data-tg="${esc(o.tag)}" data-lag="${o.lag}" aria-pressed="${o.tag === tagSel && o.lag === tagLag}">
      <span class="lk-chip" style="--c:var(--ink)"><b>${esc(o.tag)}</b><em>coché</em></span><span class="lk-q" aria-hidden="true">→</span><span class="lk-chip" style="${cs(o.k)}"><b>${esc(IND[o.k].title)}</b><em class="${o.mw > o.mo ? 'up' : 'down'}">${o.mw > o.mo ? '▲ plus haut' : '▼ plus bas'}</em><small>${tagWhen(o)}</small></span></button>`).join('');
  const days = tagDays(tagSel, 90), on = days.filter(x => x.on).length, off = days.length - on, links = tagLinks(tagSel, tagLag, 90), enough = links.some(o => o.r != null), tw = tagTwins(tagSel, 90);
  const med = /traitement|m[ée]dic/i.test(tagSel);
  return intro + `
    <article class="card corr"><h3 class="section-title">Ce qui change quand tu coches un repère</h3>
      <p class="hint" style="margin:-4px 0 10px">Comparaison entre tes jours avec et tes jours sans, sur les 90 derniers jours. Touche un schéma pour le détail.</p>
      <div class="corr-list">${list || '<p class="empty-note">Aucun lien net pour l’instant. Il faut des jours avec et des jours sans pour pouvoir comparer.</p>'}</div></article>
    <article class="card corr"><h3 class="section-title">Avec ou sans : ${esc(tagSel)}</h3>
      <div class="chips">${used.map(g => `<button type="button" class="chip" data-tg="${esc(g)}" aria-pressed="${g === tagSel}">${esc(g)}</button>`).join('')}</div>
      <div class="range" role="group" aria-label="Moment observé" style="margin:12px 0">${['Le jour même', 'Le lendemain'].map((l, i) => `<button type="button" data-lagsel="${i}" aria-pressed="${tagLag === i}">${l}</button>`).join('')}</div>
      ${enough ? `<div class="db-key"><span><i class="wi"></i>Jours avec</span><span><i class="wo"></i>Jours sans</span><span>Moyennes</span></div><ul class="dbs">${links.map(dumbRow).join('')}</ul>`
        : `<p class="empty-note">${on} jour${on > 1 ? 's' : ''} avec, ${off} jour${off > 1 ? 's' : ''} sans : il en faut au moins ${TAG_MIN} de chaque, avec des réponses, pour comparer.</p>`}
      ${tw.length ? `<p class="corr-text">Souvent coché les mêmes jours que <b>${tw.map(esc).join(', ')}</b> : difficile de savoir lequel compte.</p>` : ''}
      <p class="hint">Un jour rempli sans ce repère compte comme un jour sans, à partir de la première fois où tu l’as coché. Un lien n’est pas une cause : par exemple, on peut prendre un café parce qu’on est déjà fatigué.${med ? ' <b>Ne change pas ton traitement à partir de ces chiffres : parles-en à ton médecin.</b>' : ''}</p></article>`;
}

/* Message de synthèse en langage simple, sans jugement : un constat tiré des 4 dimensions du bilan. */
const SUBJ = {
  a: ['Ton anxiété', 'f'], r: ['Tes pensées en boucle', 'fp'], t: ['Les tensions de ton corps', 'fp'], d: ['La réalisation de tes tâches importantes', 'f'],
  f: ['Ta concentration', 'f'], g: ['Ton agitation intérieure', 'f'], m: ['Ton humeur', 'f'], p: ['Ton envie de faire des choses', 'f'], e: ['Ton énergie', 'f'],
  v: ['Le rythme de tes pensées', 'm'], i: ['Ton irritabilité', 'f'], s: ['La durée de ton sommeil', 'f'], o: ['Ton moral', 'm'], x: ['Tes idées sombres', 'fp'],
  u: ['Ton impulsivité', 'f'], c: ['Ton niveau d’activité', 'm'], h: ['Ta vie sociale', 'f'], z: ['Ton estime de soi', 'f'], y: ['Ton appétit', 'm'],
  T: ['Ta tristesse', 'f'], j: ['Ton plaisir', 'm'], w: ['Ta charge mentale', 'f'], b: ['La présence de déclencheurs', 'f'],
  l: ['Tes relations', 'fp'], k: ['Tes consommations', 'fp']
};
function bilanMsg(k, b) {
  if (!b) return '';
  const [S, g] = SUBJ[k], pl = g.length > 1, a = pl ? 'ont' : 'a', et = pl ? 'étaient' : 'était', low = S.charAt(0).toLowerCase() + S.slice(1);
  const adj = w => w + (g === 'f' ? 'e' : g === 'fp' ? 'es' : g === 'mp' ? 's' : '');
  const pal = k === 's' ? 'pos' : IND[k].pal;
  if (b.evo && b.evo !== 'stable') return `${S} ${a} ${b.evo === 'en baisse' ? 'diminué' : 'augmenté'} ces derniers jours.`;
  if (b.hn >= 3 && b.hp >= 30) return pal === 'neg' ? `Tu as connu plusieurs journées où ${low} ${et} ${adj('important')}.` : k === 's' ? 'Tu as eu plusieurs courtes nuits sur la période.' : pal === 'pos' ? 'Tu as connu plusieurs journées plus difficiles sur la période.' : 'Tu as connu plusieurs journées très hautes ou très basses sur la période.';
  if (b.varia === 'importantes') return `${S} ${pl ? 'ont' : 'a'} été variable${pl ? 's' : ''} ${b.fn ? 'sur la période : des journées plus difficiles, d’autres plus sereines' : 'ces derniers jours'}.`;
  return `${S} ${pl ? 'semblent' : 'semble'} relativement stable${pl ? 's' : ''}.`;
}
function bilanHtml(k, pts) {
  const b = bilan(k, pts); if (!b) return '';
  const n = (c, l) => c + ' ' + l[c > 1 ? 1 : 0];
  const li = [b.varia ? `Variations d’un jour à l’autre : <b>${b.varia}</b>` : '', b.evo ? `Ces 7 derniers jours, par rapport aux 7 précédents : <b>${b.evo}</b>` : '', `<b>${b.hp} %</b> de ${b.hl[1]} (${n(b.hn, b.hl)} sur ${b.nd})`, b.fl ? `<b>${b.fp} %</b> de ${b.fl[1]} (${n(b.fn, b.fl)})` : ''].filter(Boolean);
  return `<p class="bilan-msg">${esc(bilanMsg(k, b))}</p><ul class="bilan">${li.map(x => `<li>${x}</li>`).join('')}</ul>`;
}

/* Bilan de la semaine : progrès, difficultés, pistes à explorer, puis une petite question pour comprendre. */
const WHY = ['Certaines situations', 'Mon sommeil ou ma fatigue', 'Mes relations avec les autres', 'Je ne sais pas encore', 'Autre chose'];
const weekKey = () => { const t = todayIso(), d = fromIso(t); return addDays(t, -((d.getDay() + 6) % 7)); };
let bilanWhy = null;
function weeklyCard() {
  const wk = weekKey(), saved = (state.bilans || {})[wk];
  const prog = [], hard = [], explo = [];
  myInd().forEach(k => {
    const b = bilan(k, series(k, 7)), b14 = bilan(k, series(k, 14)); if (!b14) return;
    const [S, g] = SUBJ[k], pl = g.length > 1;
    if (b14.good === true) prog.push(`${S} ${pl ? 'ont' : 'a'} ${b14.evo === 'en baisse' ? 'diminué' : 'augmenté'}.`);
    if (b && b.hn >= 2 && b.hp >= 30) hard.push(`${IND[k].title} : ${b.hn} ${b.hl[1]} sur ${b.nd}.`);
    else if (b14.good === false) hard.push(`${S} ${pl ? 'ont' : 'a'} ${b14.evo === 'en baisse' ? 'diminué' : 'augmenté'}.`);
    if (b14.varia === 'importantes') explo.push({ k, t: `${S} ${pl ? 'ont' : 'a'} été variable${pl ? 's' : ''}.` });
  });
  if (!prog.length && !hard.length && !explo.length && !saved) return '';
  const ul = (t, a) => a.length ? `<p class="wk-h">${t}</p><ul class="wk">${a.map(x => `<li>${esc(x.t || x)}</li>`).join('')}</ul>` : '';
  let q = '';
  const focus = explo[0];
  if (saved) {
    q = `<p class="wk-h">Ton bilan</p><p>${saved.why.length ? esc(saved.why.join(', ')) + '.' : ''} ${saved.note ? '« ' + esc(saved.note) + ' »' : ''}</p><button type="button" class="chip" id="wk-edit">Modifier mon bilan</button>`;
  } else if (focus) {
    const cur = bilanWhy || [];
    q = `<p class="wk-h">Qu’est-ce qui pourrait expliquer ces variations ?</p><div class="chips" id="wk-why">${WHY.map(w => `<button type="button" class="chip" aria-pressed="${cur.includes(w)}" data-w="${esc(w)}">${esc(w)}</button>`).join('')}</div>
      <p class="wk-h">Ce que je retiens de cette semaine</p><textarea id="wk-note" aria-label="Ce que je retiens de cette semaine" style="min-height:70px"></textarea>
      <button type="button" class="chip" id="wk-ok" style="margin-top:10px;font-weight:700">Valider mon bilan</button>`;
  }
  return `<article class="card wkcard"><h3 class="section-title">Mon bilan de la semaine</h3>${ul('Progrès', prog)}${ul('Difficultés', hard)}${ul('À explorer', explo)}${q}
    <p class="hint">Observations personnelles, sans interprétation médicale. Aller mieux, ce n’est pas forcément ressentir moins : réussir à faire ce qui compte pour toi est un vrai progrès.</p></article>`;
}

function renderTrends() {
  const total = Object.keys(state.entries).length;
  let html = `<div class="range" role="group" aria-label="Période">${[7, 30, 90].map(n => `<button type="button" aria-pressed="${n === range}" data-r="${n}">${n} jours</button>`).join('')}</div>`;
  if (!total) {
    html += `<article class="card"><p class="empty-note">Aucune donnée pour l’instant. Réponds aux questions de l’onglet Jour, les courbes apparaîtront ici.</p></article>`;
  } else {
    html += `<p class="hint">Points pleins : le matin. Cercles : le soir. Trait épais : tes réponses point à point. Ligne fine : ta tendance sur la dernière semaine, qui lisse les hauts et les bas d’une seule journée.</p>`;
    html += insight() + weeklyCard() + monthCal() + garden();
    const mk = curMark(); html += markBar(mk);
    myInd().forEach(k => {
      const pts = series(k, range);
      const cur = median(allPts(pts)), last = [...pts].reverse().find(p => p.v != null);
      html += `<article class="card chart-card" data-k="${k}" style="${cs(k)}"><div class="c-head"><h3>${IND[k].title}</h3><div class="c-avg">${last ? fmtHead(k, last.v) : '–'}</div></div><div class="delta">${cur == null ? 'Pas encore de réponse' : `Niveau habituel sur ${range} jours : <b>${esc(fmtAvg(k, cur))}</b>`}</div>
        <div class="chart" data-k="${k}">${cur == null ? '<p class="empty-note">Pas encore de réponse sur cette période</p>' : chartSvg(k, pts, mk)}</div>${bilanHtml(k, pts)}</article>`;
    });
  }
  if (total) html += tagSection() + corrSection();
  $('view-trends').innerHTML = html;
  document.querySelectorAll('#wk-why .chip').forEach(b => b.onclick = () => { bilanWhy = bilanWhy || []; const w = b.dataset.w, i = bilanWhy.indexOf(w); i < 0 ? bilanWhy.push(w) : bilanWhy.splice(i, 1); b.setAttribute('aria-pressed', i < 0); });
  const wkOk = $('wk-ok'); if (wkOk) wkOk.onclick = () => { state.bilans = state.bilans || {}; state.bilans[weekKey()] = { why: bilanWhy || [], note: ($('wk-note').value || '').trim().slice(0, 500) }; bilanWhy = null; save(); const y = window.scrollY; renderTrends(); window.scrollTo(0, y); };
  const wkEd = $('wk-edit'); if (wkEd) wkEd.onclick = () => { const b = state.bilans[weekKey()]; bilanWhy = b ? [...b.why] : []; delete state.bilans[weekKey()]; save(); renderTrends(); };
  const keep = () => { const y = window.scrollY; renderTrends(); window.scrollTo(0, y); };
  document.querySelectorAll('#view-trends [data-mark]').forEach(b => b.onclick = () => { markTag = b.dataset.mark; keep(); });
  document.querySelectorAll('#view-trends [data-tg]').forEach(b => b.onclick = () => { tagSel = b.dataset.tg; if (b.dataset.lag) tagLag = +b.dataset.lag; keep(); });
  document.querySelectorAll('#view-trends [data-lagsel]').forEach(b => b.onclick = () => { tagLag = +b.dataset.lagsel; keep(); });
  document.querySelectorAll('.corr-row[data-a], .mx-c[data-a]').forEach(b => b.onclick = () => { corrSel = [b.dataset.a, b.dataset.b]; const y = window.scrollY; renderTrends(); window.scrollTo(0, y); });
  document.querySelectorAll('.cal button[data-d]').forEach(b => b.onclick = () => { cur = b.dataset.d; location.hash = '#today'; });
  document.querySelectorAll('.range button[data-r]').forEach(b => b.onclick = () => { range = +b.dataset.r; renderTrends(); });
  document.querySelectorAll('.chart').forEach(el => {
    const k = el.dataset.k, svg = el.querySelector('svg'); if (!svg) return;
    const pts = series(k, range), tip = el.querySelector('.tip'), cross = svg.querySelector('.cross');
    const move = ev => {
      const r = svg.getBoundingClientRect(), n = pts.length; const px = (ev.clientX - r.left) / r.width * CH.W;
      const slot = Math.max(0, Math.min(2 * n - 1, Math.floor((px - CH.L) / ((CH.W - CH.L - CH.R) / (2 * n))))), i = slot >> 1, soir = slot & 1;
      const p = pts[i], X = slotX(slot, n);
      cross.setAttribute('x1', X); cross.setAttribute('x2', X); cross.style.opacity = 1;
      const e = getEntry(p.d) || {};
      const one = k === 's' ? (e.s == null ? null : esc(IND.s.labels[e.s] + (e.q != null ? ' · ' + IND.q.labels[e.q].toLowerCase() : ''))) : (soir ? (evOf(e, k) == null ? null : esc(IND[k].labels[evOf(e, k) - 1])) : (e[k] == null ? null : esc(IND[k].labels[e[k] - 1])));
      let t = `<b>${esc(fmtShort(p.d))}${k === 's' ? '' : soir ? ' soir' : ' matin'}</b><br>${one == null ? 'Pas de réponse' : one}`;
      if (soir && p.mid && p.mid.length) t += `<br>Entre-temps : ${p.mid.map(v => esc(IND[k].labels[v - 1])).join(', ')}`;
      const sm = slotMeans(pts)[slot];
      if (sm != null) t += `<br>Tendance sur 7 j : ${fmtAvg(k, sm)}`;
      if ((e.tags || []).length) t += `<br>Repères : ${e.tags.slice(0, 3).map(esc).join(', ')}${e.tags.length > 3 ? '…' : ''}`;
      tip.innerHTML = t; tip.hidden = false;
      tip.style.left = Math.max(60, Math.min(r.width - 60, X / CH.W * r.width)) + 'px'; tip.style.top = '4px';
    };
    el.onpointermove = move; el.onpointerdown = move;
    el.onpointerleave = () => { tip.hidden = true; cross.style.opacity = 0; cross.setAttribute('x1', -10); cross.setAttribute('x2', -10); };
  });
}

/* ---------- Journal et données ---------- */
let onlyNotes = false, pdfRange = 30, lastTab = 'today';
/* ---------- Réglages : rappels et verrouillage ---------- */
function renderSettings() {
  let html = `<div class="daynav"><button class="icon-btn" id="sback" aria-label="Retour"><svg viewBox="0 0 24 24"><path d="M15 5l-7 7 7 7"/></svg></button><h2>Réglages</h2><span style="width:44px"></span></div>`;
  const perm = 'Notification' in window ? Notification.permission : 'unsupported';
  html += `<article class="card"><h3 class="section-title">Rappels</h3>${remHtml(state.reminders, 'lg')}
    ${perm === 'default' ? '<div class="data-actions" style="margin-top:12px"><button class="btn" id="notif">Autoriser les notifications</button></div>' : ''}
    <p class="hint" style="margin-top:10px">${perm === 'granted' ? 'Notifications autorisées. ' : perm === 'denied' ? 'Notifications bloquées dans ce navigateur. ' : perm === 'unsupported' ? 'Notifications non disponibles ici. ' : ''}Elles arrivent quand l’app est ouverte ou installée et active en arrière-plan.</p></article>`;
  const mine = new Set(myInd());
  const qrow = k => `<button type="button" class="ind-row" data-q="${k}" style="--t:var(${IND[k].t});margin-bottom:8px" aria-pressed="${mine.has(k)}"><span class="tick">✓</span><div><b>${IND[k].title}</b><small>${esc(IND[k].ask)}</small>${k === 'x' ? '<small>Question sensible. Si ta réponse est difficile, l’app te donne des numéros d’aide.</small>' : ''}</div></button>`;
  html += `<article class="card"><h3 class="section-title">Mes questions</h3><p class="hint" style="margin-bottom:10px">Coche les questions que tu veux voir chaque jour. Moins il y en a, plus c’est rapide. Tes réponses déjà saisies sont conservées.</p>
    <h4 class="wk-h">L’essentiel</h4>${CORE.map(qrow).join('')}<h4 class="wk-h">Pour affiner</h4>${EXTRA.map(qrow).join('')}<p class="hint" id="qmsg"></p></article>`;
  html += `<article class="card"><h3 class="section-title">Nouveau relevé</h3><p class="hint" style="margin-bottom:10px">Si tu modifies une réponse plus de ce temps après ton dernier relevé, un nouveau relevé est créé automatiquement (l’ancien est gardé).</p>
    <select id="gap" class="ev-input" aria-label="Délai avant de proposer un nouveau relevé">${[1, 2, 3, 4, 6, 8, 12].map(h => `<option value="${h}" ${gapH() === h ? 'selected' : ''}>Après ${h} h</option>`).join('')}</select></article>`;
  const hasPriv = Object.keys(state.priv).length > 0;
  html += `<article class="card"><h3 class="section-title">Verrouillage</h3>${!lockSupported()
    ? '<p class="hint">Indisponible ici : il faut ouvrir l’app en https dans un navigateur qui gère le verrouillage du téléphone.</p>'
    : state.lock ? `<p class="hint" style="margin-bottom:10px">Activé : l’app demande le déverrouillage du téléphone à chaque ouverture, quand elle passe en arrière-plan et après 3 minutes sans toucher.</p><button class="btn" id="lockoff" ${hasPriv ? 'disabled' : ''}>Désactiver le verrouillage</button>${hasPriv ? '<p class="hint" style="margin-top:8px">Impossible tant que des notes privées existent.</p>' : ''}`
    : '<p class="hint" style="margin-bottom:10px">L’app est visible sans déverrouillage. Active le verrouillage pour protéger son contenu.</p><button class="btn" id="lockon">Activer le verrouillage</button>'}</article>`;
  $('view-settings').innerHTML = html;
  document.querySelectorAll('[data-q]').forEach(b => b.onclick = () => {
    const k = b.dataset.q, set = new Set(myInd()); set.has(k) ? set.delete(k) : set.add(k);
    if ([...set].filter(x => x !== 's').length < 1) { $('qmsg').textContent = 'Garde au moins une question en plus du sommeil.'; return; }
    state.profile = { ...(state.profile || {}), ind: CAT_ORDER.filter(x => set.has(x)) }; save();
    b.setAttribute('aria-pressed', set.has(k)); $('qmsg').textContent = '';
  });
  $('gap').onchange = ev => { state.gap = +ev.target.value; save(); };
  $('sback').onclick = () => { location.hash = '#' + (lastTab === 'reglages' ? 'today' : lastTab); };
  ['noon-on', 'noon-t', 'eve-on', 'eve-t'].forEach(i => $('lg-' + i).onchange = () => { Object.assign(state.reminders, readRem('lg')); save(); if (state.reminders.noon.on || state.reminders.eve.on) askNotif().then(() => renderSettings()); });
  if ($('notif')) $('notif').onclick = () => askNotif().then(() => renderSettings());
  if ($('lockon')) $('lockon').onclick = async () => { try { await enrollLock(); appOpen = true; bumpIdle(); toast('Verrouillage activé'); renderSettings(); } catch (e) { toast('Verrouillage du téléphone indisponible'); } };
  if ($('lockoff')) $('lockoff').onclick = () => { state.lock = null; save(); toast('Verrouillage désactivé'); renderSettings(); };
}

/* Notes privées affichées dans le Journal : seulement après déverrouillage, et masquées dès qu'on change de menu */
let logPriv = null;
function hideLogPriv() { logPriv = null; }
async function showLogPriv() {
  try {
    await verifyUser();
    const out = {};
    for (const d of Object.keys(state.priv)) { try { out[d] = await decText(state.priv[d]); } catch (e) { out[d] = ''; } }
    logPriv = out; bumpIdle(); renderLog();
  } catch (e) { toast(e && e.name === 'NotAllowedError' ? 'Déverrouillage annulé' : 'Verrouillage du téléphone indisponible'); }
}
function renderLog() {
  const privDays = Object.keys(state.priv), withPriv = privDays.length > 0 && !!state.lock;
  const all = [...new Set([...Object.keys(state.entries), ...privDays])].sort().reverse();
  const days = all.filter(d => !onlyNotes || ((state.entries[d] || {}).note || '').trim() || (logPriv && logPriv[d]));
  let html = `<div class="pdfrow"><div class="range" role="group"><button type="button" aria-pressed="${!onlyNotes}" data-f="all">Tout</button><button type="button" aria-pressed="${onlyNotes}" data-f="notes">Avec note</button></div>
    ${withPriv ? `<button class="btn" id="privtoggle">${logPriv ? 'Masquer les notes privées' : 'Afficher les notes privées'}</button>` : ''}</div>`;
  html += days.length ? days.map(d => {
    const e = state.entries[d] || {};
    const m = myInd().filter(k => ans(e, k)).slice(0, 3).map(k => `<span style="--c:var(${IND[k].c})">${esc(lblEntry(e, k))}</span>`).join('');
    return `<button type="button" class="card log-item" data-d="${d}"><div class="log-top"><span class="log-date">${esc(fmtLong(d))}</span></div><div class="mini">${m}</div>
      ${(() => { const rs = relsFor(e, myInd().filter(k => k !== 's')); return rs ? `<ul class="log-rels">${rs.map(x => `<li><b>${esc(x.t)}</b> ${myInd().filter(k => k !== 's' && x.r[k] != null).map(k => `<span style="--c:var(${IND[k].c})">${esc(IND[k].labels[x.r[k] - 1])}</span>`).join('')}</li>`).join('')}</ul>` : ''; })()}
      ${(e.tags || []).length ? `<div class="log-tags">${e.tags.map(t => `<span class="tagmini">${esc(t)}</span>`).join('')}</div>` : ''}
      ${(e.note || '').trim() ? `<p class="log-note">${esc(e.note)}</p>` : ''}${e.ev && e.ev.n ? `<p class="log-note"><b>Ce qui a changé le soir :</b> ${esc(e.ev.n)}</p>` : ''}${state.priv[d] ? (logPriv ? `<div class="log-priv">${LOCK_SVG}<p>${esc(logPriv[d] || 'Note illisible sur cet appareil.')}</p></div>` : `<div class="log-tags"><span class="tagmini">Note privée</span></div>`) : ''}</button>`;
  }).join('') : `<article class="card"><p class="empty-note">${onlyNotes ? 'Aucune note pour l’instant.' : 'Le journal est vide pour l’instant.'}</p></article>`;
  html += `<article class="card"><h3 class="section-title">Mes données</h3><p class="hint" style="margin-bottom:12px">Elles ne quittent jamais ton navigateur. Exporte-les pour en garder une copie. Les notes privées n’y sont jamais incluses.</p>
    <div class="pdfrow"><div class="range" role="group" aria-label="Période du PDF">${[30, 90].map(n => `<button type="button" aria-pressed="${n === pdfRange}" data-p="${n}">${n} jours</button>`).join('')}</div><button class="btn main" id="pdf" style="flex:1;min-width:180px">Exporter en PDF pour mon psy</button></div>
    <p class="hint" style="margin:8px 0 0">Les notes privées ne figurent jamais dans le PDF.</p>
    <div class="data-actions" style="margin-top:12px"><button class="btn" id="mq">Mes questions</button><button class="btn" id="exp">Exporter</button><button class="btn" id="imp">Importer</button><button class="btn danger" id="wipe">Tout effacer</button></div>
    <input type="file" id="file" accept="application/json" hidden></article>`;
  $('view-log').innerHTML = html;
  if ($('privtoggle')) $('privtoggle').onclick = () => { if (logPriv) { hideLogPriv(); renderLog(); } else showLogPriv(); };
  document.querySelectorAll('[data-f]').forEach(b => b.onclick = () => { onlyNotes = b.dataset.f === 'notes'; renderLog(); });
  document.querySelectorAll('.log-item').forEach(b => b.onclick = () => { cur = b.dataset.d; location.hash = '#today'; });
  document.querySelectorAll('[data-p]').forEach(b => b.onclick = () => { pdfRange = +b.dataset.p; renderLog(); });
  $('pdf').onclick = () => printReport(pdfRange);
  $('mq').onclick = () => { location.hash = '#reglages'; };
  $('exp').onclick = () => {
    const blob = new Blob([JSON.stringify((({ priv, lock, ...pub }) => ({ app: 'mood-track', version: 1, ...pub }))(state), null, 2)], { type: 'application/json' });
    const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = `mood-track-${todayIso()}.json`; a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  };
  $('imp').onclick = () => $('file').click();
  $('file').onchange = async ev => {
    try {
      const o = JSON.parse(await ev.target.files[0].text());
      if (!o.entries) throw 0;
      Object.assign(state.entries, o.entries); state.tags = [...new Set([...state.tags, ...(o.tags || [])])]; if (!state.profile && o.profile) state.profile = migrateInd(o.profile); if (o.reminders) Object.assign(state.reminders, o.reminders); if (o.gap) state.gap = o.gap; save();
      toast('Données importées'); renderLog();
    } catch (e) { toast('Fichier illisible'); }
  };
  $('wipe').onclick = () => {
    const backup = JSON.stringify(state);
    state = blank(); lockPriv(false); appOpen = true;
    try { localStorage.removeItem(KEY); } catch (e) {}
    const kt = setTimeout(() => idbOp('readwrite', s => s.delete('main')).catch(() => {}), 8500);
    route();
    toast('Toutes les données sont effacées', 'Annuler', () => { clearTimeout(kt); state = JSON.parse(backup); save(); route(); });
  };
}

/* ---------- Export PDF pour le psy (impression du rapport) ---------- */
function reportHtml(n) {
  const t = todayIso(), from = addDays(t, -(n - 1)), inds = myInd();
  const days = Object.keys(state.entries).filter(d => d >= from && d <= t).sort();
  const lab = (k, e) => { const m = lblEntry(e, k); return evOf(e, k) != null && e[k] != null && m.includes('→') ? m.replace(' → ', ' (matin), puis ') + ' (soir)' : m; };
  const rows = inds.map(k => {
    const pts = series(k, n), vs = allPts(pts);
    const prev = median(allPts(series(k, n * 2).slice(0, n))), cu = median(vs);
    const d = cu != null && prev != null ? cu - prev : null;
    return { k, pts, cu, d, b: bilan(k, pts), nb: vs.length, mn: vs.length ? Math.min(...vs) : null, mx: vs.length ? Math.max(...vs) : null };
  });
  const tagCount = {}; days.forEach(d => (state.entries[d].tags || []).forEach(g => tagCount[g] = (tagCount[g] || 0) + 1));
  const tags = Object.entries(tagCount).sort((a, b) => b[1] - a[1]).map(([g, c]) => `${esc(g)} (${c} j)`).join(', ');
  const f = (k, v) => v == null ? '–' : fmtAvg(k, v), tl = tagRanked(n);
  return `<h1>Suivi du ${esc(fmtShort(from))} au ${esc(fmtShort(t))} (${n} jours)</h1>
    <p class="r-meta">Document généré le ${esc(new Date().toLocaleDateString('fr-FR', { dateStyle: 'long' }))} à partir des réponses saisies par la personne elle-même. ${days.length} jour${days.length > 1 ? 's' : ''} renseigné${days.length > 1 ? 's' : ''} sur ${n}.</p>
    <h2>Synthèse</h2>
    <table><thead><tr><th>Suivi</th><th>Niveau habituel</th><th>Variations</th><th>Jours difficiles</th><th>Plus bas – plus haut</th><th>Réponses</th><th>Évolution*</th></tr></thead><tbody>
    ${rows.map(r => `<tr><td>${esc(IND[r.k].title)}</td><td>${f(r.k, r.cu)}</td><td>${r.b ? (r.b.varia || '–') : '–'}</td><td>${r.b ? r.b.hp + ' %' : '–'}</td><td>${r.mn == null ? '–' : fmtWord(r.k, r.mn) + ' – ' + fmtWord(r.k, r.mx)}</td><td>${r.nb}</td><td>${r.d == null ? '–' : Math.abs(r.d) < 0.05 ? 'stable' : (r.d > 0 ? '+' : '−') + num(Math.abs(r.d))}</td></tr>`).join('')}
    </tbody></table>
    <p class="r-note">Échelles de 1 à 5 (sommeil en heures). *Écart avec les ${n} jours précédents. Courbes : points pleins = matin, cercles = soir, trait épais = réponses point à point (petits points pleins : relevés intermédiaires de la journée), ligne fine = tendance sur la dernière semaine (matin et soir comptés séparément).</p>
    ${tags ? `<p><b>Repères les plus notés :</b> ${tags}.</p>` : ''}
    ${tl.length ? `<h2>Repères et ressentis</h2><table><thead><tr><th>Repère</th><th>Suivi</th><th>Moment</th><th>Moyenne jours avec</th><th>Moyenne jours sans</th></tr></thead><tbody>${tl.slice(0, 10).map(o => `<tr><td>${esc(o.tag)}</td><td>${esc(IND[o.k].title)}</td><td>${tagWhen(o)}</td><td>${tagNum(o.k, o.mw)} (${o.nw} j)</td><td>${tagNum(o.k, o.mo)} (${o.no} j)</td></tr>`).join('')}</tbody></table><p class="r-note">Seuls les écarts les plus nets sont listés. Association observée, pas un lien de cause à effet ; un repère non coché peut aussi être un oubli.</p>` : ''}
    <h2>Courbes</h2><div class="r-charts">${rows.map(r => r.nb ? `<figure class="chart" style="--c:var(${IND[r.k].c})"><figcaption>${esc(IND[r.k].title)}</figcaption>${chartSvg(r.k, r.pts).replace(/<div class="tip".*$/, '')}</figure>` : '').join('')}</div>
    <h2>Journal jour par jour</h2>
    <table class="r-log"><thead><tr><th>Date</th><th>Réponses</th><th>Repères et notes</th></tr></thead><tbody>
    ${days.map(d => { const e = state.entries[d]; return `<tr><td>${esc(fromIso(d).toLocaleDateString('fr-FR', { weekday: 'short', day: 'numeric', month: 'short' }))}</td><td>${(() => { const rs = relsFor(e, inds.filter(k => k !== 's')); return inds.filter(k => ans(e, k) && (!rs || k === 's')).map(k => `${esc(IND[k].title)} : ${esc(lab(k, e))}${k === 's' && e.q != null ? ' (' + esc(IND.q.labels[e.q].toLowerCase()) + ')' : ''}`).concat(rs ? rs.map(x => `<b>${esc(x.t)}</b> : ` + inds.filter(k => k !== 's' && x.r[k] != null).map(k => `${esc(IND[k].title)} ${esc(IND[k].labels[x.r[k] - 1])}`).join(' · ')) : []).join('<br>'); })()}</td><td>${(e.tags || []).length ? '<i>' + (e.tags || []).map(esc).join(', ') + '</i><br>' : ''}${esc(e.note || '').replace(/\n/g, '<br>')}${e.ev && e.ev.n ? `<br><i>Soir :</i> ${esc(e.ev.n)}` : ''}</td></tr>`; }).join('') || '<tr><td colspan="3">Aucune donnée sur cette période.</td></tr>'}
    </tbody></table>
    <p class="r-note">Ces informations sont des observations personnelles, données à titre indicatif. Elles ne constituent pas un diagnostic.</p>`;
}
function printReport(n) {
  const el = $('report'); el.innerHTML = reportHtml(n); el.hidden = false;
  document.body.classList.add('printing');
  const done = () => { document.body.classList.remove('printing'); el.hidden = true; el.innerHTML = ''; removeEventListener('afterprint', done); };
  addEventListener('afterprint', done);
  try { setTimeout(() => window.print(), 100); } catch (e) { done(); toast('Impression indisponible ici'); }
}

/* ---------- Toast ---------- */
let tt;
function toast(msg, label, fn) {
  const el = $('toast'); el.innerHTML = `<span>${esc(msg)}</span>`;
  if (label) { const b = document.createElement('button'); b.textContent = label; b.onclick = () => { fn(); el.hidden = true; }; el.appendChild(b); }
  el.hidden = false; clearTimeout(tt); tt = setTimeout(() => el.hidden = true, 8000);
}


/* ---------- Onboarding : choisir ce que l'on veut suivre, sans nommer de trouble ---------- */
let ob = null;
function startOnboarding(editing) {
  ob = { step: editing ? 2 : 1, themes: new Set(), ind: new Set(editing ? myInd() : []), editing: !!editing, showAll: false, sugg: false, rem: { noon: { on: true, t: '12:30' }, eve: { on: true, t: '20:00' } } };
  route();
}
function obHints() {
  const has = k => ob.ind.has(k);
  return {
    bip: ob.themes.has('hb') || ['m', 'e', 'i'].filter(has).length >= 3,
    dep: ob.themes.has('mor') || ['m', 'j', 'e'].filter(has).length >= 3
  };
}
const obRows = keys => keys.map(k => `<button type="button" class="ind-row" data-k="${k}" style="--t:var(${IND[k].t})" aria-pressed="${ob.ind.has(k)}"><span class="tick">✓</span><div><b>${IND[k].title}</b><small>${esc(IND[k].ask)}</small>${k === 'x' ? '<small>Question sensible. Si ta réponse est difficile, l’app te donne des numéros d’aide.</small>' : ''}</div></button>`).join('');
function obFinal(n, onlySleep, showRem) {
  return `${showRem && !ob.editing ? `<h3 class="section-title" style="margin:8px 0 0">Rappels</h3><div class="card">${remHtml(ob.rem, 'ob')}<p class="hint" style="margin-top:8px">Une notification te rappelle de saisir tes réponses. Modifiable plus tard dans le Journal.</p></div>` : ''}
    <button class="btn main" id="ogo" ${n && !onlySleep ? '' : 'disabled'}>${ob.editing ? 'Enregistrer' : 'Commencer'}</button>`;
}
async function obFinish() {
  state.profile = { ind: CAT_ORDER.filter(k => ob.ind.has(k)) };
  if (!ob.editing) { const r = $('ob-noon-on') ? readRem('ob') : ob.rem; Object.assign(state.reminders, r); state.reminders.last = {}; if (r.noon.on || r.eve.on) askNotif(); }
  if (!ob.editing && !state.lock && lockSupported()) { try { await enrollLock(); appOpen = true; } catch (e) { toast('Verrouillage non activé. Tu pourras l’activer dans le Journal.'); } }
  save(); ob = null; location.hash = '#today'; route();
}
function renderOnboarding() {
  const el = $('view-onboard');
  const keepRem = () => { if ($('ob-noon-on')) ob.rem = readRem('ob'); };
  if (ob.step === 1) {
    el.innerHTML = `<div class="onb"><h2>Bienvenue. Qu’est-ce que tu aimerais mieux comprendre de toi ?</h2>
      <p class="lead">Choisis ce qui te parle, autant que tu veux. Tu pourras changer à tout moment.</p>
      ${THEMES.map(t => `<button type="button" class="theme" data-t="${t.id}" style="--t:var(${t.t})" aria-pressed="${ob.themes.has(t.id)}"><span class="tick">✓</span><div><b>${t.title}</b><span>${t.desc}</span></div></button>`).join('')}
      <button class="btn main" id="onext" ${ob.themes.size ? '' : 'disabled'}>Continuer</button>
      <p class="fine">Cet outil t’aide à observer tes tendances. Il ne pose aucun diagnostic et ne remplace pas un avis médical.</p></div>`;
    el.querySelectorAll('.theme').forEach(b => b.onclick = () => { const id = b.dataset.t; ob.themes.has(id) ? ob.themes.delete(id) : ob.themes.add(id); renderOnboarding(); });
    $('onext').onclick = () => {
      ob.ind = new Set(); THEMES.filter(t => ob.themes.has(t.id)).forEach(t => t.ind.forEach(k => ob.ind.add(k)));
      ob.sugg = false; ob.step = 2; renderOnboarding(); window.scrollTo(0, 0);
    };
    return;
  }
  const n = ob.ind.size, onlySleep = [...ob.ind].every(k => k === 's');
  const bindRows = () => el.querySelectorAll('.ind-row').forEach(b => b.onclick = () => { const k = b.dataset.k; keepRem(); ob.ind.has(k) ? ob.ind.delete(k) : ob.ind.add(k); renderOnboarding(); });
  const goBack = () => { keepRem(); if (ob.step === 3) { ob.step = 2; renderOnboarding(); } else if (ob.editing) { ob = null; location.hash = '#log'; route(); } else { ob.step = 1; renderOnboarding(); } window.scrollTo(0, 0); };
  if (ob.step === 2) {
    const { bip, dep } = ob.editing ? { bip: false, dep: false } : obHints(), more = bip || dep;
    const keys = ob.editing || ob.showAll ? CORE : CORE.filter(k => ob.ind.has(k));
    el.innerHTML = `<div class="onb"><h2>Tes questions du jour</h2>
      <p class="lead">${n} question${n > 1 ? 's' : ''} sélectionnée${n > 1 ? 's' : ''}. ${n > 8 ? 'Ça fait beaucoup : garde l’essentiel pour que ça reste rapide.' : 'Entre 4 et 6, ça se fait en moins d’une minute.'} Décoche ou ajoute ce que tu veux.</p>
      ${obRows(keys)}
      ${ob.editing ? '' : `<button class="linkbtn" id="oall" style="align-self:center">${ob.showAll ? 'Masquer les autres questions' : 'Voir d’autres questions'}</button>`}
      ${more ? `<button class="btn main" id="omore" ${n && !onlySleep ? '' : 'disabled'}>Continuer</button><button class="linkbtn" id="oskip" style="align-self:center" ${n && !onlySleep ? '' : 'disabled'}>Commencer sans questions complémentaires</button>`
             : `${obFinal(n, onlySleep, true)}<button class="linkbtn" id="omore" style="align-self:center">Questions complémentaires</button>`}
      <button class="linkbtn" id="oback" style="align-self:center">${ob.editing ? 'Annuler' : 'Retour'}</button></div>`;
    bindRows();
    if ($('oall')) $('oall').onclick = () => { keepRem(); ob.showAll = !ob.showAll; renderOnboarding(); };
    $('omore').onclick = () => {
      keepRem();
      if (more && !ob.sugg) { const s = new Set(); if (bip) ['u', 'h'].forEach(k => s.add(k)); if (dep) ['h', 'y'].forEach(k => s.add(k)); s.forEach(k => ob.ind.add(k)); ob.sugg = true; }
      ob.step = 3; renderOnboarding(); window.scrollTo(0, 0);
    };
    if ($('oskip')) $('oskip').onclick = obFinish;
    if ($('ogo')) $('ogo').onclick = obFinish;
    $('oback').onclick = goBack;
  } else {
    el.innerHTML = `<div class="onb"><h2>Pour affiner (facultatif)</h2>
      <p class="lead">Ces questions aident à repérer des variations plus fines au fil des jours. Coche seulement ce qui te parle : moins il y en a, plus c’est rapide.</p>
      ${obRows(EXTRA)}
      ${obFinal(n, onlySleep, true)}
      <button class="linkbtn" id="oback" style="align-self:center">Retour</button></div>`;
    bindRows(); $('ogo').onclick = obFinish; $('oback').onclick = goBack;
  }
}

/* ---------- Routage ---------- */
function route() {
  hideLogPriv();
  if (state.lock && !appOpen) { lockApp(); return; }
  if (!state.profile && !ob) ob = { step: 1, themes: new Set(), ind: new Set(), editing: false, showAll: false, sugg: false, rem: { noon: { on: true, t: '12:30' }, eve: { on: true, t: '20:00' } } };
  const onboarding = !!ob;
  document.querySelector('.tabs').hidden = onboarding;
  $('view-onboard').hidden = !onboarding;
  const tab = ['today', 'trends', 'log', 'reglages'].includes(location.hash.slice(1)) ? location.hash.slice(1) : 'today';
  const view = tab === 'reglages' ? 'settings' : tab;
  ['today', 'trends', 'log', 'settings'].forEach(t => $('view-' + t).hidden = onboarding || t !== view);
  document.querySelectorAll('.tabs a').forEach(a => a.dataset.tab === tab ? a.setAttribute('aria-current', 'page') : a.removeAttribute('aria-current'));
  if (onboarding) renderOnboarding(); else ({ today: renderToday, trends: renderTrends, log: renderLog, reglages: renderSettings })[tab]();
  if (tab !== 'reglages') lastTab = tab;
  window.scrollTo(0, 0);
}
addEventListener('hashchange', route);
setInterval(tick, 30000); document.addEventListener('visibilitychange', () => { if (document.hidden) { state.lock ? lockApp() : lockPriv(false); } else if (state.lock && !appOpen) unlockApp(true); else { tick(); if (!ob && !$('view-today').hidden) renderToday(); } });
['pointerdown', 'keydown'].forEach(ev => addEventListener(ev, bumpIdle, { passive: true }));
$('lockbtn').onclick = () => unlockApp(false); setTimeout(tick, 1500);
route();
if (state.lock && !appOpen) unlockApp(true);
if ('serviceWorker' in navigator && location.protocol.startsWith('http')) navigator.serviceWorker.register('sw.js').catch(() => {});
