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

function renderToday() {
  const e = getEntry(cur) || {};
  const isToday = cur === todayIso();
  const allTags = [...DEFAULT_TAGS, ...state.tags];
  const done = [e.a, e.s, e.d].filter(v => v != null).length;
  const gap = daysSinceLast();
  const hero = isToday ? `<article class="card hero">${weather(e.a)}<div><h2>${greeting()} !</h2><p>${e.a == null && gap > 2 ? 'Content de te revoir. Il n’y a pas de bonne ou de mauvaise réponse.' : esc(WX_TXT[e.a == null ? 0 : e.a])}</p>
      <div class="hero-actions"><button class="btn soft" id="breathe">Respirer 1 minute</button></div></div></article>` : '';
  $('view-today').innerHTML = `
    ${hero}
    <div class="daynav">
      <button class="icon-btn" id="prev" aria-label="Jour précédent"><svg viewBox="0 0 24 24"><path d="M15 5l-7 7 7 7"/></svg></button>
      <h2>${isToday ? 'Ton check-in' : esc(fmtLong(cur))}<small>${isToday ? esc(fmtLong(cur)) + ' · ' : ''}${done} réponse${done > 1 ? 's' : ''} sur 3, toutes facultatives</small></h2>
      <button class="icon-btn" id="next" aria-label="Jour suivant" ${isToday ? 'disabled' : ''}><svg viewBox="0 0 24 24"><path d="M9 5l7 7-7 7"/></svg></button>
    </div>
    <article class="card metric" data-k="a"><p class="ask">${Q.a.ask}</p>${opts('a', e.a == null ? -1 : e.a - 1, 'a')}</article>
    <article class="card metric" data-k="s"><p class="ask">${Q.s.ask}</p>${opts('s', e.s == null ? -1 : e.s, 's')}
      <p class="ask sub">${Q.q.ask}</p>${opts('q', e.q == null ? -1 : e.q, 'q')}</article>
    <article class="card metric" data-k="d"><p class="ask">${Q.d.ask}</p>${opts('d', e.d == null ? -1 : e.d - 1, 'd')}</article>
    <article class="card"><h3 class="section-title">Repères du jour (facultatif)</h3>
      <div class="chips" id="chips">${allTags.map(t => `<button type="button" class="chip" aria-pressed="${(e.tags || []).includes(t)}" data-tag="${esc(t)}">${esc(t)}</button>`).join('')}<button type="button" class="chip add" id="addtag">+ Ajouter</button></div></article>
    <article class="card"><h3 class="section-title">Journal (facultatif)</h3>
      <div class="prompt-row"><p class="ask" id="prompt">${esc(PROMPTS[pi])}</p><button type="button" class="linkbtn" id="nextq">Autre question</button></div>
      <textarea id="note" aria-label="Note du jour" placeholder="Quelques mots suffisent, ou ce que tu veux dire à ton psy…">${esc(e.note || '')}</textarea>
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
  $('nextq').onclick = () => { pi = (pi + 1) % PROMPTS.length; $('prompt').textContent = PROMPTS[pi]; };
  if ($('breathe')) $('breathe').onclick = breathe;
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


function monthCal() {
  const t = fromIso(todayIso()), y = t.getFullYear(), m = t.getMonth();
  const first = new Date(y, m, 1), lead = (first.getDay() + 6) % 7, nd = new Date(y, m + 1, 0).getDate();
  let cells = ['L', 'M', 'M', 'J', 'V', 'S', 'D'].map(d => `<div class="dow">${d}</div>`).join('') + '<button class="pad" disabled aria-hidden="true"></button>'.repeat(lead);
  for (let d = 1; d <= nd; d++) {
    const k = `${y}-${pad(m + 1)}-${pad(d)}`, e = getEntry(k), future = k > todayIso();
    const lv = e && e.a != null ? ' l' + e.a : '';
    cells += `<button type="button" data-d="${k}" class="${lv}${e ? ' has' : ''}${k === todayIso() ? ' today' : ''}" ${future ? 'disabled' : ''} aria-label="${esc(fmtLong(k))}${e && e.a != null ? ', ' + Q.a.labels[e.a - 1] : ''}">${d}</button>`;
  }
  return `<article class="card sky"><h3 class="section-title">${esc(t.toLocaleDateString('fr-FR', { month: 'long', year: 'numeric' }))} · anxiété du jour</h3><div class="cal">${cells}</div>
    <div class="legend">Calme ${[1, 2, 3, 4, 5].map(n => `<i style="background:var(--w${n})"></i>`).join('')} Tendu</div></article>`;
}

function plant(n) {
  const base = '<ellipse class="soil" cx="20" cy="35" rx="13" ry="4"/>';
  if (!n) return `<svg class="plant" viewBox="0 0 40 40" aria-hidden="true">${base}</svg>`;
  let g = '<path class="st" d="M20 34V' + (n === 1 ? 26 : n === 2 ? 18 : 14) + '"/>';
  if (n === 1) g += '<ellipse class="lf" cx="16" cy="26" rx="4.5" ry="2.8" transform="rotate(-25 16 26)"/><ellipse class="lf" cx="24" cy="26" rx="4.5" ry="2.8" transform="rotate(25 24 26)"/>';
  if (n >= 2) g += '<ellipse class="lf" cx="14" cy="26" rx="5.5" ry="3" transform="rotate(-25 14 26)"/><ellipse class="lf" cx="26" cy="22" rx="5.5" ry="3" transform="rotate(25 26 22)"/>';
  if (n === 3) g += '<g class="fl"><circle cx="20" cy="9" r="4"/><circle cx="14.5" cy="13" r="4"/><circle cx="25.5" cy="13" r="4"/><circle cx="16.5" cy="19" r="0"/></g><circle class="ct" cx="20" cy="12.5" r="3"/>';
  return `<svg class="plant" viewBox="0 0 40 40" aria-hidden="true">${base}${g}</svg>`;
}
function garden() {
  const t = todayIso(); let cells = '', n3 = 0;
  for (let i = 27; i >= 0; i--) {
    const d = addDays(t, -i), e = getEntry(d) || {};
    const n = [e.a, e.s, e.d].filter(v => v != null).length; if (n === 3) n3++;
    cells += `<div title="${esc(fmtShort(d))}">${plant(n)}</div>`;
  }
  return `<article class="card sunny"><h3 class="section-title">Mon jardin · 28 derniers jours</h3><div class="garden">${cells}</div>
    <p class="hint" style="margin-top:10px">Chaque réponse fait pousser la plante du jour. Les jours vides restent simplement de la terre, sans pression.${n3 ? ' ' + n3 + ' fleur' + (n3 > 1 ? 's' : '') + ' ce mois-ci.' : ''}</p></article>`;
}
function insight() {
  const rows = Object.values(state.entries).filter(e => e.s != null);
  const good = rows.filter(e => e.s >= 3), poor = rows.filter(e => e.s <= 1);
  if (good.length < 3 || poor.length < 3) return '';
  const m = (r, k) => mean(r.filter(e => e[k] != null).map(e => e[k]));
  const dg = m(good, 'd'), dp = m(poor, 'd'), ag = m(good, 'a'), ap = m(poor, 'a');
  const out = [];
  if (dg != null && dp != null && dg - dp >= 0.5) out.push(`les jours où tu dors plus de 7 h, tu as plus de facilité à te mettre aux tâches importantes (${num(dg)} contre ${num(dp)} sur 5)`);
  if (ag != null && ap != null && ap - ag >= 0.5) out.push(`ton anxiété semble plus basse après une bonne nuit (${num(ag)} contre ${num(ap)} sur 5)`);
  if (!out.length) return '';
  return `<article class="card rosy insight"><h3 class="section-title">Une tendance</h3><p>Tu sembles avoir un lien entre sommeil et énergie : ${out.join(' ; ')}.</p><p class="hint">Ce sont des tendances observées sur tes réponses, pas un diagnostic.</p></article>`;
}

function renderTrends() {
  const total = Object.keys(state.entries).length;
  let html = `<div class="range" role="group" aria-label="Période">${[7, 30, 90].map(n => `<button type="button" aria-pressed="${n === range}" data-r="${n}">${n} jours</button>`).join('')}</div>`;
  if (!total) {
    html += `<article class="card"><p class="empty-note">Aucune donnée pour l’instant. Réponds à trois questions dans l’onglet Jour, les courbes apparaîtront ici.</p></article>`;
  } else {
    html += `<p class="hint">Points : chaque jour. Trait épais : moyenne glissante sur 7 jours, qui gomme les hauts et les bas d’une seule journée.</p>`;
    html += insight() + monthCal() + garden();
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
  document.querySelectorAll('.cal button[data-d]').forEach(b => b.onclick = () => { cur = b.dataset.d; location.hash = '#today'; });
  document.querySelectorAll('.range button[data-r]').forEach(b => b.onclick = () => { range = +b.dataset.r; renderTrends(); });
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
