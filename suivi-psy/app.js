'use strict';
/* Suivi psy : tout est stocké dans localStorage (clé unique), effaçable d'un clic avec annulation possible. */
const KEY = 'suivi-psy:v1';
const DEFAULT_TAGS = ['Traitement pris', 'Sport', 'Café', 'Alcool', 'Sortie', 'Séance psy', 'Crise'];

const Q = {
  a: { title: 'Anxiété', ask: 'Dans l’ensemble, ton anxiété aujourd’hui ?', labels: ['Très calme', 'Calme', 'Moyen', 'Tendu', 'Très tendu'], lo: 1, hi: 5, fmt: v => v.toFixed(1).replace('.', ',') + '/5', dom: [1, 5], ticks: [1, 3, 5] },
  s: { title: 'Sommeil', ask: 'Cette nuit, tu as dormi…', labels: ['Moins de 5 h', '5 à 6 h', '6 à 7 h', '7 à 8 h', 'Plus de 8 h'], hours: [4.5, 5.5, 6.5, 7.5, 8.5], fmt: v => v.toFixed(1).replace('.', ',') + ' h', dom: [4, 9], ticks: [5, 7, 9] },
  q: { ask: 'Et c’était un sommeil…', labels: ['Agité', 'Moyen', 'Réparateur'] },
  d: { title: 'Tâches importantes', ask: 'Te mettre à ce qui comptait aujourd’hui ?', labels: ['Impossible', 'Dur', 'Moyen', 'Plutôt facile', 'Facile'], fmt: v => v.toFixed(1).replace('.', ',') + '/5', dom: [1, 5], ticks: [1, 3, 5] }
};
const ORDER = ['a', 's', 'd'];

/* ---------- Données ---------- */
let state = load();
function blank() { return { entries: {}, tags: [] }; }
function load() {
  try { const o = JSON.parse(localStorage.getItem(KEY)); if (o && o.entries) return { entries: o.entries, tags: o.tags || [] }; } catch (e) {}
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
function val(e, k) {
  if (!e) return null;
  if (k === 's') return e.s == null ? null : Q.s.hours[e.s];
  return e[k] == null ? null : e[k];
}
function getEntry(day) { return state.entries[day]; }
function patch(day, change) {
  const e = Object.assign({}, state.entries[day] || {}, change, { ts: Date.now() });
  const empty = e.a == null && e.s == null && e.q == null && e.d == null && !(e.tags && e.tags.length) && !(e.note && e.note.trim());
  if (empty) delete state.entries[day]; else state.entries[day] = e;
  save();
}

/* ---------- Vue Jour ---------- */
let cur = todayIso();
const $ = id => document.getElementById(id);

function opts(k, sel, key) {
  const labels = Q[k].labels;
  return `<div class="scale${labels.length === 3 ? ' three' : ''}" role="group">` +
    labels.map((l, i) => `<button type="button" class="opt" style="--n:${i + (labels.length === 3 ? 1 : 0) * 1}" data-key="${key}" data-i="${i}" aria-pressed="${sel === i}"><i></i>${esc(l)}</button>`).join('') + '</div>';
}

function renderToday() {
  const e = getEntry(cur) || {};
  const isToday = cur === todayIso();
  const allTags = [...DEFAULT_TAGS, ...state.tags];
  const done = [e.a, e.s, e.d].filter(v => v != null).length;
  $('view-today').innerHTML = `
    <div class="daynav">
      <button class="icon-btn" id="prev" aria-label="Jour précédent"><svg viewBox="0 0 24 24"><path d="M15 5l-7 7 7 7"/></svg></button>
      <h2>${isToday ? 'Aujourd’hui' : esc(fmtLong(cur))}<small>${isToday ? esc(fmtLong(cur)) : done + ' réponse' + (done > 1 ? 's' : '') + ' sur 3'}</small></h2>
      <button class="icon-btn" id="next" aria-label="Jour suivant" ${isToday ? 'disabled' : ''}><svg viewBox="0 0 24 24"><path d="M9 5l7 7-7 7"/></svg></button>
    </div>
    <article class="card metric" data-k="a"><p class="ask">${Q.a.ask}</p>${opts('a', e.a == null ? -1 : e.a - 1, 'a')}</article>
    <article class="card metric" data-k="s"><p class="ask">${Q.s.ask}</p>${opts('s', e.s == null ? -1 : e.s, 's')}
      <p class="ask sub">${Q.q.ask}</p>${opts('q', e.q == null ? -1 : e.q, 'q')}</article>
    <article class="card metric" data-k="d"><p class="ask">${Q.d.ask}</p>${opts('d', e.d == null ? -1 : e.d - 1, 'd')}</article>
    <article class="card"><h3 class="section-title">Repères du jour (facultatif)</h3>
      <div class="chips" id="chips">${allTags.map(t => `<button type="button" class="chip" aria-pressed="${(e.tags || []).includes(t)}" data-tag="${esc(t)}">${esc(t)}</button>`).join('')}<button type="button" class="chip add" id="addtag">+ Ajouter</button></div></article>
    <article class="card"><h3 class="section-title">Note libre (facultatif)</h3>
      <textarea id="note" placeholder="Un déclencheur, une petite victoire, ce que tu veux dire à ton psy…">${esc(e.note || '')}</textarea>
      <p class="saved" id="saved">Enregistré uniquement sur cet appareil</p></article>`;

  $('prev').onclick = () => { cur = addDays(cur, -1); renderToday(); };
  $('next').onclick = () => { cur = addDays(cur, 1); renderToday(); };

  document.querySelectorAll('.opt').forEach(b => b.onclick = () => {
    const key = b.dataset.key, i = +b.dataset.i, c = getEntry(cur) || {};
    const stored = (key === 'a' || key === 'd') ? i + 1 : i;
    patch(cur, { [key]: c[key] === stored ? null : stored });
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
  let t;
  $('note').oninput = ev => { clearTimeout(t); t = setTimeout(() => { patch(cur, { note: ev.target.value }); flash(); }, 400); };
}
let ft;
function flash() { const s = $('saved'); if (!s) return; s.textContent = 'Enregistré ✓'; clearTimeout(ft); ft = setTimeout(() => { if ($('saved')) $('saved').textContent = 'Enregistré uniquement sur cet appareil'; }, 1800); }

/* ---------- Tendances ---------- */
let range = 30;
function series(k, n) {
  const t = todayIso(); const days = [];
  for (let i = 0; i < n; i++) { const d = addDays(t, -(n - 1 - i)); days.push({ d, v: val(getEntry(d), k) }); }
  days.forEach((p, i) => { const w = days.slice(Math.max(0, i - 6), i + 1).filter(x => x.v != null); p.m = w.length ? w.reduce((s, x) => s + x.v, 0) / w.length : null; });
  return days;
}
const mean = a => a.length ? a.reduce((s, x) => s + x, 0) / a.length : null;

function chartSvg(k, pts) {
  const W = 600, H = 190, L = 34, R = 10, T = 10, B = 28, [lo, hi] = Q[k].dom;
  const x = i => L + (pts.length === 1 ? 0 : i * (W - L - R) / (pts.length - 1));
  const y = v => T + (hi - v) / (hi - lo) * (H - T - B);
  let g = Q[k].ticks.map(t => `<line class="grid" x1="${L}" x2="${W - R}" y1="${y(t)}" y2="${y(t)}"/><text x="${L - 6}" y="${y(t) + 4}" text-anchor="end">${t}</text>`).join('');
  const lab = [0, Math.floor((pts.length - 1) / 2), pts.length - 1];
  g += lab.map((i, j) => `<text x="${x(i)}" y="${H - 6}" text-anchor="${j === 0 ? 'start' : j === 2 ? 'end' : 'middle'}">${fmtShort(pts[i].d)}</text>`).join('');
  const dots = pts.map((p, i) => p.v == null ? '' : `<circle class="dot" cx="${x(i)}" cy="${y(p.v)}" r="${pts.length > 45 ? 4 : 5.5}"/>`).join('');
  let path = '', seg = [];
  const segs = [];
  pts.forEach((p, i) => { if (p.m == null) return; seg.push([x(i), y(p.m)]); });
  if (seg.length > 1) path = `<path class="avg" d="M${seg.map(s => s.map(n => n.toFixed(1)).join(' ')).join(' L')}"/>`;
  const last = [...pts].map((p, i) => ({ p, i })).filter(o => o.p.m != null).pop();
  const end = last ? `<circle class="end" cx="${x(last.i)}" cy="${y(last.p.m)}" r="5.5"/>` : '';
  return `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Courbe ${Q[k].title}">${g}${dots}${path}${end}<line class="cross" y1="${T}" y2="${H - B}" x1="-10" x2="-10"/></svg><div class="tip" hidden></div>`;
}

function renderTrends() {
  const total = Object.keys(state.entries).length;
  let html = `<div class="range" role="group" aria-label="Période">${[7, 30, 90].map(n => `<button type="button" aria-pressed="${n === range}" data-r="${n}">${n} jours</button>`).join('')}</div>`;
  if (!total) {
    html += `<article class="card"><p class="empty-note">Aucune donnée pour l’instant. Réponds à trois questions dans l’onglet Jour, les courbes apparaîtront ici.</p></article>`;
  } else {
    html += `<p class="hint">Points : chaque jour. Trait épais : moyenne glissante sur 7 jours, qui gomme les hauts et les bas d’une seule journée.</p>`;
    ORDER.forEach(k => {
      const pts = series(k, range);
      const cur = mean(pts.filter(p => p.v != null).map(p => p.v));
      const prev = mean(series(k, range * 2).slice(0, range).filter(p => p.v != null).map(p => p.v));
      const delta = cur != null && prev != null ? cur - prev : null;
      const dtxt = delta == null ? 'Pas de période précédente' : (Math.abs(delta) < 0.05 ? 'Stable' : (delta > 0 ? '▲ +' : '▼ −') + num(Math.abs(delta))) + (delta == null ? '' : ' vs période précédente');
      html += `<article class="card chart-card" data-k="${k}"><div class="c-head"><h3>${Q[k].title}</h3><div class="c-avg">${cur == null ? '–' : Q[k].fmt(cur)} <small>moy.</small></div></div><div class="delta">${dtxt}</div>
        <div class="chart" data-k="${k}">${cur == null ? '<p class="empty-note">Pas encore de réponse sur cette période</p>' : chartSvg(k, pts)}</div></article>`;
    });
  }
  $('view-trends').innerHTML = html;
  document.querySelectorAll('.range button').forEach(b => b.onclick = () => { range = +b.dataset.r; renderTrends(); });
  document.querySelectorAll('.chart').forEach(el => {
    const k = el.dataset.k, svg = el.querySelector('svg'); if (!svg) return;
    const pts = series(k, range), tip = el.querySelector('.tip'), cross = svg.querySelector('.cross');
    const move = ev => {
      const r = svg.getBoundingClientRect(); const px = (ev.clientX - r.left) / r.width * 600;
      const i = Math.max(0, Math.min(pts.length - 1, Math.round((px - 34) / (600 - 44) * (pts.length - 1))));
      const p = pts[i], X = 34 + (pts.length === 1 ? 0 : i * (600 - 44) / (pts.length - 1));
      cross.setAttribute('x1', X); cross.setAttribute('x2', X); cross.style.opacity = 1;
      const e = getEntry(p.d);
      let t = `<b>${esc(fmtShort(p.d))}</b><br>${p.v == null ? 'Pas de réponse' : esc(k === 's' ? Q.s.labels[e.s] + (e.q != null ? ' · ' + Q.q.labels[e.q].toLowerCase() : '') : Q[k].labels[p.v - 1])}`;
      if (p.m != null) t += `<br>Moyenne 7 j : ${Q[k].fmt(p.m)}`;
      tip.innerHTML = t; tip.hidden = false;
      tip.style.left = Math.max(60, Math.min(r.width - 60, X / 600 * r.width)) + 'px'; tip.style.top = '4px';
    };
    el.onpointermove = move; el.onpointerdown = move;
    el.onpointerleave = () => { tip.hidden = true; cross.style.opacity = 0; cross.setAttribute('x1', -10); cross.setAttribute('x2', -10); };
  });
}

/* ---------- Journal et données ---------- */
let onlyNotes = false;
function renderLog() {
  const days = Object.keys(state.entries).sort().reverse().filter(d => !onlyNotes || (state.entries[d].note || '').trim());
  let html = `<div class="range" role="group"><button type="button" aria-pressed="${!onlyNotes}" data-f="all">Tout</button><button type="button" aria-pressed="${onlyNotes}" data-f="notes">Avec note</button></div>`;
  html += days.length ? days.map(d => {
    const e = state.entries[d];
    const m = [e.a != null ? `<span class="a">${Q.a.labels[e.a - 1]}</span>` : '', e.s != null ? `<span class="s">${Q.s.labels[e.s]}</span>` : '', e.d != null ? `<span class="d">${Q.d.labels[e.d - 1]}</span>` : ''].join('');
    return `<button type="button" class="card log-item" data-d="${d}"><div class="log-top"><span class="log-date">${esc(fmtLong(d))}</span></div><div class="mini">${m}</div>
      ${(e.tags || []).length ? `<div class="log-tags">${e.tags.map(t => `<span class="tagmini">${esc(t)}</span>`).join('')}</div>` : ''}
      ${(e.note || '').trim() ? `<p class="log-note">${esc(e.note)}</p>` : ''}</button>`;
  }).join('') : `<article class="card"><p class="empty-note">${onlyNotes ? 'Aucune note pour l’instant.' : 'Le journal est vide pour l’instant.'}</p></article>`;
  html += `<article class="card"><h3 class="section-title">Mes données</h3><p class="hint" style="margin-bottom:12px">Elles ne quittent jamais ton navigateur. Exporte-les pour les montrer à ton psy ou en garder une copie.</p>
    <div class="data-actions"><button class="btn" id="exp">Exporter</button><button class="btn" id="imp">Importer</button><button class="btn danger" id="wipe">Tout effacer</button></div>
    <input type="file" id="file" accept="application/json" hidden></article>`;
  $('view-log').innerHTML = html;
  document.querySelectorAll('[data-f]').forEach(b => b.onclick = () => { onlyNotes = b.dataset.f === 'notes'; renderLog(); });
  document.querySelectorAll('.log-item').forEach(b => b.onclick = () => { cur = b.dataset.d; location.hash = '#today'; });
  $('exp').onclick = () => {
    const blob = new Blob([JSON.stringify({ app: 'suivi-psy', version: 1, ...state }, null, 2)], { type: 'application/json' });
    const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = `suivi-psy-${todayIso()}.json`; a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  };
  $('imp').onclick = () => $('file').click();
  $('file').onchange = async ev => {
    try {
      const o = JSON.parse(await ev.target.files[0].text());
      if (!o.entries) throw 0;
      Object.assign(state.entries, o.entries); state.tags = [...new Set([...state.tags, ...(o.tags || [])])]; save();
      toast('Données importées'); renderLog();
    } catch (e) { toast('Fichier illisible'); }
  };
  $('wipe').onclick = () => {
    const backup = JSON.stringify(state);
    state = blank();
    try { localStorage.removeItem(KEY); } catch (e) {}
    renderLog();
    toast('Toutes les données sont effacées', 'Annuler', () => { state = JSON.parse(backup); save(); renderLog(); });
  };
}

/* ---------- Toast ---------- */
let tt;
function toast(msg, label, fn) {
  const el = $('toast'); el.innerHTML = `<span>${esc(msg)}</span>`;
  if (label) { const b = document.createElement('button'); b.textContent = label; b.onclick = () => { fn(); el.hidden = true; }; el.appendChild(b); }
  el.hidden = false; clearTimeout(tt); tt = setTimeout(() => el.hidden = true, 8000);
}

/* ---------- Routage ---------- */
function route() {
  const tab = ['today', 'trends', 'log'].includes(location.hash.slice(1)) ? location.hash.slice(1) : 'today';
  ['today', 'trends', 'log'].forEach(t => $('view-' + t).hidden = t !== tab);
  document.querySelectorAll('.tabs a').forEach(a => a.dataset.tab === tab ? a.setAttribute('aria-current', 'page') : a.removeAttribute('aria-current'));
  ({ today: renderToday, trends: renderTrends, log: renderLog })[tab]();
  window.scrollTo(0, 0);
}
addEventListener('hashchange', route);
route();
if ('serviceWorker' in navigator && location.protocol.startsWith('http')) navigator.serviceWorker.register('sw.js').catch(() => {});
