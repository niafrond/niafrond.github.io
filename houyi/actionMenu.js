// Menu d'actions « à la demande » (portrait) : en combat, les attaques / sorts / objets sont cachés par défaut. Toucher un personnage de la ligne
// des classes ouvre SES actions à la place de la grille ; dès qu'une action est choisie (ou qu'on touche « Fermer »), le menu se referme et la grille revient.
// Module sans dépendance : le balisage est piloté par des classes du <body> (style-hud.css : « action-menu-gated », « action-menu-open »).
let open = false;
const openListeners = [];
/** `fn` est appelée à chaque ouverture du menu (ex. board.js : abandonne une visée de tuile pas encore payée). */
export const onActionMenuOpen = fn => { openListeners.push(fn); };

const body = () => (typeof document !== 'undefined' ? document.body : null);
function relayout(){
    if(typeof window !== 'undefined') window.dispatchEvent(new Event('resize'));   // la grille réapparaît / disparaît : sa taille de case est recalculée
}
function apply(){
    body()?.classList.toggle('action-menu-open', open);
    relayout();
}

export const isActionMenuOpen = () => open;

/** Active le mode « menu à la demande » (combat en cours, hors tutoriel) ; en sortant du combat, tout est remis à zéro. */
export function syncActionMenu(gated){
    const b = body();
    if(!b) return;
    if(b.classList.contains('action-menu-gated') === gated) return;
    b.classList.toggle('action-menu-gated', gated);
    if(!gated) open = false;
    apply();
}

export function openActionMenu(){ if(!open){ open = true; apply(); openListeners.forEach(fn => fn()); } }
export function closeActionMenu(){ if(open){ open = false; apply(); } }
export function toggleActionMenu(){ open ? closeActionMenu() : openActionMenu(); }

/** Bouton « Fermer » en tête de la zone d'action (créé une fois). */
export function ensureCloseButton(zone){
    if(!zone || zone.querySelector(':scope > #action-menu-close')) return;
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.id = 'action-menu-close';
    btn.className = 'action-menu-close';
    btn.textContent = '✕ Fermer';
    btn.addEventListener('click', closeActionMenu);
    zone.prepend(btn);
}
