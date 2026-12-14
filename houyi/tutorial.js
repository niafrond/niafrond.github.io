/**
 * tutorial.js – Mode tutoriel guidé étape par étape.
 *
 * Ce module n'a aucune importation statique de board.js ou game.js afin
 * d'éviter toute dépendance circulaire à l'initialisation.
 * board.js et game.js importent { tutorialCallbacks } depuis ce fichier.
 */

import { icon } from './icons.js';
import { TUTORIAL_SCRIPT } from './tutorialScript.js';

// ─── Callbacks — appelés par board.js / game.js ────────────────────────────
// board.js et game.js lisent et appellent ces fonctions au moment opportun.
export const tutorialCallbacks = {
    onTileSwap: null,      // (i, j, hadMatch: bool) → void
    onMatch: null,         // (type: string, color: string|null, len: number) → void
    onSpellCast: null,     // () → void
    onEnemyDefeated: null, // () → void
    useDumbAI: false,      // board.js lit ce flag dans enemyMakeMove
    allowSwap: null,       // (i, j, board) → bool : refuse tout échange autre que celui demandé (board.js, selectTile)
    dropProbabilities: null, // { skullProb, combatProb, jokerProb } : répartition des tuiles neuves pendant le tutoriel (board.js)
    enemyHpFloor: 0,       // PV minimaux de l'adversaire (game.js, applyDamage) : plancher qui l'empêche de mourir avant l'étape finale
    noSuggestions: false,  // true : pas de conseil « essayez d'échanger ces deux tuiles » (le tutoriel a ses propres surbrillances)
    dropTile: null,        // (index, board, turn) → tuile | null : tuile neuve imposée à cet emplacement (board.js, remplissage et tirage)
    pickEnemyMove: null,   // (moves) → coup | null : coup de l'adversaire imposé (board.js, enemyMakeRandomMove)
    allowSpell: null,      // (spell) → bool : refuse tout sort autre que celui demandé (game.js, castSpell)
    enemyDecision: null,   // () → décision | null : action imposée à l'adversaire à son tour (gameTurnFlow.js, enemyTurn)
    allowWeapon: null,     // () → bool : refuse l'arme hors de l'étape prévue (game.js, useWeapon)
    onWeaponUsed: null,    // () → void : le joueur vient de frapper avec son arme (game.js, useWeapon)
    allowPotion: null,     // () → bool : refuse la potion hors de l'étape prévue (game.js, drinkPotionAction)
    onPotionUsed: null,    // () → void : le joueur vient de boire une potion, avant la fin de son tour (game.js, drinkPotionAction)
    allowXiuxian: null,    // () → bool : refuse la Xiūxiān hors de l'étape prévue (game.js, activateXiuxian)
    onXiuxian: null,       // () → void : la Xiūxiān de Hou Yi vient d'être déclenchée (game.js, activateXiuxian)
    onPlayerTurn: null,    // ('turn' | 'bonus') → void : le joueur (re)prend la main (gameTurnFlow.js, finishEnemyTurn / finishPlayerTurn)
};

// ─── Constantes internes ───────────────────────────────────────────────────
const TOTAL_STEPS = 21;
const TUTO_SPELL_ID = 'tutorial_fireball';
const TUTORIAL_COMPLETED_KEY = 'houyi_tutorial_done';
const ENEMY_FINISH_HP = 10;      // PV laissés à l'adversaire après le sort : le dernier coup (3 crânes) l'achève
const COLORS = ['red', 'blue', 'green', 'yellow', 'purple'];
const COLOR_FR = { red: 'rouges', blue: 'bleus', green: 'verts', yellow: 'jaunes', purple: 'violets' };
const ENEMY_KEEP_HP = 20;         // PV gardés à Fengmeng avant les coups de crânes et de flèches qui suivent le sort
const ENEMY_MIN_HP_EARLY = 30;   // PV minimaux avant le sort, pour que les premiers coups ne l'achèvent pas

// Répartition des tuiles neuves pendant le tutoriel (le reste = gâteaux de lune) : beaucoup de crânes et de qì,
// ni flèches ni joker, pour que chaque étape se résolve en quelques coups.
const TUTORIAL_DROP_PROBABILITIES = Object.freeze({ skullProb: 0.30, combatProb: 0.05, jokerProb: 0 });

// Plateau et tuiles qui tombent PRÉ-GÉNÉRÉS (tutorialScript.js, produit par tools/build-tutorial-script.mjs) : aucun hasard dans le tutoriel.
// Pour chaque étape d'échange : plateau au début de l'étape, échange attendu et suite exacte des tuiles neuves. Jetons génériques
// (A = couleur du joueur, B = celle de Fengmeng, C = la troisième, D et E = le reste) traduits en vraies couleurs au lancement.
const SCRIPT_BY_STEP = new Map(TUTORIAL_SCRIPT.map(entry => [entry.step, entry]));
export const TUTORIAL_STEP_SCRIPT = SCRIPT_BY_STEP;
let _dropQueue = [];         // tuiles neuves de l'étape en cours, dans l'ordre où le jeu les demande
let _tokens = {};            // jeton → couleur réelle

function _setTokens() {
    const rest = COLORS.filter(c => c !== _myColor && c !== _foeColor && c !== _otherColor);
    _tokens = { A: _myColor, B: _foeColor, C: _otherColor, D: rest[0], E: rest[1] };
}
const _tile = token => _tokens[token] || token;

// Une tuile neuve ne doit jamais former une ligne de 3 avec les tuiles déjà posées (pas de cascade, donc pas de tour bonus).
function _formsLine(board, size, index, tile) {
    const at = (r, c) => (r < 0 || c < 0 || r >= size || c >= size ? undefined : board[r * size + c]);
    const r = Math.floor(index / size), c = index % size;
    const same = (a, b) => a === tile && b === tile;
    return same(at(r, c - 1), at(r, c - 2)) || same(at(r, c + 1), at(r, c + 2)) || same(at(r, c - 1), at(r, c + 1))
        || same(at(r - 1, c), at(r - 2, c)) || same(at(r + 1, c), at(r + 2, c)) || same(at(r - 1, c), at(r + 1, c));
}

// Tuile neuve du tutoriel : la suivante de la file pré-générée de l'étape. File vide (ne devrait jamais arriver) : première couleur
// qui ne forme aucune ligne, toujours la même pour un plateau donné.
export function _dropTile(index, board) {
    if (_dropQueue.length) return _tile(_dropQueue.shift());
    const size = Math.round(Math.sqrt(board.length));
    return COLORS.find(color => !_formsLine(board, size, index, color)) || COLORS[0];
}

const TUTORIAL_SPELL = {
    id: TUTO_SPELL_ID,
    name: 'Flèche d\'entraînement',
    color: 'red',
    type: 'damage',
    cost: 6,
    dmg: 6,
    minLevel: 1,
    description: 'Sort de tutoriel : une flèche enflammée qui inflige 6 dégâts de feu.',
};

// Ennemi tutoriel — mannequin d'entraînement de la cour de Hou Yi, très faible, IA aléatoire, aucun sort
export const TUTORIAL_ENEMY = {
    name: 'Mannequin d\'entraînement',
    level: 1,
    hp: 25,
    maxHp: 25,
    attack: 2,
    defense: 0,
    attributes: { strength: 0, agility: 0, intelligence: 0, stamina: 0, morale: 0 },   // aucune agilité : ni esquive, ni initiative
    mana: { red: 0, blue: 0, green: 0, yellow: 0, purple: 0 },
    manaCaps: { red: 50, blue: 50, green: 50, yellow: 50, purple: 50 },
    spells: [],
    weapon: null,
    abilities: [],
    statusEffects: {},
    bonusTurn: 0,
    inventoryItem: null,
    resistances: {},
    combatPoints: 0,
    useDumbAI: true,
    isTutorialEnemy: true,
    dropProfile: { dropChance: 0, goldMult: 0, weaponChance: 0 },
};

// ─── Scénario ──────────────────────────────────────────────────────────────
// Le duel est écrit d'avance : Hou Yi (J1, le joueur) et Fengmeng (J2) enchaînent des coups prévus. C'est le joueur qui déclenche
// ses propres actions (échange de tuiles, lancer de sort), mais seule l'action demandée est acceptée ; les coups de Fengmeng sont imposés.
//   who   : 'player' | 'enemy'
//   kind  : 'swap' (échange de tuiles) | 'spell' (lancer de sort)
//   match : alignement attendu { type: 'color' | 'skull', len, side: 'me' | 'foe' (couleur du joueur ou de Fengmeng) }
const STEPS = [
    {   // J1 joue en premier : 3 gâteaux de sa couleur
        who: 'player', kind: 'swap', match: { type: 'color', len: 3, side: 'me' }, icon: 'spark',
        title: () => `Combinez trois gâteaux ${COLOR_FR[_myColor]}`,
        desc: () => `Vous jouez en premier ! Échangez les deux <strong>tuiles en surbrillance</strong> pour aligner <strong>3 gâteaux de lune ${COLOR_FR[_myColor]}</strong> : chaque gâteau aligné vous donne du qì ${icon('mana_' + _myColor)}.`,
        done: 'Bravo ! Vous avez gagné du qì.',
    },
    {   // J2 : 3 gâteaux de sa couleur
        who: 'enemy', kind: 'swap', match: { type: 'color', len: 3, side: 'foe' }, icon: 'refresh',
        title: () => "L'ennemi joue : votre barre de classe se recharge",
        desc: () => `Fengmeng joue à son tour sur le même plateau. Il aligne <strong>3 gâteaux de lune ${COLOR_FR[_foeColor]}</strong> et gagne du qì ${icon('mana_' + _foeColor)}, comme vous.<br><strong>Le chargement :</strong> chaque action (arme, sort, objet) vide la barre de votre personnage, qui <strong>se remplit ensuite toute seule</strong>, en temps réel, pendant que le plateau joue. Barre pleine = il peut agir de nouveau ; barre en cours de remplissage = il doit attendre. Regardez-la se remplir pendant que Fengmeng joue.<br>L'ennemi a lui aussi sa barre : quand elle est pleine, il agit. L'Agilité, le Moral, le qì et les compétences raccourcissent le chargement. Si le plateau reste inactif quelques secondes, les chargements se mettent en pause jusqu'au prochain alignement.`,
        done: 'Fengmeng a gagné du qì.',
    },
    {   // J1 : découverte de la réserve de qì (sous le plateau)
        who: 'player', kind: 'info', icon: 'mana', focus: ['#player-stats'],
        title: () => 'Votre réserve de qì',
        desc: () => `Les gâteaux remplissent votre <strong>qì</strong>. Il paie les sorts de sa couleur.`,
        done: '',
    },
    {   // J1 : découverte de la barre d'action (bouton du personnage)
        who: 'player', kind: 'info', icon: 'hourglass', focus: ['#class-picker'],
        title: () => "Votre barre d'action",
        desc: () => `Le bouton de votre personnage montre trois choses :<br>• le <strong>fond qui se remplit</strong> = son chargement : plein et clignotant, il est <strong>prêt à agir</strong> ; sinon, il se recharge encore ;<br>• la fine barre <strong>verte</strong> = ses PV ;<br>• la barre <strong>rouge</strong> = sa jauge de Xiūxiān.<br>Touchez-le pour choisir ses actions dès qu'il est prêt.`,
        done: '',
    },
    {   // J1 : 4 gâteaux (tour bonus)
        who: 'player', kind: 'swap', match: { type: 'color', len: 4, side: 'me' }, icon: 'gift',
        title: () => `Combinez quatre gâteaux ${COLOR_FR[_myColor]}`,
        desc: () => `Un alignement de <strong>4 tuiles ou plus</strong> offre un <strong>tour bonus</strong> : vous rejouez tout de suite, sans que l'adversaire ne joue. Faites <strong>l'échange en surbrillance</strong>.`,
        done: 'Tour bonus ! Vous rejouez tout de suite.',
    },
    {   // J1 : 5 gâteaux de sa couleur : un joker apparaît, et le tour bonus permet de l'utiliser tout de suite
        who: 'player', kind: 'swap', match: { type: 'color', len: 5, side: 'me' }, icon: 'star',
        title: () => `Combinez cinq gâteaux ${COLOR_FR[_myColor]} pour créer un joker`,
        desc: () => `Un alignement de <strong>5 tuiles</strong> fait apparaître un <strong>joker</strong>, qui remplace n'importe quelle tuile, et offre un tour bonus. Faites <strong>l'échange en surbrillance</strong>.`,
        done: 'Un joker est apparu ! Utilisez-le tout de suite.',
    },
    {   // J1 : utilise le joker pour avoir des tuiles rouges
        who: 'player', kind: 'swap', match: { type: 'color', len: 3, side: 'me' }, icon: 'star',
        title: () => `Utilisez le joker : trois gâteaux ${COLOR_FR[_myColor]}`,
        desc: () => `Le joker remplace n'importe quelle tuile : alignez-le avec <strong>2 gâteaux ${COLOR_FR[_myColor]}</strong> pour obtenir du qì ${icon('mana_' + _myColor)}, doublé grâce au joker. Faites <strong>l'échange en surbrillance</strong>.`,
        done: 'Le joker a doublé votre qì !',
    },
    {   // J2 : coup tranquille
        who: 'enemy', kind: 'swap', match: { type: 'color', len: 3, side: 'foe' }, icon: 'refresh',
        title: () => "L'ennemi joue",
        desc: () => `Fengmeng joue un coup tranquille sur le plateau.`,
        done: '',
    },
    {   // J1 : découverte de la fiche de l'adversaire (portrait, sorts et arme à droite)
        who: 'player', kind: 'info', icon: 'eye', focus: ['#enemy-stats'],
        title: () => 'Connaître son adversaire',
        desc: () => `<strong>Appui long</strong> ici : la fiche de l'ennemi et sa faiblesse.`,
        done: '',
    },
    {   // J1 : lance un sort
        who: 'player', kind: 'spell', icon: 'bow', hp: 'min',
        title: () => 'Lancez votre sort',
        desc: () => `Vous avez assez de qì ${icon('mana_' + (_tutoSpell?.color || _myColor))} ! Cliquez sur le bouton du sort <strong>« ${_tutoSpell?.name || 'sort'} »</strong> en bas pour le lancer. Les échanges de tuiles sont suspendus.`,
        done: 'Votre flèche a atteint sa cible : Fengmeng n\'a plus que 10 PV !',
    },
    {   // J2 : lance un sort, J1 le bloque
        who: 'enemy', kind: 'spell', spell: 'damage', icon: 'shield',
        title: () => "L'ennemi joue",
        desc: () => `Fengmeng lance un sort, mais votre défense vous permet de <strong>bloquer</strong> le coup : un blocage total annule les dégâts, une parade les réduit.`,
        done: 'Blocage réussi : votre Défense annule parfois les coups ennemis !',
    },
    {   // J1 : 3 crânes
        who: 'player', kind: 'swap', match: { type: 'skull', len: 3 }, icon: 'skull', hp: 'keep',
        title: () => 'Combinez trois crânes',
        desc: () => `Alignez <strong>3 crânes ${icon('skull')}</strong> pour blesser Fengmeng. Faites <strong>l'échange en surbrillance</strong>.`,
        done: 'Fengmeng a encaissé vos crânes !',
    },
    {   // J2 : 3 crânes (le joueur subit des dégâts)
        who: 'enemy', kind: 'swap', match: { type: 'skull', len: 3 }, icon: 'skull',
        title: () => "L'ennemi joue",
        desc: () => `Fengmeng aligne <strong>3 crânes ${icon('skull')}</strong> : vous <strong>subissez des dégâts</strong>. Surveillez vos PV !`,
        done: 'Aïe ! Vous avez perdu des PV.',
    },
    {   // J1 : déclenche sa Xiūxiān (jauge remplie par les coups reçus ; offerte pleine si besoin)
        who: 'player', kind: 'xiuxian', icon: 'anger', hp: 'keep', focus: ['#xiu-button'],
        title: () => 'Déclenchez votre Xiūxiān',
        desc: () => `Les coups reçus remplissent la jauge. Pleine : touchez <strong>« Xiūxiān »</strong>.`,
        done: 'Xiūxiān ! Hou Yi entre en transe.',
    },
    {   // J1 : boit une potion (fin de son tour)
        who: 'player', kind: 'potion', icon: 'potion', focus: ['#potion-buttons'],
        title: () => 'Buvez une potion',
        desc: () => `Les PV ne remontent pas seuls : <strong>« Objet »</strong> puis la potion.`,
        done: 'Vous avez récupéré des PV.',
    },
    {   // J2 : sort d'altération (Maudit), non bloqué
        who: 'enemy', kind: 'spell', spell: 'alteration', icon: 'ghost',
        title: () => "L'ennemi joue",
        desc: () => `Fengmeng lance un sort qui vous <strong>maudit</strong>.`,
        done: 'Vous êtes maudit !',
    },
    {   // J1 : découverte des altérations (pastilles dans le bouton du personnage)
        who: 'player', kind: 'info', icon: 'ghost', focus: ['#class-picker'],
        title: () => 'Les altérations',
        desc: () => `Une <strong>pastille</strong> : vous êtes maudit pour quelques tours.`,
        done: '',
    },
    {   // J1 : 4 flèches (tuiles d'action) : tour bonus, il utilise son arme tout de suite
        who: 'player', kind: 'swap', match: { type: 'combat', len: 4 }, icon: 'arrow', hp: 'keep',
        title: () => 'Combinez quatre flèches',
        desc: () => `Votre arme se déclenche avec des <strong>flèches ${icon('arrow')}</strong> : alignez <strong>4 tuiles d'action</strong> pour en gagner, et gagner un tour bonus pour frapper tout de suite. Faites <strong>l'échange en surbrillance</strong>.`,
        done: 'Tour bonus ! Frappez tout de suite avec votre arme.',
    },
    {   // J1 : frappe avec son arme (flèches offertes si besoin)
        who: 'player', kind: 'weapon', icon: 'bow',
        title: () => 'Utilisez votre arme',
        desc: () => `Vous avez gagné des flèches ${icon('arrow')} : cliquez sur <strong>« ${_game?.player?.equippedWeapon?.name || 'votre arme'} »</strong> en bas pour frapper. Les échanges de tuiles sont suspendus.`,
        done: 'Touché ! Votre arme frappe sans qu\'il faille aligner de crânes.',
    },
    {   // J2 : un petit coup sans danger
        who: 'enemy', kind: 'swap', match: { type: 'color', len: 3, side: 'other' }, icon: 'refresh',
        title: () => "L'ennemi joue",
        desc: () => `Fengmeng joue un dernier coup tranquille sur le plateau.`,
        done: '',
    },
    {   // J1 : 3 crânes, Fengmeng perd
        who: 'player', kind: 'swap', match: { type: 'skull', len: 3 }, icon: 'bow', hp: 'finish',
        title: () => 'Combinez trois crânes',
        desc: () => `Il ne reste que quelques PV à Fengmeng : alignez <strong>3 crânes ${icon('skull')}</strong> pour remporter la victoire ! Faites <strong>l'échange en surbrillance</strong>.`,
        done: '',
    },
];

// Étapes dont l'explication (#tutorial-desc) est affichée sous le titre : découvertes et nouvelles actions. Les autres n'affichent que le titre.
const EXPLAINED_KINDS = new Set(['info', 'xiuxian', 'potion']);

// Sorts de Fengmeng : un petit sort de dégâts de sa couleur, que le joueur bloque, puis un sort qui maudit Hou Yi (altération, non bloquée).
function _foeSpell(kind) {
    if (kind === 'alteration') {
        return { id: 'tutorial_foe_curse', name: 'Marque de Fengmeng', color: _foeColor, cost: 3, effect: 'alterEnemy', alteration: 'cursed', duration: 3, minLevel: 1, description: 'Sort de tutoriel : maudit la cible 3 tours.' };
    }
    return { id: 'tutorial_foe_spell', name: 'Rafale de Fengmeng', color: _foeColor, type: 'damage', cost: 3, dmg: 6, minLevel: 1, description: 'Sort de tutoriel.' };
}

// ─── État interne ──────────────────────────────────────────────────────────
let _active = false;
let _step = 0;                // 1..TOTAL_STEPS : étape du scénario en cours
let _spellInjected = false;
let _tutoSpell = null;       // sort offensif utilisé à l'étape 6 (sort du joueur, ou sort d'entraînement injecté)
let _myColor = 'red';        // couleur des gâteaux du joueur (celle de son sort)
let _foeColor = 'blue';      // couleur des gâteaux de Fengmeng
let _otherColor = 'green';   // troisième couleur (dernier coup de Fengmeng)
let _target = null;          // { from, to } : échange attendu à l'étape en cours (joueur) ou joué par Fengmeng
let _enemyActed = false;     // Fengmeng a déjà joué son coup prévu à ce tour (un éventuel tour bonus imprévu est libre)
let _freeMove = false;       // tour bonus imprévu du joueur : un échange libre est accepté
let _highlightedElements = [];
let _highlightTimer = null;
let _game = null;
let _bm = null;
let _mm = null;

const _cur = () => STEPS[_step - 1] || null;

// ─── API publique ──────────────────────────────────────────────────────────

export function isTutorialActive() {
    return _active;
}

export function getTutorialStep() {
    return _step;
}

export function hasTutorialBeenCompleted() {
    try {
        return localStorage.getItem(TUTORIAL_COMPLETED_KEY) === '1';
    } catch (_) {
        return false;
    }
}

/**
 * Affiche le modal de proposition du tutoriel.
 * @param {Function} [onDecline] - callback si le joueur refuse
 */
export function proposeTutorial(onDecline) {
    if (hasTutorialBeenCompleted()) {
        onDecline?.();
        return;
    }
    const modal = document.getElementById('tutorial-proposal-modal');
    if (!modal) {
        onDecline?.();
        return;
    }

    modal.classList.add('active');

    const yesBtn = document.getElementById('tutorial-proposal-yes');
    const noBtn = document.getElementById('tutorial-proposal-no');

    const cleanup = () => {
        modal.classList.remove('active');
        if (yesBtn) yesBtn.onclick = null;
        if (noBtn) noBtn.onclick = null;
    };

    if (yesBtn) {
        yesBtn.onclick = () => {
            cleanup();
            startTutorial();
        };
    }
    if (noBtn) {
        noBtn.onclick = () => {
            cleanup();
            onDecline?.();
        };
    }
}

/**
 * Démarre le tutoriel (combat guidé étape par étape).
 */
let _duelEnemy = null;

export function startTutorial(opts = {}) {
    if (_active) return;
    _duelEnemy = opts.enemy || null;
    _active = true;
    _step = 1;
    tutorialCallbacks.useDumbAI = true;
    tutorialCallbacks.dropProbabilities = TUTORIAL_DROP_PROBABILITIES;
    tutorialCallbacks.noSuggestions = true;
    tutorialCallbacks.enemyHpFloor = 1;   // l'adversaire ne meurt qu'à l'étape finale
    tutorialCallbacks.dropTile = _dropTile;
    tutorialCallbacks.pickEnemyMove = _pickScriptedEnemyMove;
    tutorialCallbacks.enemyDecision = _enemyDecision;
    tutorialCallbacks.onPlayerTurn = _onPlayerTurn;
    _dropQueue = [];
    _target = null;

    _injectTutorialSpell().then(() => {
        _startTutorialCombat();
    });
}

/**
 * Quitte le tutoriel immédiatement.
 */
export function quitTutorial() {
    if (!_active) return;
    _stopHighlightLoop();
    _cleanupHighlights();
    _hideOverlay();
    _clearHooks();
    _resetCallbacks();
    _active = false;
    _step = 0;
    _removeTutorialSpell();
    import('./game.js').then(m => {
        m.log('Tutoriel quitté. Bonne chance, archer !');
    });
}

/**
 * Initialise les listeners des boutons du tutoriel (à appeler dans init()).
 */
export function initTutorialUI() {
    // Bouton replier / déplier : l'aide ne doit jamais gêner l'accès aux boutons
    const toggleBtn = document.getElementById('tutorial-toggle-btn');
    if (toggleBtn) {
        toggleBtn.addEventListener('click', () => {
            const overlay = document.getElementById('tutorial-overlay');
            const collapsed = overlay?.classList.toggle('collapsed');
            toggleBtn.textContent = collapsed ? '+' : '–';
        });
    }

    // Bouton « Compris » : termine une étape de découverte
    document.getElementById('tutorial-next-btn')?.addEventListener('click', _acknowledgeInfo);

    // Bouton "Quitter le tutoriel" dans l'overlay
    const quitBtn = document.getElementById('tutorial-quit-btn');
    if (quitBtn) {
        quitBtn.addEventListener('click', () => {
            if (confirm('Êtes-vous sûr de vouloir quitter le tutoriel ?')) {
                quitTutorial();
            }
        });
    }

    // Bouton de lancement manuel du tutoriel (si présent dans le DOM)
    const startBtn = document.getElementById('tutorial-start-btn');
    if (startBtn) {
        startBtn.addEventListener('click', () => {
            if (!_active) startTutorial();
        });
    }
}

// ─── Mise en place du combat tutoriel ─────────────────────────────────────

function _findOffensiveSpell(player) {
    return (player.activeSpells || []).find(sp => sp && sp.type === 'damage' && sp.dmg > 0 && !sp.effect && sp.color && sp.cost);
}

async function _injectTutorialSpell() {
    const m = await import('./game.js');
    _spellInjected = false;
    _tutoSpell = _findOffensiveSpell(m.player);
    // Le joueur a normalement déjà un sort offensif ; sinon on lui prête le sort d'entraînement.
    if (!_tutoSpell) {
        _spellInjected = true;
        _tutoSpell = TUTORIAL_SPELL;
        m.player.spells = [TUTORIAL_SPELL, ...(m.player.spells || []).filter(s => s.id !== TUTO_SPELL_ID)];
        m.player.availableSpells = [TUTORIAL_SPELL, ...(m.player.availableSpells || []).filter(s => s.id !== TUTO_SPELL_ID)];
        m.player.activeSpells = [TUTORIAL_SPELL, ...(m.player.activeSpells || []).filter(s => s.id !== TUTO_SPELL_ID)].slice(0, 4);
    }
    // Les gâteaux du joueur sont de la couleur de son sort (rouge pour le sort d'entraînement) ; Fengmeng prend une autre couleur.
    _myColor = COLORS.includes(_tutoSpell.color) ? _tutoSpell.color : 'red';
    _foeColor = _myColor === 'blue' ? 'green' : 'blue';
    _otherColor = COLORS.find(c => c !== _myColor && c !== _foeColor);
}

async function _removeTutorialSpell() {
    if (!_spellInjected) return; // le joueur avait déjà son sort offensif, ne rien toucher
    _spellInjected = false;
    try {
        const m = await import('./game.js');
        m.player.spells = (m.player.spells || []).filter(s => s.id !== TUTO_SPELL_ID);
        m.player.activeSpells = (m.player.activeSpells || []).filter(s => s.id !== TUTO_SPELL_ID);
        m.player.availableSpells = (m.player.availableSpells || []).filter(s => s.id !== TUTO_SPELL_ID);
        m.createSpellButtons?.();
    } catch (_) { /* ignore */ }
}

function _startTutorialCombat() {
    Promise.all([import('./game.js'), import('./board.js'), import('./matchMechanics.js')]).then(([g, b, mm]) => {
        _game = g; _bm = b; _mm = mm;
        const { startNewCombat, updateStats, createSpellButtons, log } = g;

        // Démarrer le duel d'entraînement
        let enemy = TUTORIAL_ENEMY;
        if (_duelEnemy) {
            // Duel contre un vrai adversaire (Fengmeng) : on garde son identité mais on l'adoucit pour apprendre.
            enemy = Object.assign(_duelEnemy, {
                hp: Math.min(_duelEnemy.hp, 40), maxHp: Math.min(_duelEnemy.maxHp, 40),
                attack: Math.min(_duelEnemy.attack, 4), defense: 0,
                spells: [], abilities: [], useDumbAI: true, isTutorialEnemy: true, duel: null,   // pas de pièges ni de tirs rapides
                attributes: { ..._duelEnemy.attributes, agility: 0, morale: 0 }   // ni agilité ni moral (l'initiative les additionne) : Hou Yi (J1) joue en premier
            });
            _duelEnemy = null;
        }
        enemy.prep = { tags: [], lines: [], playerBonusPA: 0, enemyBonusPA: 0, playerFirst: true, enemyFirst: false, enemyStatus: null, playerStatus: null, weaknessRevealed: false, boardBoost: null };   // le joueur ouvre toujours le tuto, jamais d'embuscade
        startNewCombat(enemy);
        // La barre de chargement ne bloque rien dans le tutoriel : elle démarre pleine et le reste (seule l'étape 2 la vide une fois, pour la montrer).
        const charge = g.gameState.charge;
        Object.keys(charge?.ready || {}).forEach(id => { charge.ready[id] = charge.now; });

        _setTokens();
        _game.player.tutorialDeterministic = true;   // ni critique ni blocage au hasard (le seul blocage est celui du scénario)
        b.generateBoard();
        updateStats();
        createSpellButtons();
        log('Duel d\'entraînement ! Suivez les instructions dans le panneau en bas à droite.');

        // Afficher les éléments de combat et basculer sur l'onglet combat
        document.querySelector('.stats-container').style.display = 'flex';
        document.getElementById('board').style.display = 'grid';
        document.getElementById('spells-container').style.display = 'flex';

        document.querySelectorAll('.tab-panel').forEach(p => p.classList.remove('active'));
        document.querySelectorAll('.tab-btn').forEach(b => b.classList.remove('active'));
        document.getElementById('tab-combat')?.classList.add('active');
        const firstTabBtn = document.querySelectorAll('.tab-btn')[0];
        if (firstTabBtn) firstTabBtn.classList.add('active');

        // Afficher l'overlay et lancer le scénario : Hou Yi joue en premier
        const total = document.getElementById('tutorial-step-total');
        if (total) total.textContent = TOTAL_STEPS;
        _renderOverlay();
        _step = 1;
        _enemyActed = false;
        _freeMove = false;
        _installHooks();
        _beginPlayerStep();
    });
}

// ─── Coups prévus ─────────────────────────────────────────────────────────

// Prépare l'étape d'échange en cours à partir du script pré-généré : plateau attendu (remis en place s'il a divergé), file des tuiles
// neuves, échange à faire. Renvoie { from, to } ou null (étape sans échange).
function _prepareMove() {
    const entry = SCRIPT_BY_STEP.get(_step);
    if (!entry) return null;
    const expected = entry.board.map(_tile);
    const live = _bm.board;
    if (live.length !== expected.length || expected.some((t, i) => live[i] !== t)) _bm.applyBoard(expected);
    _dropQueue = entry.drops.map(_tile);
    return { from: entry.swap[0], to: entry.swap[1] };
}

// ─── Gestion des étapes ────────────────────────────────────────────────────

// Début d'une étape du joueur : on prépare le plateau (ou le qì) et on affiche la consigne.
function _beginPlayerStep() {
    if (!_active || !_game) return;
    const step = _cur();
    if (!step || step.who !== 'player') return;
    _cleanupHighlights();
    _stopHighlightLoop();
    _enemyActed = false;
    _game.player.tutorialBlock = null;
    _installHooks();
    _adjustEnemyHp();
    _target = null;
    _updateOverlay(_step);

    if (step.kind === 'swap') {
        _target = _prepareMove();
        _startHighlightLoop();
    } else if (step.kind === 'spell' && _tutoSpell) {
        // Le joueur doit avoir assez de qì pour lancer le sort demandé
        const spell = _tutoSpell;
        if ((_game.player.mana[spell.color] || 0) < spell.cost) {
            _game.player.mana[spell.color] = spell.cost;
            _game.updateStats();
            _game.log(`Tutoriel : le qì ${spell.color} nécessaire pour lancer ${spell.name} vous est offert !`);
        }
        _game.createSpellButtons();   // met à jour l'affichage (bouton actif)
        setTimeout(() => { if (_active && _cur() === step) _highlightSpellButtons(); }, 400);
    }
    if (step.kind === 'info') {
        setTimeout(() => { if (_active && _cur() === step) _highlightFocus(step); }, 300);
    }
    if (step.kind === 'xiuxian') {
        // La jauge se remplit en subissant des dégâts ; si les coups reçus n'ont pas suffi, elle est offerte pleine.
        if (Math.floor(_game.player.rage || 0) < 100) {
            _game.player.rage = 100;
            _game.log('Tutoriel : votre jauge de Xiūxiān est pleine !');
        }
        _game.updateStats();
        setTimeout(() => { if (_active && _cur() === step) _highlightFocus(step); }, 400);
    }
    if (step.kind === 'potion') {
        // Il faut une potion et des PV à soigner : la potion est offerte si le sac est vide, et Hou Yi n'est jamais à PV pleins ici.
        const hero = _game.player;
        hero.potions = { small: 0, medium: 0, large: 0, ...(hero.potions || {}) };
        if (!(hero.potions.small > 0)) {
            hero.potions.small = 1;
            _game.log('Tutoriel : une petite potion vous est offerte !');
        }
        if (hero.hp >= hero.maxHp) hero.hp = Math.max(1, hero.maxHp - Math.max(3, Math.round(hero.maxHp * 0.2)));
        _game.updateStats();
        document.dispatchEvent(new Event('potions-changed'));
        setTimeout(() => { if (_active && _cur() === step) _highlightFocus(step); }, 400);
    }
    if (step.kind === 'weapon') {
        // Filet de sécurité : si les flèches gagnées ne suffisent pas pour l'arme équipée (arme plus chère), on complète.
        const weapon = _game.player.equippedWeapon;
        if (weapon && (_game.player.combatPoints || 0) < weapon.actionPoints) {
            _game.player.combatPoints = weapon.actionPoints;
            _game.log(`Tutoriel : les flèches nécessaires pour utiliser ${weapon.name} vous sont offertes !`);
        }
        _game.updateStats();
        import('./gameInventoryTabs.js').then(m => {
            m.createWeaponButton?.();
            setTimeout(() => { if (_active && _cur() === step) _highlightWeaponButton(); }, 300);
        });
    }
}

// Étape 2 : la classe de Hou Yi se recharge sous les yeux du joueur (barre vidée puis remplie pendant le coup de Fengmeng), une seule fois.
async function _demoCharge() {
    try {
        const [classCharge, spellList] = await Promise.all([import('./classCharge.js'), import('./gameSpellList.js')]);
        const charge = _game?.gameState?.charge;
        if (!_active || !charge) return;
        Object.keys(charge.ready).forEach(id => classCharge.spendClass(charge, _game.player, id, spellList.chargeFactor()));
        _game.createSpellButtons();
    } catch (_) { /* démonstration facultative */ }
}

// Action imposée à Fengmeng à son tour (appelée par enemyTurn, à la place de la décision de l'IA).
function _enemyDecision() {
    const step = _cur();
    const idle = { action: 'board', data: {}, thinkingTime: 700, reason: 'hésite', isStupid: false, randomBoardMove: true };
    if (!_active || !_game || !step || step.who !== 'enemy' || _enemyActed) return _active ? idle : null;
    _enemyActed = true;
    _cleanupHighlights();
    _stopHighlightLoop();
    _updateOverlay(_step);
    if (_step === 2) _demoCharge();

    if (step.kind === 'spell') {
        const spell = _foeSpell(step.spell);
        const foe = _game.enemy;
        foe.spells = [spell];
        if ((foe.mana[spell.color] || 0) < spell.cost) foe.mana[spell.color] = spell.cost;   // il a de quoi lancer son sort
        if (step.spell === 'damage') _game.player.tutorialBlock = 'total';                    // Hou Yi bloque le coup (consommé par le tirage)
        _game.updateStats();
        return { action: 'spell', data: { spell, score: 100 }, thinkingTime: 900, reason: 'sort du tutoriel', isStupid: false };
    }
    _target = _prepareMove();
    return { ...idle, thinkingTime: 900, reason: 'coup prévu' };
}

// Coup de Fengmeng : l'échange prévu s'il existe, sinon le moins dangereux (jamais de crâne ni de tour bonus).
function _pickScriptedEnemyMove(moves) {
    if (_active && _cur()?.who === 'enemy' && _target) {
        const planned = moves.find(m => m.from === _target.from && m.to === _target.to) || moves.find(m => m.from === _target.to && m.to === _target.from);
        if (planned) return planned;
    }
    return moves[0] || null;
}

// Le joueur reprend la main : fin de l'étape de Fengmeng (tour normal) ou nouvelle action du joueur (tour bonus).
function _onPlayerTurn(reason) {
    if (!_active || !_game) return;
    _enemyActed = false;
    _game.player.tutorialBlock = null;
    const step = _cur();
    if (!step) return;
    if (step.who === 'enemy') {
        if (reason === 'bonus') {   // tour bonus imprévu (cascade) : le joueur rejoue librement, le scénario reprend ensuite
            _freeMove = true;
            _game.log('Tour bonus : rejouez librement.');
            return;
        }
        _step++;                    // l'étape de Fengmeng est terminée
        if (step.done) _showFeedbackBanner(step.done, null);
    }
    _beginPlayerStep();
}

// L'action demandée au joueur est faite : on passe à l'étape suivante (Fengmeng joue, ou le joueur enchaîne).
function _completePlayerStep() {
    if (!_active) return;
    const step = _cur();
    _cleanupHighlights();
    _stopHighlightLoop();
    _target = null;
    if (_step >= TOTAL_STEPS) return;   // dernier coup : la victoire termine le tutoriel (onEnemyDefeated)
    _step++;
    if (step?.done) _showFeedbackBanner(step.done, null);
    _updateOverlay(_step);
    // Découverte ou Xiūxiān : le tour du joueur continue, l'étape suivante (à lui) commence tout de suite.
    if ((step?.kind === 'info' || step?.kind === 'xiuxian') && _cur()?.who === 'player') _beginPlayerStep();
}

/** « Compris » : fin d'une étape de découverte. */
function _acknowledgeInfo() {
    const step = _cur();
    if (!_active || step?.who !== 'player' || step.kind !== 'info') return;
    _completePlayerStep();
}

/**
 * Règle les PV de Fengmeng pour que le scénario tienne : assez pour encaisser les premiers coups, 10 PV après le sort, et le
 * dernier coup (3 crânes) l'achève.
 */
function _adjustEnemyHp() {
    const foe = _game?.enemy;
    if (!foe) return;
    const hp = _cur()?.hp;
    if (hp === 'min') {
        foe.hp = Math.max(foe.hp, ENEMY_MIN_HP_EARLY);
        foe.maxHp = Math.max(foe.maxHp, foe.hp);
    } else if (hp === 'keep') {   // ni plancher à 1 PV ni mort : on lui garde de quoi encaisser les coups suivants
        foe.hp = Math.max(foe.hp, ENEMY_KEEP_HP);
        foe.maxHp = Math.max(foe.maxHp, foe.hp);
    } else if (hp === 'finish') {
        foe.hp = Math.max(1, Math.min(foe.hp, ENEMY_FINISH_HP));
        tutorialCallbacks.enemyHpFloor = 0;   // dernier coup : il peut mourir
    } else {
        return;
    }
    _game.updateStats();
}

function _completeTutorial() {
    _stopHighlightLoop();
    _clearHooks();
    _cleanupHighlights();
    _hideOverlay();
    _resetCallbacks();
    const wasActive = _active;
    _active = false;
    _step = 0;

    if (wasActive) {
        try {
            localStorage.setItem(TUTORIAL_COMPLETED_KEY, '1');
        } catch (_) { /* ignore */ }

        _showFeedbackBanner('Tutoriel terminé ! Que vos flèches soient justes !', null, true);
        import('./game.js').then(m => {
            m.log('Tutoriel terminé ! Vous maîtrisez les bases. Les dix soleils vous attendent !');
        });
        _removeTutorialSpell();
    }
}

function _resetCallbacks() {
    tutorialCallbacks.useDumbAI = false;
    tutorialCallbacks.dropProbabilities = null;
    tutorialCallbacks.noSuggestions = false;
    tutorialCallbacks.enemyHpFloor = 0;
    tutorialCallbacks.dropTile = null;
    tutorialCallbacks.pickEnemyMove = null;
    tutorialCallbacks.enemyDecision = null;
    tutorialCallbacks.onPlayerTurn = null;
    if (_game?.player) { _game.player.tutorialBlock = null; _game.player.tutorialDeterministic = false; }
}

// ─── Hooks ────────────────────────────────────────────────────────────────

function _installHooks() {
    _clearHooks();

    // Victoire : le tutoriel est terminé (Fengmeng est réglé pour tomber au dernier coup)
    tutorialCallbacks.onEnemyDefeated = () => {
        // Petit délai pour laisser l'animation de victoire commencer
        setTimeout(() => _completeTutorial(), 200);
    };

    // Contrainte : seul l'échange / le sort demandé est accepté
    tutorialCallbacks.allowSwap = _allowSwap;
    tutorialCallbacks.allowSpell = _allowSpell;

    // Un échange valide du joueur : fin de son étape (le tour bonus imprévu ne compte pas)
    tutorialCallbacks.onTileSwap = (i, j, hadMatch) => {
        if (_freeMove) { _freeMove = false; return; }
        if (hadMatch && _cur()?.who === 'player' && _cur().kind === 'swap') _completePlayerStep();
    };

    // Un skull du joueur à la dernière étape : le dernier coup achève Fengmeng (les crânes seuls ne suffiraient pas à 10 PV)
    tutorialCallbacks.onMatch = (type) => {
        if (type === 'skull' && _step === TOTAL_STEPS && _game?.enemy) _game.enemy.hp = 1;
    };

    tutorialCallbacks.allowWeapon = _allowWeapon;
    tutorialCallbacks.onWeaponUsed = () => {
        if (_cur()?.kind !== 'weapon' || _cur().who !== 'player') return;
        _completePlayerStep();
    };

    tutorialCallbacks.allowPotion = _allowPotion;
    tutorialCallbacks.onPotionUsed = () => {
        if (_cur()?.kind !== 'potion' || _cur().who !== 'player') return;
        _completePlayerStep();
    };
    tutorialCallbacks.allowXiuxian = _allowXiuxian;
    tutorialCallbacks.onXiuxian = () => {
        if (_cur()?.kind !== 'xiuxian' || _cur().who !== 'player') return;
        _completePlayerStep();
    };

    tutorialCallbacks.onSpellCast = () => {
        if (_cur()?.kind !== 'spell' || _cur().who !== 'player') return;
        if (_game?.enemy) { _game.enemy.hp = ENEMY_FINISH_HP; _game.updateStats(); }
        _completePlayerStep();
    };
}

function _clearHooks() {
    tutorialCallbacks.onTileSwap = null;
    tutorialCallbacks.onMatch = null;
    tutorialCallbacks.onSpellCast = null;
    tutorialCallbacks.onEnemyDefeated = null;
    tutorialCallbacks.allowSwap = null;
    tutorialCallbacks.allowSpell = null;
    tutorialCallbacks.allowWeapon = null;
    tutorialCallbacks.onWeaponUsed = null;
    tutorialCallbacks.allowPotion = null;
    tutorialCallbacks.onPotionUsed = null;
    tutorialCallbacks.allowXiuxian = null;
    tutorialCallbacks.onXiuxian = null;
}

function _warn(message) {
    _game?.log(message);
}

/** Échange demandé par l'étape en cours : seul cet échange est accepté (le plateau est arrangé si besoin). */
function _allowSwap(i, j, board) {
    if (_freeMove) return true;
    const step = _cur();
    if (!step || step.who !== 'player') return false;
    if (step.kind === 'weapon') {
        _warn(`Utilisez d'abord votre arme en bas de l'écran.`);
        return false;
    }
    if (step.kind === 'spell') {
        _warn(`Lancez d'abord le sort "${_tutoSpell?.name || ''}" en bas de l'écran.`);
        return false;
    }
    if (step.kind === 'info') {
        _warn('Lisez le panneau du tutoriel puis touchez « Compris ».');
        return false;
    }
    if (step.kind === 'xiuxian') {
        _warn('Touchez d\'abord le bouton « Xiūxiān » en bas de l\'écran.');
        return false;
    }
    if (step.kind === 'potion') {
        _warn('Buvez d\'abord une potion : bouton « Objet » en bas de l\'écran.');
        return false;
    }
    if (!_target) _target = _prepareMove();
    if (!_target) return true;
    if ((i === _target.from && j === _target.to) || (i === _target.to && j === _target.from)) return true;
    _warn('Faites l\'échange des deux tuiles en surbrillance.');
    return false;
}

function _allowWeapon() {
    const step = _cur();
    if (step?.who === 'player' && step.kind === 'weapon') return true;
    _warn('Pas encore : suivez les instructions du tutoriel.');
    return false;
}

function _allowPotion() {
    const step = _cur();
    if (step?.who === 'player' && step.kind === 'potion') return true;
    _warn('Pas encore : suivez les instructions du tutoriel.');
    return false;
}

function _allowXiuxian() {
    const step = _cur();
    if (step?.who === 'player' && step.kind === 'xiuxian') return true;
    _warn('Pas encore : suivez les instructions du tutoriel.');
    return false;
}

function _allowSpell(spell) {
    const step = _cur();
    if (!(step?.who === 'player' && step.kind === 'spell')) {
        _warn('Pas encore : suivez les instructions du tutoriel.');
        return false;
    }
    if (_tutoSpell && spell.id !== _tutoSpell.id) {
        _warn(`Lancez le sort "${_tutoSpell.name}".`);
        return false;
    }
    return true;
}

// ─── Surbrillances ────────────────────────────────────────────────────────

function _stopHighlightLoop() {
    if (_highlightTimer) clearInterval(_highlightTimer);
    _highlightTimer = null;
}

// Garde la surbrillance alignée sur l'échange attendu (renderBoard réécrit les classes à chaque affichage).
function _startHighlightLoop() {
    _stopHighlightLoop();
    _highlightTimer = setInterval(() => { if (!document.hidden) _refreshHighlight(); }, 400);
    setTimeout(_refreshHighlight, 300);
}

// Positions des tuiles de l'alignement que l'échange attendu va former (les deux tuiles échangées comprises) : elles restent en couleur quand le reste est grisé.
function _comboIndices() {
    if (!_target || !_bm?.board || !_mm) return [];
    const after = [..._bm.board];
    [after[_target.from], after[_target.to]] = [after[_target.to], after[_target.from]];
    const found = new Set([_target.from, _target.to]);
    try { _mm.collectMatches(after).forEach(m => m.indices.forEach(i => found.add(i))); } catch (_) { /* seules les deux tuiles échangées restent en couleur */ }
    return [...found];
}

function _refreshHighlight() {
    if (!_active || !_target || _cur()?.who !== 'player' || _cur().kind !== 'swap') return;
    const tiles = document.getElementById('board')?.children;
    if (!tiles) return;
    const wanted = [tiles[_target.from], tiles[_target.to]].filter(Boolean);
    _highlightedElements = _highlightedElements.filter(el => {
        if (wanted.includes(el)) return true;
        el.classList.remove('tutorial-highlight');
        return false;
    });
    wanted.forEach(el => {
        el.classList.add('tutorial-highlight');
        if (!_highlightedElements.includes(el)) _highlightedElements.push(el);
    });
    // Les tuiles de l'alignement à former gardent leurs couleurs (sans clignoter) ; le reste du plateau et des actions se grise.
    const combo = _comboIndices().map(i => tiles[i]).filter(Boolean);
    combo.forEach(el => el.classList.add('tutorial-combo'));
    document.querySelectorAll('#board .tutorial-combo').forEach(el => { if (!combo.includes(el)) el.classList.remove('tutorial-combo'); });
    _setDim('swap');
    _placeOverlay();
}

// Découverte : encadre les zones de l'écran décrites par l'étape (sélecteurs CSS de `focus`).
function _highlightFocus(step) {
    (step.focus || []).forEach(sel => {
        const el = document.querySelector(sel);
        if (!el) return;
        el.classList.add('tutorial-highlight-container');
        _highlightedElements.push(el);
    });
    if (step.kind === 'xiuxian' || step.kind === 'potion') {
        _setDim(step.kind);
        (step.focus || []).forEach(sel => document.querySelectorAll(`${sel} .enemy-spell-item:not(.disabled)`).forEach(btn => {
            btn.classList.add('tutorial-highlight');
            _highlightedElements.push(btn);
        }));
    }
    _placeOverlay();
}

// ─── Position de la fenêtre ─────────────────────────────────────────────────
// La fenêtre ne doit jamais cacher ce qu'elle montre : bas-droite, sinon bas-gauche, haut-droite, haut-gauche (la première libre).
const OVERLAY_SPOTS = [[], ['pos-left'], ['pos-top'], ['pos-top', 'pos-left']];
const _overlaps = (a, b) => a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom;

function _placeOverlay() {
    const overlay = document.getElementById('tutorial-overlay');
    if (!overlay || overlay.classList.contains('hidden')) return;
    const targets = _highlightedElements.filter(el => el?.isConnected).map(el => el.getBoundingClientRect()).filter(r => r.width && r.height);
    const apply = spot => { overlay.classList.remove('pos-left', 'pos-top'); spot.forEach(c => overlay.classList.add(c)); };
    const free = () => { const r = overlay.getBoundingClientRect(); return !targets.some(t => _overlaps(r, t)); };
    if (free()) return;   // déjà libre : la fenêtre ne saute pas pendant l'étape
    apply(OVERLAY_SPOTS.find(spot => { apply(spot); return free(); }) || OVERLAY_SPOTS[0]);
}

function _highlightWeaponButton() {
    const container = document.getElementById('weapon-button');
    if (!container) return;
    container.querySelectorAll('.enemy-spell-item:not(.disabled)').forEach(btn => {
        btn.classList.add('tutorial-highlight');
        _highlightedElements.push(btn);
    });
    container.classList.add('tutorial-highlight-container');
    _highlightedElements.push(container);
    _setDim('weapon');
    _placeOverlay();
}

function _highlightSpellButtons() {
    const container = document.getElementById('spell-buttons');
    if (!container) return;

    // Mettre en surbrillance tous les sorts actifs du joueur
    const buttons = container.querySelectorAll('.enemy-spell-item:not(.disabled)');
    buttons.forEach(btn => {
        btn.classList.add('tutorial-highlight');
        _highlightedElements.push(btn);
    });

    // Encadrer aussi le conteneur
    container.classList.add('tutorial-highlight-container');
    _highlightedElements.push(container);
    _setDim('spell');
    _placeOverlay();
}

// Tâche demandée au joueur : tout le reste du combat est grisé (style-tutorial.css, [data-tuto-task]). `task` : 'swap' | 'spell' | 'weapon' | 'xiuxian' | 'potion'.
function _setDim(task) {
    const tab = document.getElementById('tab-combat');
    if (!tab) return;
    if (task) tab.dataset.tutoTask = task; else delete tab.dataset.tutoTask;
}

function _cleanupHighlights() {
    _setDim(null);
    document.querySelectorAll('.tutorial-combo').forEach(el => el.classList.remove('tutorial-combo'));
    _highlightedElements.forEach(el => {
        if (!el) return;
        el.classList.remove('tutorial-highlight');
        el.classList.remove('tutorial-highlight-container');
    });
    _highlightedElements = [];
}

// ─── UI Overlay ───────────────────────────────────────────────────────────

const PLACE_CHECK_MS = 450;   // fréquence de vérification de la position de la fenêtre
let _placeTimer = null;   // la cible peut grandir ou bouger (menu Objet déplié, défilement) : la position est revérifiée régulièrement

function _renderOverlay() {
    const overlay = document.getElementById('tutorial-overlay');
    if (overlay) overlay.classList.remove('hidden');
    clearInterval(_placeTimer);
    _placeTimer = setInterval(() => { if (_active && !document.hidden) _placeOverlay(); }, PLACE_CHECK_MS);
}

function _hideOverlay() {
    const overlay = document.getElementById('tutorial-overlay');
    if (overlay) overlay.classList.add('hidden');
    clearInterval(_placeTimer);
    _placeTimer = null;
}

function _updateOverlay(step) {
    const stepData = STEPS[step - 1];
    if (!stepData) return;

    const elIcon = document.getElementById('tutorial-icon');
    const elTitle = document.getElementById('tutorial-title');
    const elDesc = document.getElementById('tutorial-desc');
    const elCurrent = document.getElementById('tutorial-step-current');

    if (elIcon) elIcon.innerHTML = icon(stepData.icon);
    if (elTitle) elTitle.textContent = stepData.title();
    // Seul le titre est affiché, sauf pour les découvertes et les nouvelles actions (Xiūxiān, potion), expliquées sous le titre.
    const explained = stepData.who === 'player' && EXPLAINED_KINDS.has(stepData.kind);
    if (elDesc) { elDesc.innerHTML = stepData.desc(); elDesc.hidden = !explained; }
    const nextBtn = document.getElementById('tutorial-next-btn');
    if (nextBtn) nextBtn.hidden = !(stepData.who === 'player' && stepData.kind === 'info');
    if (elCurrent) elCurrent.textContent = step;

    const overlay = document.getElementById('tutorial-overlay');
    if (overlay && explained && overlay.classList.contains('collapsed')) {   // une explication à lire : le panneau se déplie
        overlay.classList.remove('collapsed');
        const toggleBtn = document.getElementById('tutorial-toggle-btn');
        if (toggleBtn) toggleBtn.textContent = '–';
    }
    if (overlay) {
        overlay.classList.remove('hidden');
        overlay.classList.toggle('explained', explained);
        overlay.classList.remove('pos-left', 'pos-top');   // nouvelle étape : en bas à droite, déplacée ensuite si elle cache la cible (_placeOverlay)
        overlay.classList.remove('step-pop');
        // force reflow pour relancer l'animation
        void overlay.getBoundingClientRect();
        overlay.classList.add('step-pop');
    }
}

/**
 * Affiche un bandeau de retour d'information temporaire.
 * @param {string} message
 * @param {Function|null} [callback] - appelé après disparition
 * @param {boolean} [isSuccess]
 */
function _showFeedbackBanner(message, callback, isSuccess = false) {
    const banner = document.getElementById('tutorial-feedback');
    if (!banner) {
        setTimeout(() => callback?.(), 100);
        return;
    }

    banner.textContent = message;
    banner.classList.remove('hidden', 'success');
    if (isSuccess) banner.classList.add('success');
    // Forcer le display avant d'ajouter visible
    banner.style.display = 'block';
    void banner.getBoundingClientRect();
    banner.classList.add('visible');

    setTimeout(() => {
        banner.classList.remove('visible');
        setTimeout(() => {
            banner.classList.add('hidden');
            banner.style.display = '';
            callback?.();
        }, 350);
    }, isSuccess ? 3000 : 1600);
}
