// Onglet Stats détaillées du joueur et animations d'annonce (sorts, attaques) du combat.
// Extrait de game.js.
import { escapeHtml } from "./escapeHtml.js";
import { spriteUri, gbaSprite, heroSprite, enemySprite } from './sprites/index.js';
import { spellFxHtml, spellFxDurationMs, preloadSpellFx } from './spellFx.js';
import { icon as svgIcon, manaIcon } from './icons.js';
import { npcSprite } from './sprites/index.js';
import { COMPANION_POWERS } from './companionPowers.js';
import { COMPANIONS } from './companions.js';
import { summarizeColorBonuses, totalAttributePoints, agilityScore } from './attributes.js';
import { getXPProgress, getXPToNextLevel } from './experience.js';
import { animationFactor } from './gameOptions.js';
import { isHeavyHit } from './combatStats.js';
import { statValueHtml } from './gameInventoryTabs.js';
import { playFighterAttack, log, saveUpdate } from './gameHud.js';
import { resetAttributePoints, showAttributeMenu } from './gameLevelUp.js';
import { charTabsHtml, getCharTab, bindCharTabs } from './charTabs.js';
import { START_CLASS, CLASS_SHORT } from './classRoster.js';
import { ALLIES, buildAlly } from './allies.js';
import { allyEquippedWeapon } from './allyWeapons.js';
import { allyWeaponBonus } from './weapons.js';
import { RAGE_MAX } from './ultimates.js';
import { WEAPON_SPRITES } from './sprites/weaponSprites.js';
import { COMPANION_NAMES, getWeaponIcon, classIcon, companionMenuHooks, enemy, gameState, getPrimaryAttributeEffect, player } from './game.js';

// Statistiques d'un compagnon (onglet Stats, un onglet par personnage) : ce que le combat utilise, tiré de la même fiche (allies.js : buildAlly).
function allyStatsHtml(charId){
    const ally = ALLIES[charId];
    if(!ally) return '';
    const a = buildAlly(player, charId);
    const weapon = allyEquippedWeapon(player, charId);
    const line = (icon, label, value, hint = '') => `<div class="stat-line"><span class="stat-label">${svgIcon(icon)} ${label}</span><span class="stat-value">${value}</span>${hint ? `<span class="stat-effect">${hint}</span>` : ''}</div>`;
    return `<div class="stats-section"><h3>${escapeHtml(ally.name)}</h3>`
        + line('idCard', 'Titre :', escapeHtml(ally.title))
        + line('mask', 'Classe :', escapeHtml(CLASS_SHORT[charId] || charId))
        + line('star', 'Niveau :', a.level)
        + line('heart', 'PV max :', a.maxHp, `${Math.round(ally.hpPct * 100)} % de ceux de Hou Yi`)
        + line('shield', 'Défense :', a.defense, `${Math.round(ally.defensePct * 100)} % de celle de Hou Yi`)
        + line('sword', 'Attaque :', a.attack, 'La moitié de celle de Hou Yi')
        + line('sword', 'Arme :', weapon ? `${escapeHtml(weapon.name)} (${weapon.damage} dégâts, ${weapon.actionPoints} PA, +${allyWeaponBonus(weapon)} aux sorts)` : '—')
        + line('bolt', 'Xiūxiān :', `${Math.floor(a.rage)} / ${RAGE_MAX}`, 'Sa propre jauge, conservée d\'un combat à l\'autre')
        + '<div class="stat-line"><span class="stat-effect">Il partage le qì de Hou Yi et a sa propre barre de vie et de chargement.</span></div></div>';
}

// mise à jour de l'onglet stats détaillées
// Section « Esprit gardien » (ex-compagnon) de l'onglet Stats : un seul esprit gardien actif à la fois, choisi parmi les recrutés (hors combat).
function companionSectionHtml(){
    const choices = companionMenuHooks.getChoices?.();
    if(!choices || !choices.companions.length) return '';
    const locked = gameState.combatState === 'active' ? ' disabled' : '';
    const buttons = [...choices.companions.map(c => ({ id: c.id, name: c.name, title: c.title })), { id: 'none', name: 'Aucun', title: 'Combattre seul' }].map(c => {
        const power = COMPANION_POWERS[c.id];
        const on = choices.activeId === c.id;
        return `<div class="stat-line"><button type="button" data-companion="${c.id}" class="${on ? 'active' : 'secondary'}" aria-pressed="${on}"${locked}>${c.name}${on ? ' (actif)' : ''}</button><span class="stat-effect">${c.title}${power ? ` · ${power.name} : ${power.text}` : ''}</span></div>`;
    }).join('');
    return `<div class="stats-section"><h3>Esprit gardien actif</h3>${buttons}<div class="stat-line"><span class="stat-effect">Un seul esprit gardien à la fois ; le changer se fait hors combat.</span></div></div>`;
}

// Section « Style de Hou Yi » de l'onglet Stats : cartes au style du jeu (comme le choix de classe), modifiables hors combat.

export function updatePlayerStatsTab(){
    const statsContent = document.getElementById('stats-content');
    if(!statsContent) return;
    // Un onglet par personnage : Hou Yi (tout ce qui suit) ou un compagnon (sa fiche)
    const statsChar = getCharTab('stats', player);
    const statsTabs = charTabsHtml('stats', player, 'Statistiques par personnage');
    bindCharTabs(statsContent, 'stats', updatePlayerStatsTab);
    if(statsChar !== START_CLASS){ statsContent.innerHTML = statsTabs + allyStatsHtml(statsChar); return; }

    // Import de la classe pour afficher le nom
    import('./classes.js').then(module => {
        const classData = player.class ? module.playerClasses[player.class] : null;
        const className = classData ? `${classIcon(player.class)} ${classData.name}` : 'Aucun';
        
        // Calculer la progression XP
        const xpProgress = getXPProgress(player);
        const xpRemaining = getXPToNextLevel(player);
        
        statsContent.innerHTML = statsTabs + `
            <div class="stats-section">
                <h3>Informations</h3>
                <div class="stat-line">
                    <span class="stat-label">${svgIcon('idCard')} Nom:</span>
                    <span class="stat-value">${escapeHtml(player.name || 'Hou Yi')}</span>
                </div>
                <div class="stat-line">
                    <span class="stat-label">${svgIcon('mask')} Style:</span>
                    <span class="stat-value">${className}</span>
                </div>
                <div class="stat-line">
                    <span class="stat-label">${svgIcon('star')} Niveau:</span>
                    <span class="stat-value">${player.level}</span>
                </div>
                <div class="stat-line">
                    <span class="stat-label">${svgIcon('chart')} Expérience:</span>
                    <span class="stat-value">${player.xp} / ${player.xpToNextLevel} XP</span>
                </div>
                <div class="stat-line">
                    <div style="width: 100%; margin-top: 5px;">
                        <div class="xp-bar-container">
                            <progress class="xp-bar" value="${xpProgress}" max="100" style="width: 100%;"></progress>
                            <span class="xp-text">${xpProgress}% (${xpRemaining} XP restants)</span>
                        </div>
                    </div>
                </div>
            </div>
            <div class="stats-section attribute-points-section">
                <h3>Points d'attribut</h3>
                <div class="stat-line">
                    <span class="stat-label">${svgIcon('star')} À répartir :</span>
                    <span class="stat-value">${player.unspentLevelPoints || 0}</span>
                    <span class="stat-effect">${totalAttributePoints(player)} point(s) dépensé(s)</span>
                </div>
                <div class="attribute-points-actions">
                    <button type="button" id="spend-points-btn" ${(player.unspentLevelPoints || 0) > 0 && gameState.combatState !== 'active' ? '' : 'disabled'}>Répartir les points</button>
                    <button type="button" id="reset-points-btn" ${totalAttributePoints(player) > 0 && gameState.combatState !== 'active' ? '' : 'disabled'} title="Rend tous les points dépensés pour les répartir autrement (hors combat)">Réinitialiser les points</button>
                </div>
            </div>
            <div class="stats-section">
                <h3>Caractéristiques</h3>
            <div class="stat-line">
                <span class="stat-label">${svgIcon('muscle')} Force (Strength):</span>
                <span class="stat-value">${player.attributes.strength}</span>
                <span class="stat-effect">Effet principal: ${getPrimaryAttributeEffect(player, 'strength')} Attaque</span>
            </div>
            <div class="stat-line">
                <span class="stat-label">${svgIcon('runner')} Agilité (Agility):</span>
                <span class="stat-value">${player.attributes.agility}</span>
                <span class="stat-effect">Effet principal: ${getPrimaryAttributeEffect(player, 'agility')} Défense</span>
            </div>
            <div class="stat-line">
                <span class="stat-label">${svgIcon('brain')} Intelligence:</span>
                <span class="stat-value">${player.attributes.intelligence}</span>
                <span class="stat-effect">Effet principal: ${getPrimaryAttributeEffect(player, 'intelligence')} Puissance magique</span>
            </div>
            <div class="stat-line">
                <span class="stat-label">${svgIcon('heart')} Endurance (Stamina):</span>
                <span class="stat-value">${player.attributes.stamina}</span>
                <span class="stat-effect">Effet principal: ${getPrimaryAttributeEffect(player, 'stamina')} HP max</span>
            </div>
            <div class="stat-line">
                <span class="stat-label">${svgIcon('target')} Moral (Morale):</span>
                <span class="stat-value">${player.attributes.morale}</span>
                <span class="stat-effect">Effet principal: ${getPrimaryAttributeEffect(player, 'morale')} Défense et agilité</span>
            </div>
        </div>
        
        <div class="stats-section">
            <h3>Statistiques de combat</h3>
            <div class="stat-line">
                <span class="stat-label" title="Chance de coup critique (arme, crânes) — plafonnée à 98 %">${svgIcon('sword')} Attaque (critique):</span>
                <span class="stat-value">${statValueHtml(player, 'attack')}</span>
            </div>
            <div class="stat-line">
                <span class="stat-label" title="Chance de bloquer en tout ou partie une attaque armée ou de crânes — plafonnée à 75 %">${svgIcon('shield')} Défense (blocage):</span>
                <span class="stat-value">${statValueHtml(player, 'defense')}</span>
            </div>
            <div class="stat-line">
                <span class="stat-label" title="Agilité (points d'Agilité et de Moral) : joue en premier quand elle dépasse celle de l'ennemi (initiative) ; chaque point ajoute aussi 1 de défense">${svgIcon('runner')} Agilité (initiative):</span>
                <span class="stat-value">${agilityScore(player)}</span>
            </div>
            <div class="stat-line">
                <span class="stat-label">${svgIcon('heart')} HP Maximum:</span>
                <span class="stat-value">${player.maxHp}</span>
            </div>
            <div class="stat-line">
                <span class="stat-label">${svgIcon('spark')} Qì Maximum:</span>
                <span class="stat-value">${player.maxMana}</span>
            </div>
            <div class="stat-line">
                <span class="stat-label">${['red', 'yellow', 'green', 'blue', 'purple'].map(manaIcon).join('')} Caps qì :</span>
                <span class="stat-value">${player.manaCaps?.red ?? player.maxMana}/${player.manaCaps?.yellow ?? player.maxMana}/${player.manaCaps?.green ?? player.maxMana}/${player.manaCaps?.blue ?? player.maxMana}/${player.manaCaps?.purple ?? player.maxMana}</span>
            </div>
        </div>
        
        <div class="stats-section">
            <h3>Bonus de couleur (niveaux)</h3>
            ${summarizeColorBonuses(player).map(c => `<div class="stat-line">
                <span class="stat-label">${manaIcon(c.color)} ${c.colorLabel[0].toUpperCase() + c.colorLabel.slice(1)} (${c.points} pt) :</span>
                <span class="stat-effect">match de 3 = ${c.perMatch3} qì · +${c.initial} au départ · réserve ${c.cap}</span>
            </div>`).join('')}
        </div>

        ${companionSectionHtml()}
        <div class="stats-section">
            <button onclick="window.clearPlayerSave()" class="secondary">Effacer la sauvegarde</button>
        </div>
    `;
        statsContent.querySelectorAll('[data-companion]').forEach(btn => btn.addEventListener('click', () => {
            if(gameState.combatState === 'active') return;
            if(companionMenuHooks.setActive?.(btn.dataset.companion)) updatePlayerStatsTab();
        }));
        statsContent.querySelector('#spend-points-btn')?.addEventListener('click', () => showAttributeMenu());
        statsContent.querySelector('#reset-points-btn')?.addEventListener('click', () => {
            if(gameState.combatState === 'active') return;
            if(confirm(`Réinitialiser les ${totalAttributePoints(player)} point(s) d'attribut dépensés ? Ils vous seront rendus pour être répartis autrement.`)) {
                resetAttributePoints();
            }
        });
    });
}

// Construit et affiche une animation d'attaque ou de sort à partir de paramètres structurés.
// Paramètres : { icon, title, damage?, heal?, source?, target? }
preloadSpellFx();

// Portrait pixel art de Xiao Gui (le renard compagnon) pour l'annonce de son coup.
/** Portrait d'un compagnon de route (Xiao Gui, Zhi, Dawa…) : son sprite de compagnon (`companion_<id>`, celui qui le suit en exploration), sinon son PNJ. */
export function companionIconHtml(id){
    const uri = spriteUri(gbaSprite(`companion_${id}`, 'front') || npcSprite(COMPANIONS.find(c => c.id === id)?.npc || id));
    return uri ? `<img class="fox-portrait" src="${uri}" alt="${COMPANION_NAMES[id] || id}" style="width:96px;height:96px;max-width:40vw;max-height:40vw;object-fit:contain;image-rendering:pixelated">` : svgIcon('star');
}
export const foxIconHtml = () => companionIconHtml('xiao_gui');

/** Scène de l'annonce d'un sort : lanceur à gauche, sort au milieu, cible à droite (Hou Yi / son équipier à gauche, l'ennemi à droite).
 *  Le sort file vers la cible, qui clignote quand il la touche ; les sorts lancés par l'ennemi font le trajet inverse. `hit` : le sort inflige des dégâts. */
export function spellStageHtml(fxHtml, isPlayerAttack, hit, dodged = false, lunge = false, healTarget = null, gearHtml = '') {
    const memberSrc = id => {   // dessin d'un personnage de l'équipe : Hou Yi (« assassin ») ou un compagnon
        const m = id && id !== START_CLASS ? gameState.allies?.[id] : null;
        return (m && gbaSprite(m.sprite, 'right')) || gbaSprite(player.class, 'right') || heroSprite(player.class) || heroSprite('assassin');
    };
    const casterId = gameState.turnClass || START_CLASS;
    const heroSrc = memberSrc(casterId);
    const key = enemy.spriteKey || enemy.id;
    const foeSrc = gbaSprite(key, 'left') || gbaSprite(enemy.templateId, 'left') || enemySprite(key, enemy.templateId, enemy.biome);
    if(!heroSrc || !foeSrc) return null;
    const img = (src, cls) => `<img class="stage-fighter ${cls}" src="${spriteUri(src)}" alt="" aria-hidden="true">`;
    const casterHero = isPlayerAttack;
    // Soin ou soutien sans cible hostile : l'ennemi n'a rien à faire dans la scène. Le lanceur est seul (soin sur soi) ou face au personnage soigné (soin d'un autre).
    if(!hit) {
        const otherSrc = casterHero && healTarget && healTarget !== casterId ? memberSrc(healTarget) : null;
        if(otherSrc) return `<div class="spell-stage stage-ltr stage-support">${img(heroSrc, 'stage-left')}<div class="stage-mid">${fxHtml}</div>${img(otherSrc, 'stage-right stage-cast')}</div>`;
        return `<div class="spell-stage stage-self stage-solo${casterHero ? '' : ' stage-foe'}"><div class="stage-mid">${fxHtml}</div>${img(casterHero ? heroSrc : foeSrc, 'stage-left stage-cast')}</div>`;
    }
    const left = img(heroSrc, 'stage-left' + (lunge && casterHero ? ' stage-lunge' : '') + (hit && !casterHero ? (dodged ? ' stage-dodge' : ' stage-hurt') : ''));
    const right = img(foeSrc, 'stage-right' + (lunge && !casterHero ? ' stage-lunge' : '') + (hit && casterHero ? (dodged ? ' stage-dodge' : ' stage-hurt') : ''));
    const dir = casterHero ? 'ltr' : 'rtl';
    const gear = gearHtml ? `<div class="stage-gear">${gearHtml}</div>` : '';   // arme qui reste près du lanceur (l'arc : seule la flèche part)
    return `<div class="spell-stage stage-${dir}${casterHero ? '' : ' stage-foe'}">${left}${gear}<div class="stage-mid">${fxHtml}</div>${right}</div>`;
}

/** Coup combiné : une seule scène, les deux personnages côte à côte (à gauche) frappent ensemble l'ennemi (à droite) ; titre « COUP COMBINÉ » et total des dégâts. */
export function showComboAnimation({ ids, names, icons, total, crit = false }) {
    const memberSrc = id => {
        const m = id && id !== START_CLASS ? gameState.allies?.[id] : null;
        return (m && gbaSprite(m.sprite, 'right')) || gbaSprite(player.class, 'right') || heroSprite(player.class) || heroSprite('assassin');
    };
    const key = enemy.spriteKey || enemy.id;
    const foeSrc = gbaSprite(key, 'left') || gbaSprite(enemy.templateId, 'left') || enemySprite(key, enemy.templateId, enemy.biome);
    const srcs = ids.map(memberSrc);
    if(!foeSrc || srcs.some(x => !x)) { showCombatAnimation({ icon: 'sword', title: 'Coup combiné', damage: `-${total} dégâts`, target: `→ ${enemy.name}` }, true, {}); return; }
    const img = (src, cls) => `<img class="stage-fighter ${cls}" src="${spriteUri(src)}" alt="" aria-hidden="true">`;
    const heroes = `<div class="combo-heroes">${srcs.map((src, i) => img(src, `combo-hero combo-hero-${i} stage-lunge`)).join('')}</div>`;
    const mid = `<div class="stage-mid combo-mid">${icons.map(i => `<span class="combo-weapon">${svgIcon(i) || i}</span>`).join('')}</div>`;
    const stage = `<div class="spell-stage stage-ltr stage-combo">${heroes}${mid}${img(foeSrc, 'stage-right stage-hurt')}</div>`;
    const html = stage + `<div class="attack-title">COUP COMBINÉ</div><div class="attack-damage">-${Math.floor(total)} dégâts${crit ? ' CRITIQUE !' : ''}</div><div class="attack-source">${escapeHtml(names.join(' + '))}</div><div class="attack-target">${escapeHtml('→ ' + enemy.name)}</div>`;
    playFighterAttack(true);
    showAttackAnimation(html, true, { autoHideMs: ATTACK_HOLD_MS * 1.3 * animationFactor() });
}

export function showCombatAnimation({ icon, title, damage = null, heal = null, source = null, target = null, projectile = null, plain = false, healTarget = null }, isPlayerAttack = true, options = {}) {
    // Les annonces de critique / blocage / parade restent affichées jusqu'au clic du joueur.
    if(options.requireClick === undefined && options.autoHideMs === undefined && /CRITIQUE|BLOQUÉ|paré/.test(String(damage ?? ''))) options = { ...options, requireClick: true };
    // Coup d'arme ou sort offensif : le combattant joue aussi son animation d'attaque (tir à l'arc, coup d'arme…)
    if(!options.blocked && !options.noAttack && damage !== null && (isPlayerAttack ? typeof target === 'string' && target.includes(enemy.name) : /dégâts/.test(String(damage)))) playFighterAttack(isPlayerAttack);
    const boardEl = document.getElementById('board');   // zone intérieure (l'overlay est dans le padding du plateau)
    const boardPx = boardEl ? Math.min(boardEl.clientWidth, boardEl.clientHeight) || Infinity : Infinity;
    const fx = spellFxHtml(title, Number.isFinite(boardPx) ? boardPx : 0);   // les sorts très chers s'étalent sur le plateau ; mini-animation pixel art du sort (plus riche pour les sorts chers), sinon l'icône
    if(fx && options.requireClick === undefined && options.autoHideMs === undefined) options = { ...options, autoHideMs: Math.max(1600 * animationFactor(), spellFxDurationMs(title) * 2 + 500) };   // l'animation tourne en boucle : au moins deux passages
    const bigFx = Boolean(fx && fx.includes('spellfx-big'));
    let html = `<div class="attack-icon${fx ? ' has-spellfx' : ''}${bigFx ? ' has-spellfx-big' : ''}">${fx || svgIcon(icon) || icon}</div>`;
    const casterAlly = isPlayerAttack ? gameState.allies?.[gameState.turnClass] : null;   // un compagnon frappe avec son arme (jamais l'arc de Hou Yi)
    if(casterAlly?.weapon && !options.noAttack && !fx && damage !== null && heal === null && !projectile) { icon = getWeaponIcon(casterAlly.weapon, allyEquippedWeapon(player, gameState.turnClass)?.rarity); projectile = casterAlly.weapon === 'bow' ? 'arrow' : 'melee'; }   // sprite de son arme, teinté selon la rareté
    const midIcon = projectile === 'melee' && typeof icon === 'string' && !icon.includes('<') ? svgIcon(icon) : (svgIcon(icon) || icon);
    const bowOnStage = projectile === 'arrow' && String(icon).includes('weapon-sprite');   // tir à l'arc : l'arc reste près du lanceur, la flèche (son sprite) part vers la cible
    const arrowSprite = bowOnStage ? WEAPON_SPRITES.arrow : null;
    const stage = !bigFx ? spellStageHtml(fx || (projectile === 'arrow' ? (arrowSprite ? `<div class="attack-icon stage-arrow-sprite"><img src="${arrowSprite}" alt="" draggable="false"></div>` : `<div class="attack-icon stage-arrow">${svgIcon('arrow')}</div>`) : `<div class="attack-icon">${svgIcon(icon) || icon}</div>`), isPlayerAttack, damage !== null && heal === null && !options.noAttack, Boolean(options.blocked), projectile === 'melee', healTarget, arrowSprite ? icon : '') : null;
    if(stage && !plain) html = stage;   // `plain` : simple annonce (ex. tour bonus), sans la scène héros / ennemi
    // 2e temps d'un blocage / d'une parade : gros bouclier (plein = bloqué, fendu = paré) et texte qui vibre.
    let caption = `<div class="attack-title">${String(title).toUpperCase()}</div>`;
    if (damage !== null) caption += `<div class="attack-damage">${damage}</div>`;
    if (heal   !== null) caption += `<div class="attack-heal">${heal}</div>`;
    if (source !== null) caption += `<div class="attack-source">${escapeHtml(source)}</div>`;
    if (target !== null) caption += `<div class="attack-target">${escapeHtml(target)}</div>`;
    // Sort très cher : l'animation garde tout le plateau, titre et dégâts recouvrent les boutons de sorts.
    html += bigFx ? `<div class="attack-caption">${caption}</div>` : caption;
    showAttackAnimation(html, isPlayerAttack, options);
}

// Attaque en deux temps quand la cible bloque ou pare : 1) dégâts annoncés, 2) dégâts réellement subis avec bouclier et vibration.
// `strike` vient de resolveStrike ({ damage, crit, block, intended }) ; `params` = paramètres de showCombatAnimation sans `damage`.
// Durée d'affichage d'une annonce de coup : plus longue pour un critique et surtout pour un coup très puissant (≥ 30 % des PV max de la cible).
export const ATTACK_HOLD_MS = 1800;   // durée d'affichage d'une annonce d'attaque (avant : 1,1 s)
export const ATTACK_END_PAUSE_MS = 1000;   // petite pause d'une seconde une fois l'animation partie, avant que le jeu ne continue
export function strikeHoldMs(strike, isPlayerAttack, damage, base = ATTACK_HOLD_MS) {
    const heavy = strike.heavy || strike.unblockable || isHeavyHit(damage, isPlayerAttack ? enemy : player);
    return (heavy ? base * 2.2 : strike.crit ? base * 1.45 : base) * animationFactor();
}

export function showStrikeAnimation(params, strike, isPlayerAttack = true, finalDamage = strike.damage, options = {}) {
    const crit = (strike.crit ? ' CRITIQUE !' : '') + (strike.unblockable ? ' INBLOCABLE !' : '');
    const real = Math.floor(finalDamage);
    const intended = Math.max(Math.floor(strike.intended ?? real), real);
    if(!strike.block || strike.block === 'none') {
        if(options.autoHideMs === undefined && options.requireClick === undefined) options = { ...options, autoHideMs: strikeHoldMs(strike, isPlayerAttack, intended) };
        showCombatAnimation({ ...params, damage: `-${real} dégâts${crit}` }, isPlayerAttack, options);
        return;
    }
    // Blocage / parade : un seul écran (bouclier) qui montre les dégâts subis et ce que la défense a retenu.
    const stopped = Math.max(0, intended - real);
    showCombatAnimation({ ...params, damage: `${real} dégât${real > 1 ? 's' : ''}${crit}<br><span class="stopped">${stopped} dégât${stopped > 1 ? 's' : ''} ${strike.block === 'total' ? (stopped > 1 ? 'bloqués' : 'bloqué') : (stopped > 1 ? 'parés' : 'paré')}</span>` }, isPlayerAttack, {
        ...options, blocked: strike.block, requireClick: true, onContinue: options.onContinue });
}

const CLICK_FREE_EXTRA_MS = 1500;   // pause ajoutée aux annonces qui demandaient un clic (critique, blocage, parade, boss…)
// Mécanisme DOM bas niveau pour afficher un overlay d'animation sur la grille
export function showAttackAnimation(text, isPlayerAttack = true, options = {}) {
    const {
        requireClick: wantsClick = false,   // plus de « cliquer pour continuer » : l'annonce reste simplement 1,5 s de plus
        continueText = 'Cliquez pour continuer',
        onContinue = null,
        autoHideMs: baseHideMs = 1600 * animationFactor()
    } = options;
    const requireClick = false;
    const autoHideMs = baseHideMs + (wantsClick ? CLICK_FREE_EXTRA_MS * animationFactor() : 0);

    const boardDiv = document.getElementById('board');
    if(!boardDiv) {
        if(typeof onContinue === 'function') {
            onContinue();
        }
        return;
    }
    
    // Créer l'overlay qui cache la grille
    const overlay = document.createElement('div');
    overlay.className = 'attack-overlay';
    
    // Créer le contenu de l'animation
    const attackDiv = document.createElement('div');
    attackDiv.className = 'attack-animation';
    attackDiv.innerHTML = text;
    
    // Couleur selon qui attaque
    if(isPlayerAttack) {
        overlay.classList.add('player-attack');
    } else {
        overlay.classList.add('enemy-attack');
    }

    // Légende d'un sort très cher : sortie de l'overlay pour se poser sur les boutons de sorts.
    const caption = attackDiv.querySelector('.attack-caption');
    const spellsBox = document.getElementById('spells-container');
    if(caption && spellsBox) {
        const r = spellsBox.getBoundingClientRect();
        Object.assign(caption.style, { left: `${r.left}px`, top: `${r.top}px`, width: `${r.width}px`, height: `${r.height}px` });
        document.body.appendChild(caption);
        // Fermeture forcée : petite flèche vers le bas en bas de la légende (elle seule capte les clics).
        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'attack-caption-close';
        closeBtn.setAttribute('aria-label', "Fermer l'annonce");
        closeBtn.textContent = '▼';
        closeBtn.addEventListener('click', (event) => { event.stopPropagation(); finishOverlay(); });
        caption.appendChild(closeBtn);
    }

    const finishOverlay = () => {
        if(!overlay.parentNode) return;
        caption?.remove();   // la légende part en même temps que le clic « pour continuer » (ou la fin du délai)
        overlay.classList.add('fade-out');
        setTimeout(() => {
            // Pause d'une seconde : l'overlay reste dans le DOM (invisible) et tout ce qui attend la fin des animations (action suivante, tour de l'ennemi…) patiente encore.
            overlay.classList.add('attack-pause');
            setTimeout(() => {
                if(overlay.parentNode) {
                    overlay.parentNode.removeChild(overlay);
                }
                if(typeof onContinue === 'function') {
                    onContinue();
                }
            }, ATTACK_END_PAUSE_MS * animationFactor());
        }, 500);
    };

    if(requireClick) {
        overlay.classList.add('requires-click');
        const continueHint = document.createElement('div');
        continueHint.className = 'attack-continue';
        continueHint.textContent = continueText;
        attackDiv.appendChild(continueHint);

        overlay.setAttribute('role', 'button');
        overlay.setAttribute('aria-label', continueText);
        overlay.tabIndex = 0;
        overlay.addEventListener('click', finishOverlay);
        overlay.addEventListener('keydown', (event) => {
            if(event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                finishOverlay();
            }
        });
    }
    
    overlay.appendChild(attackDiv);
    boardDiv.appendChild(overlay);

    if(!requireClick) {
        // Supprimer automatiquement après un court délai.
        setTimeout(() => {
            finishOverlay();
        }, autoHideMs);
    }
}
