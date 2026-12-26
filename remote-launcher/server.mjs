// Petit service web (sans dépendance) : depuis le téléphone, relancer les sessions
// `claude --remote-control` des projets du PC. Voir SPECS.md.
import http from 'node:http';
import { execFile } from 'node:child_process';
import { readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs';
import { randomBytes, timingSafeEqual } from 'node:crypto';
import { homedir } from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const PORT = Number(process.env.LAUNCHER_PORT || 8765);
const ICI = path.dirname(fileURLToPath(import.meta.url));
const PROJETS = [
  { id: 'mon-materiel', label: 'Matériel' },
  { id: 'mon-local', label: 'Local' },
  { id: 'mon-traiteur', label: 'Traiteur' },
  { id: 'niafrond.github.io', label: 'niafrond.github.io' },
];
const session = (id) => id.replaceAll('.', '_');

// Jeton secret : hors du dépôt (public), créé au premier lancement.
const fichierJeton = path.join(homedir(), '.config', 'claude-launcher', 'token');
if (!existsSync(fichierJeton)) {
  mkdirSync(path.dirname(fichierJeton), { recursive: true });
  writeFileSync(fichierJeton, randomBytes(24).toString('hex') + '\n', { mode: 0o600 });
}
const JETON = readFileSync(fichierJeton, 'utf8').trim();

const jetonValide = (v) => {
  const a = Buffer.from(String(v || '')), b = Buffer.from(JETON);
  return a.length === b.length && timingSafeEqual(a, b);
};
const cookieJeton = (req) => /(?:^|;\s*)lt=([^;]+)/.exec(req.headers.cookie || '')?.[1];

const sh = (cmd, args) => new Promise((ok) =>
  execFile(cmd, args, { timeout: 20000 }, (err, out, errout) => ok({ ok: !err, out: out || '', err: errout || '' })));

async function etat(p) {
  const n = session(p.id);
  const vivante = (await sh('tmux', ['has-session', '-t', `=${n}`])).ok;
  let fin = '';
  if (vivante) fin = (await sh('tmux', ['capture-pane', '-p', '-t', `=${n}:`, '-S', '-12'])).out.trimEnd();
  return { id: p.id, label: p.label, vivante, fin };
}

const json = (res, code, obj) => { res.writeHead(code, { 'content-type': 'application/json' }); res.end(JSON.stringify(obj)); };

http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x');
  // Jeton dans l'URL (favori du téléphone) → cookie, puis on nettoie l'adresse.
  if (req.method === 'GET' && url.searchParams.has('t')) {
    if (!jetonValide(url.searchParams.get('t'))) { res.writeHead(403); return res.end('Jeton invalide'); }
    res.writeHead(302, { 'set-cookie': `lt=${JETON}; Path=/; Max-Age=31536000; HttpOnly; SameSite=Strict`, location: '/' });
    return res.end();
  }
  if (!jetonValide(cookieJeton(req))) {
    res.writeHead(401, { 'content-type': 'text/plain; charset=utf-8' });
    return res.end('Accès refusé. Ouvre l’adresse avec ?t=<jeton> (voir ~/.config/claude-launcher/token).');
  }
  if (req.method === 'GET' && url.pathname === '/') {
    res.writeHead(200, { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store' });
    return res.end(readFileSync(path.join(ICI, 'index.html')));
  }
  if (req.method === 'GET' && url.pathname === '/api/etat') return json(res, 200, await Promise.all(PROJETS.map(etat)));
  const m = req.method === 'POST' && /^\/api\/([^/]+)\/(start|restart|stop)$/.exec(url.pathname);
  if (m) {
    const id = decodeURIComponent(m[1]);
    if (!PROJETS.some((p) => p.id === id)) return json(res, 404, { erreur: 'projet inconnu' });
    const r = await sh('bash', [path.join(ICI, 'session.sh'), m[2], id]);
    return json(res, r.ok ? 200 : 500, { ok: r.ok, erreur: r.err });
  }
  res.writeHead(404); res.end();
}).listen(PORT, '0.0.0.0', () => console.log(`Claude launcher sur :${PORT}`));
