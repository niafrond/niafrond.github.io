// logique globale du joueur, ennemis, combat et interface

import { WEAPON_SPRITES } from './sprites/weaponSprites.js';
import { sellPriceOf } from './merchants.js';
import { createBossScript, noteChargeDamage } from './bossScript.js';
import { createBehavior, adjustDamageTaken, damageKindOf } from './enemyBehaviors.js';
import { runCasualAutopilot, noteCasualOutcome } from "./casualPilot.js";
import { abandonCombatRecord, annotateCombatRecord, beginCombatRecord, BOSS_ADJUST, calibrateEnemy, cappedEnemyHit, enemySpellCost, expertCatchUpPoints, isExpertMode, finishCombatRecord, saveCombatRecord, enemyCategory, loadCombatRecords, pauseCombatRecord, recordDamageDealt, recordDamageTaken, resumeCombatRecord } from './combatBalance.js';
import { escapeHtml } from "./escapeHtml.js";
import { setBoardSize, BASE_BOARD_SIZE, BOSS_BOARD_SIZE, MAX_ACTIVE_SPELLS, MAX_WEAPONS, BASE_MANA_CAP } from "./constants.js";
import { enemyCatalogList, generateRandomEnemy } from "./enemies.js";
import { tutorialCallbacks } from "./tutorial.js";
import { allWeapons, getWeaponById, weaponBiomeBonus, BIOME_LABELS } from "./weapons.js";
import { weaknessDamage, ruleForBiome, prepBanner } from "./terrain.js";

import { setGameStarted, isBoardResolving, setBiomeRule, boostBoardColor, captureBoardTarget, board } from "./board.js";
import { actionGuard } from "./actionGuard.js";

import { protectsFromBiome, collarForBiome, stuffTotals, normalizeStuff, grantStuff, inflictPoison, wornStuff } from "./stuff.js";
import { isInTranse, endTranse, startTranse, transeEffectFor, mergeTranseEffects, classAllowsUltimate, describeTranse, switchGauge, storeGauge } from "./transe.js";
import { POTIONS, normalizePotions, potionHeal, drinkPotion, drinkBlockReason, applyQueuedPotion } from "./potions.js";
import { normalizeSkills, actionSpells, teamStartMana } from "./skills.js";
import { normalizeRoster, usableClasses, hinderedClasses, grantClass, CLASS_SHORT, START_CLASS } from "./classRoster.js";
import { newCharge, newActionQueue, initCharge, isClassReady } from "./classCharge.js";
import { COMBO_PCT, raiseGuard, dropGuard, isGuarding, comboPair, comboDamage } from "./guardCombo.js";
import { allyWeaponBonus } from "./weapons.js";
import { allyEquippedWeapon, ensureAllyWeapon, ensureAllyWeapons } from "./allyWeapons.js";
import { buildTeam, teamAllies, allyMaxHp, damageAlly, ALLIES, livingAllies, pickAnyAlly, reviveAlly, healAlly, recruitedAllies, allyHpOf, healAllyAtRest } from "./allies.js";
import { inflictBuff, ALTERATION_LABELS } from "./alterations.js";
import { prepareAllyPortraits } from "./alliesView.js";
import { boostedDamageDealt, resistedDamageTaken, parryQiGain } from "./gearEffects.js";


import { createAnnouncement, announceDurationMs, waitUntil, isHpBarEmpty, openingStrikeCount, HP_BAR_EMPTY_PAUSE_MS } from "./combatFlow.js";

import { recordBossLoss, pickBossTip } from "./bossTips.js";


import { setAIDifficultyByLevel, enemyPersonalities, assignPersonality } from "./enemyAI.js";

import { nextLesson } from './chineseWords.js';
import { lessonBodyHtml, bindLessons } from './chineseLessonsView.js';
import { getRarityIcon, repairMaxMana, applyArtifactEffects, normalizeRelics, migrateShadowCollar, allItems } from "./items.js";
import { icon as svgIcon } from "./icons.js";



import { startingRage, boostedRageGain, ATTRIBUTE_MANA_RULES, agilityScore, manaBonusFor } from "./attributes.js";
import { initializeXP, addXP, normalizeXP } from "./experience.js";

import { playSfx } from "./sound.js";
import { loadSequence, sequenceRect } from "./ultimateCinematics.js"; // enregistre aussi les cinématiques plein écran des ultimes
import { getEquippedUltimate, getUltimateById, unlockUltimate, normalizeUnlockedUltimates, rageFromDamage, addRage, resetRage, isRageFull, playUltimateCinematic, ultimateCostEntries, resetUltimateMana, addUltimateMana, collectedUltimateMana, canCastUltimateMana, spendUltimateMana } from "./ultimates.js";
import { applyGrowth } from "./progression.js";
import { raiseEnemyHpAboveHero } from "./enemyGrowth.js";
import { gearManaBonus } from "./manaGear.js";


import { ENVIRONMENT_STATUSES, environmentDamage, clearEnvironmentStatuses, applyBiomeHindrance, cureStatuses, alterationOfSpell, inflictAlteration, setAlterationHooks, cursedDamage, wakeIfAsleep, healEntity, isMuted, confusedSelfHit } from "./alterations.js";
import { rawAttack, rawDefense, setStrikeHooks, describeLevelEdge, resolveStrike, blockLabel, addStatBuff, describeStatBuff, clearStatBuffs } from "./combatStats.js";
import { animationFactor, getOption, vibrate } from "./gameOptions.js";
import { defeatGoldLoss } from "./defeatPenalty.js";
import { grimoireSynergyPct, alternationPct, applySynergy } from "./synergy.js";
import { activeAllySpells } from "./allySpells.js";
import { PLAY_STYLES, styleDamageDealt, styleDamageTaken, styleSpellCost, styleManaGain } from "./playStyles.js";
import { flyManaSpend, flyHeal } from "./manaFlight.js";
import { getSpellTooltipHtml, TOOLTIP_LONG_PRESS_MS } from "./gameTooltips.js";
export { TOOLTIP_LONG_PRESS_MS };
import { spellCooldownLeft, startSpellCooldown, resetSpellCooldowns } from "./spellCooldown.js";
import { equipSpell, equipUltimate, unequipSpell, archiveSpell, unarchiveSpell, updateSpellsTab, updateUltimatePicker } from "./gameSpellsTab.js";
export { equipSpell, equipUltimate, unequipSpell, updateSpellsTab };
import { createWeaponButton, discardInventoryItem, equipGear, equipWeapon, getLeftHandWeapon, setActiveInventoryItem, unsetSecondItem, shieldStats, toggleSellSurplus, unequipGear, unequipWeapon, updateAvailableWeapons, updateInventoryTab, updateItemButton, updateWeaponsTab, useInventoryItem } from "./gameInventoryTabs.js";
export { createWeaponButton, discardInventoryItem, equipGear, equipWeapon, getLeftHandWeapon, setActiveInventoryItem, unsetSecondItem, shieldStats, toggleSellSurplus, unequipGear, unequipWeapon, updateAvailableWeapons, updateInventoryTab, updateItemButton, updateWeaponsTab, useInventoryItem };
import { allSpells as spellsCatalog } from "./spells.js";
import { _activeCounters, log, logActiveAction, saveUpdate, updateEnemySpells, updateStats } from './gameHud.js';
export * from './gameHud.js';
import { showCombatAnimation, showStrikeAnimation, showComboAnimation } from './gameStatsTab.js';
export * from './gameStatsTab.js';
import { showAttributeMenu, updateLevelHud } from './gameLevelUp.js';
export * from './gameLevelUp.js';
import { closeActionMenu } from './actionMenu.js';
import { updateAvailableSpells, combatSpellList, getTurnClass, usableNow, chooseComboAction, chooseAction, classCanAct, spendActionCharge, chargeFactor, decoupled, withCaster, resumeAfterBoundary, refillActionBar } from './gameSpellList.js';
import { setupFoeGroup, targetGate, snapshotFoe, spreadAreaEffects } from './foes.js';
import { isAreaSpell, isAreaWeapon, spellNeedsTarget } from './targeting.js';
import { livingFoes, skullShare } from './enemyGroup.js';
import { applyDuelRulesAtCombatStart, enemyTurn, finishPlayerTurn, handleEnemyDefeated } from './gameTurnFlow.js';
export * from './gameTurnFlow.js';
export * from './gameSpellList.js';

const EMPTY_MANA_POOL = { red:0, blue:0, green:0, yellow:0, purple:0 };
const WEAPON_ICONS = {
    sword: 'sword',
    axe: 'axe',
    dagger: 'dagger',
    mace: 'mace',
    bow: 'bow',
    staff: 'staff',
    fan: 'fan'
};
// Icône de la classe (sprites/icons) : affichée devant le nom des combattants et des sorts de classe.
const CLASS_ICONS = { sorcerer: 'yinyang', assassin: 'bow', templar: 'shield', barbarian: 'axe' };
// Pictogramme discret des sorts qui détruisent une ligne, une colonne, les deux ou toute une couleur.
const SPELL_EFFECT_ICONS = {
    sweepRow: 'sweepRow', sweepCol: 'sweepCol', destroyColumns: 'sweepCol',
    sweepCross: 'sweepCross', starRain: 'sweepCross',
    clearColor: 'sweepColor', destroyColor: 'sweepColor', destroyPurple: 'sweepColor'
};
export const spellEffectIcon = sp => (SPELL_EFFECT_ICONS[sp.effect] ? svgIcon(SPELL_EFFECT_ICONS[sp.effect], 'spell-fx-ic') : '');
export const classIcon = classId => (CLASS_ICONS[classId] ? svgIcon(CLASS_ICONS[classId]) : '');
export const MANA_COLOR_ORDER = ['red', 'blue', 'green', 'yellow', 'purple'];
export const MANA_COLOR_META = {
    red: { name: 'Rouge' },
    blue: { name: 'Bleu' },
    green: { name: 'Vert' },
    yellow: { name: 'Jaune' },
    purple: { name: 'Violet' }
};

export { ATTRIBUTE_MANA_RULES };

export function getPrimaryAttributeEffect(entity, attribute){
    return Math.max(0, Math.floor(entity?.attributes?.[attribute] || 0));
}

function getAssociatedAttributeByColor(color){
    return Object.keys(ATTRIBUTE_MANA_RULES).find(attr => ATTRIBUTE_MANA_RULES[attr].color === color);
}

export function getAttributeManaBonus(entity, color, bonusType){
    const attribute = getAssociatedAttributeByColor(color);
    if(!attribute) return 0;
    return manaBonusFor(attribute, getPrimaryAttributeEffect(entity, attribute), bonusType);
}

export function getManaCapForColor(entity, color){
    const baseCap = Math.max(0, Math.floor(entity?.maxMana ?? BASE_MANA_CAP));
    return baseCap + getAttributeManaBonus(entity, color, "max") + gearManaBonus(entity, color);
}

export function recalculateManaCaps(entity){
    if(!entity || !entity.mana) return;
    const manaCaps = {};
    Object.keys(entity.mana).forEach(color => {
        manaCaps[color] = getManaCapForColor(entity, color);
    });
    entity.manaCaps = manaCaps;
}

export function clampManaToCaps(entity){
    if(!entity || !entity.mana) return;
    recalculateManaCaps(entity);
    Object.keys(entity.mana).forEach(color => {
        entity.mana[color] = Math.min(entity.manaCaps[color], Math.max(0, Math.floor(entity.mana[color] || 0)));
    });
}

export function addManaForColor(entity, color, baseGain, options = {}){
    if(!entity || !entity.mana || !Object.prototype.hasOwnProperty.call(entity.mana, color)) {
        return { before: 0, after: 0, totalGain: 0, gainBonus: 0, cap: 0, gained: 0 };
    }

    const before = Math.max(0, Math.floor(entity.mana[color] || 0));
    const applyGainBonus = options.applyGainBonus !== false;
    const gainBonus = applyGainBonus ? getAttributeManaBonus(entity, color, "gain") : 0;
    const manaMultAmt = (entity === player && entity.manaMultiplier && entity.manaMultiplier.turnsLeft > 0 && applyGainBonus) ? entity.manaMultiplier.mult : 1;
    let totalGain = Math.max(0, Math.floor(((baseGain || 0) + gainBonus) * manaMultAmt));
    if(entity === player && applyGainBonus) totalGain = styleManaGain(entity, totalGain, baseGain || 0);   // style de jeu (playStyles.js)
    const cap = getManaCapForColor(entity, color);
    const after = Math.min(cap, before + totalGain);
    entity.mana[color] = after;
    if(entity === player) addUltimateMana(entity, color, totalGain);
    recalculateManaCaps(entity);

    return {
        before,
        after,
        totalGain,
        gainBonus,
        cap,
        gained: Math.max(0, after - before)
    };
}

export function getWeaponIcon(weaponType, rarity = 'common'){
    const sprite = WEAPON_SPRITES[weaponType];   // sprite pixel art de la catégorie d'arme (tools/gen-weapons-gm.mjs), teinté selon la rareté (style-hud.css) ; sinon l'icône vectorielle
    if(sprite) return `<span class="weapon-sprite weapon-rarity-${/^(common|uncommon|rare|legendary)$/.test(rarity) ? rarity : 'common'}"><img src="${sprite}" alt="" draggable="false"></span>`;
    return svgIcon(WEAPON_ICONS[weaponType] || 'sword');
}

// Menu secret : tant qu'actif, les sorts du joueur ne coûtent aucun qì.
// Indicateur porté par le joueur, non énumérable (jamais sauvegardé) : canEntityCastSpell doit rester autonome.
export function setCheatFreeSpells(on){ Object.defineProperty(player, 'cheatFreeSpells', { value: !!on, enumerable: false, writable: true, configurable: true }); }
export function isCheatFreeSpells(){ return player.cheatFreeSpells === true; }
export function setCheatMaxRage(on){ Object.defineProperty(player, 'cheatMaxRage', { value: !!on, enumerable: false, writable: true, configurable: true }); }
export function isCheatMaxRage(){ return player.cheatMaxRage === true; }

// Coût réel d'une couleur de qì pour `entity` : le style de jeu du héros le modifie (playStyles.js), jamais celui d'un ennemi.
export const spellCostFor = (entity, amount) => (entity === player ? styleSpellCost(entity, amount) : enemySpellCost(amount, entity?.spellCostFactor));   // ennemi Expert : sorts moins chers (combatBalance.js)

export function canEntityCastSpell(entity, spell){
    if(!entity || !entity.mana || !spell) return false;
    if(entity.cheatFreeSpells === true) return true;

    if(typeof spell.cost === 'number') {
        return (entity.mana[spell.color] || 0) >= spellCostFor(entity, spell.cost);
    }

    if(spell.cost && typeof spell.cost === 'object') {
        return Object.entries(spell.cost).every(([color, amount]) =>
            (entity.mana[color] || 0) >= spellCostFor(entity, amount)
        );
    }

    return true;
}

export function normalizeBonusTurnValue(value){
    if(value === true) return 1;
    if(value === false || value === null || value === undefined) return 0;

    const numericValue = Number(value);
    if(!Number.isFinite(numericValue)) return 0;
    return Math.max(0, Math.floor(numericValue));
}

// Pastille « cadeau ×N » affichée à côté du nom tant qu'il reste des tours bonus accumulés.
/**
 * « Tour bonus » d'un sort : le lanceur (sa classe, ou l'ennemi) gagne seulement la pastille cadeau, sans remplir sa barre d'action. Elle est lue à la fin de SON
 * tour de plateau (finishPlayerTurn / finishEnemyTurn) : gagnée pendant son propre tour, elle sert aussitôt (il rejoue) ; gagnée pendant le tour de l'autre, elle attend
 * le sien. Renvoie toujours false (barre non remplie).
 */
export function grantActionBonus(caster, spell = null){
    addBonusTurn(caster, 1);
    return false;
}
export function bonusTurnBadge(entity){
    const n = normalizeBonusTurnValue(entity?.bonusTurn);
    if(n <= 0) return '';
    return `<span class="bonus-turn-badge" title="${n} tour${n > 1 ? 's' : ''} bonus en réserve">${svgIcon('gift')}×${n}</span>`;
}

export function addBonusTurn(entity, amount = 1){
    if(!entity) return 0;

    const currentTurns = normalizeBonusTurnValue(entity.bonusTurn);
    const turnsToAdd = Math.max(0, Math.floor(Number(amount) || 0));
    entity.bonusTurn = currentTurns + turnsToAdd;
    return entity.bonusTurn;
}

// Couleurs de qì d'un sort : une (coût simple) ou plusieurs (coût multi-qì).
export function spellColorsOf(spell){
    if(!spell) return [];
    if(spell.cost && typeof spell.cost === 'object') return Object.keys(spell.cost);
    if(Array.isArray(spell.colors) && spell.colors.length > 0) return spell.colors;
    return spell.color ? [spell.color] : [];
}

// Coût en HTML : pastille + montant par couleur, « + » entre deux couleurs ; le sort multi-qì est marqué `spell-multi`.
const MANA_HEX = { red: '#e74c3c', blue: '#3498db', green: '#2ecc71', yellow: '#f1c40f', purple: '#9b59b6' };
// Coût d'un sort en { couleur: quantité } (forme unique pour `cost` nombre ou objet).
function spellCostEntries(sp){
    if(typeof sp?.cost === 'number') return [[sp.color, sp.cost]];
    if(sp?.cost && typeof sp.cost === 'object') return Object.entries(sp.cost);
    return [];
}

// Mini-barre collée à la jauge de rage : un tronçon par couleur de qì requise, rempli selon le qì possédé
// (tronçon vide / pointillé = couleur manquante).
export function ultimateManaBarHtml(entity, spell){
    const parts = ultimateCostEntries(spell).map(([color, need]) => {
        const have = entity?.cheatFreeSpells === true ? need : collectedUltimateMana(entity, color);
        const pct = need > 0 ? Math.min(100, Math.round(have / need * 100)) : 100;
        const label = `${color} ${Math.min(have, need)}/${need}`;
        return `<span class="ult-mana-seg${have >= need ? ' ok' : ' missing'}${color === 'yellow' ? ' light' : ''}" style="--seg-c:${MANA_HEX[color] || '#888'};--seg-fill:${pct}%;flex:${Math.max(1, need)}" title="${label}"><span class="ult-mana-num">${Math.min(have, need)}</span></span>`;
    });
    return parts.length ? `<div class="ult-mana-bar" aria-hidden="true">${parts.join('')}</div>` : '';
}

// Fiche de la jauge de Xiūxiān : remplissage et effet de la classe du tour (plus de texte explicatif sur la jauge), rappel de la règle de l'ultime.
export function transeTooltipHtml(entity, ultimate){
    const filled = Math.floor(entity?.rage || 0);
    return `<div class="spell-tooltip-title">XIŪXIĀN · ${isInTranse(entity) ? `${Math.max(1, Math.floor(entity.transe || 1))} tour(s) restant(s)` : `${filled} / 100`}</div>`
        + `<div class="spell-tooltip-line">${describeTranse(isInTranse(entity) ? entity.transeClass : getTurnClass())}</div>`
        + (ultimate ? `<div class="spell-tooltip-line">Les invocations du Mage sont de simples sorts de sa liste : aucune jauge requise.</div>` : '');
}

// Fiche de l'ultime (appui long / survol de la jauge) : nom, coût en qì avec le qì possédé, effet.
export function getUltimateTooltipHtml(entity, spell){
    const cost = ultimateCostEntries(spell).map(([color, need]) => {
        const have = entity?.cheatFreeSpells === true ? need : collectedUltimateMana(entity, color);
        return `<span class="ult-cost${have >= need ? '' : ' missing'}">${costBadge(color, `${Math.min(have, need)}/${need}`)}</span>`;
    }).join(' ');
    return `<div class="spell-tooltip-title">INVOCATION · ${spell.name}</div>`
        + `<div class="spell-tooltip-line">Qì : ${cost}</div>`
        + getSpellTooltipHtml(spell);
}

// Gomette de coût : disque de la couleur du qì avec la quantité écrite dedans.
const costBadge = (color, text) => `<span class="cost-badge mana-${color}${color === 'yellow' ? ' cost-badge-light' : ''}" title="${color}">${text}</span>`;
export function spellCostHtml(sp, entity = null){
    // Avec un lanceur : chaque couleur du coût d'un sort multi-qì est marquée atteinte (`met`) ou manquante (`unmet`).
    if(entity && sp.cost && typeof sp.cost === 'object'){
        return Object.entries(sp.cost).map(([color, amount]) => { const real = spellCostFor(entity, amount); return `<span class="cost-part ${entity.cheatFreeSpells === true || (entity.mana?.[color] || 0) >= real ? 'met' : 'unmet'}">${costBadge(color, real)}</span>`; }).join('');
    }
    const shown = amount => spellCostFor(entity, amount);
    if(typeof sp.cost === 'number') return costBadge(sp.color, shown(sp.cost));
    if(sp.cost && typeof sp.cost === 'object'){
        return Object.entries(sp.cost).map(([color, amount]) => costBadge(color, shown(amount))).join('');
    }
    return '';
}
// Marque visuelle d'un sort : petite barre de couleur sous le bouton, dégradée aux deux couleurs d'un sort multi-qì (CSS `.spell-multi`) ou unie pour un sort mono-qì (`.spell-mono`).
export function markMultiManaSpell(el, sp){
    const colors = spellColorsOf(sp);
    if(!colors.length) return;
    el.classList.add(colors.length < 2 ? 'spell-mono' : 'spell-multi');
    el.style.setProperty('--spell-c1', MANA_HEX[colors[0]] || '#888');
    el.style.setProperty('--spell-c2', MANA_HEX[colors[colors.length - 1]] || '#888');
}

function getPrimarySpellColor(spell, target = null){
    if(!spell || typeof spell !== 'object') return null;

    // Sort multi-qì : on retient la couleur la plus pertinente contre la cible (sa faiblesse, sinon une couleur qu'elle ne maîtrise pas)
    const multi = spellColorsOf(spell);
    if(multi.length > 1 && target){
        if(target.weakColor && multi.includes(target.weakColor)) return target.weakColor;
        const other = multi.find(c => c !== target.preferredColor);
        if(other) return other;
    }
    if(Array.isArray(spell.colors) && spell.colors.length > 0) {
        return spell.colors[0];
    }
    if(Array.isArray(spell.couleurs) && spell.couleurs.length > 0) {
        return spell.couleurs[0];
    }
    if(typeof spell.color === 'string' && spell.color.trim().length > 0) {
        return spell.color;
    }
    if(spell.cost && typeof spell.cost === 'object') {
        const keys = Object.keys(spell.cost);
        return keys.length > 0 ? keys[0] : null;
    }

    return null;
}

function applyEnemyColorAffinityModifier(target, damage, sourceColor){
    if(target !== enemy) {
        return {
            modifiedDamage: damage,
            affinityType: null,
            delta: 0
        };
    }

    const color = typeof sourceColor === 'string' ? sourceColor.toLowerCase() : null;
    const preferredColor = typeof target.preferredColor === 'string' ? target.preferredColor.toLowerCase() : null;
    const weakColor = typeof target.weakColor === 'string' ? target.weakColor.toLowerCase() : null;
    const levelDelta = Math.max(0, Math.floor(target.level || 0));

    if(!color || levelDelta <= 0) {
        return {
            modifiedDamage: damage,
            affinityType: null,
            delta: 0
        };
    }

    if(preferredColor && color === preferredColor) {
        const reduced = Math.max(0, damage - levelDelta);
        return {
            modifiedDamage: reduced,
            affinityType: 'force',
            delta: damage - reduced
        };
    }

    if(weakColor && color === weakColor) {
        return {
            modifiedDamage: damage + levelDelta,
            affinityType: 'faiblesse',
            delta: levelDelta
        };
    }

    return {
        modifiedDamage: damage,
        affinityType: null,
        delta: 0
    };
}

// Résultat { damage, crit, block } du dernier sort de dégâts résolu par applyDamage (pour l'animation et le journal).
let lastSpellStrike = null;

// Dégâts réellement infligés par le dernier sort (bonus, critique et blocage inclus), `fallback` si aucun jet n'a eu lieu.
export function lastSpellDamage(fallback){
    return lastSpellStrike ? lastSpellStrike.damage : fallback;
}

/**
 * Dégâts à `target`. Un sort ou une arme DE ZONE (targeting.js) qui touche l'ennemi ciblé touche aussi tous les autres ennemis vivants
 * (chacun avec sa propre défense et ses résistances) ; un coup ciblé ne touche que l'ennemi visé.
 */
const isAreaHit = options => Boolean(options.area) || Boolean(options.sourceSpell && isAreaSpell(options.sourceSpell));

/**
 * Crânes de l'ennemi : dégâts de zone, le total est RÉPARTI entre les membres de l'équipe encore debout (Hou Yi, s'il n'est pas à terre, puis chaque compagnon
 * vivant), chacun sur sa propre barre de vie. Un compagnon touché passe par le bouclier d'allié (`allyShield`) de `applyDamageCore`.
 */
function applyPartySkullDamage(damage, options){
    const saved = gameState.allyShield;
    let dealt = 0;
    const living = livingAllies(gameState.allies);
    damage = skullShare(damage, (gameState.heroKo ? 0 : 1) + living.length);
    try {
        if(!gameState.heroKo){ gameState.allyShield = null; dealt += applyDamageCore(player, damage, { ...options, splash: true }); }
        for(const ally of living){
            if(gameState.combatState !== 'active') break;
            gameState.allyShield = ally;
            dealt += applyDamageCore(player, damage, { ...options, splash: true });
        }
    } finally { gameState.allyShield = saved; }
    return dealt;
}

export function applyDamage(target, damage, options = {}){
    if(target === player && options.area && options.damageSource === 'skull' && !options.splash && damage > 0) return applyPartySkullDamage(damage, options);
    const others = (target === enemy && !options.splash && damage > 0 && isAreaHit(options)) ? livingFoes(gameState.foes).filter(f => f !== enemy) : [];
    const focus = enemy;
    if(others.length && options.damageSource === 'skull') damage = skullShare(damage, others.length + 1);   // crânes : le total est réparti entre tous les ennemis
    let dealt = applyDamageCore(target, damage, options);
    if(others.length && gameState.combatState === 'active'){
        log(`Zone : ${others.length > 1 ? 'les autres ennemis sont touchés' : `${others[0].name} est touché`} aussi.`);
        for(const foe of others){
            if(gameState.combatState !== 'active' || foe.hp <= 0) continue;
            enemy = foe;   // le temps du coup : les règles « ennemi » (résistances, comportement, récompenses) visent ce combattant
            dealt += applyDamageCore(foe, damage, { ...options, splash: true });
        }
        if(gameState.combatState === 'active' && focus.hp > 0) enemy = focus;   // la cible choisie reste la cible (sauf si elle est tombée)
        else if(gameState.combatState === 'active' && enemy.hp <= 0){ const next = livingFoes(gameState.foes)[0]; if(next) enemy = next; }
    }
    return dealt;
}

/** Nom du personnage touché par le dernier coup reçu par l'équipe (compagnon qui encaisse, sinon Hou Yi) : annonces d'attaque ennemie. */
export const partyHitName = () => gameState.lastVictim || player.name || 'Hou Yi';
/** Nom du personnage que le prochain coup ennemi toucherait (compagnon protégé, Hou Yi à terre → un compagnon, sinon Hou Yi) : annonces sans dégâts. */
export function partyTargetName(){
    const shield = gameState.allyShield && !gameState.allyShield.ko ? gameState.allyShield : (gameState.heroKo ? pickAnyAlly(gameState.allies) : null);
    return shield ? shield.name : (player.name || 'Hou Yi');
}

function applyDamageCore(target, damage, options = {}){
    if(!target) return 0;
    // Action ennemie qui vise un compagnon, ou Hou Yi à terre : un compagnon vivant encaisse à la place (barre de vie propre ; hors de combat à 0 PV).
    let shield = gameState.allyShield && !gameState.allyShield.ko ? gameState.allyShield : null;
    if(!shield && target === player && gameState.heroKo) shield = pickAnyAlly(gameState.allies);
    if(target === player && shield){
        const ally = shield;
        gameState.lastVictim = ally.name;
        const result = damageAlly(ally, Math.max(0, Math.floor(damage || 0)));
        log(`${ally.name} encaisse ${result.damage} dégâts (${ally.hp}/${ally.maxHp} PV).`);
        const reflectPct = Math.floor(ally.transe || 0) > 0 ? (transeEffectFor(ally.transeClass).reflectPct || 0) : 0;   // Roues de Feu de Nezha : il renvoie une part des coups
        if(reflectPct > 0 && result.damage > 0 && enemy.hp > 0){
            const reflected = Math.floor(result.damage * reflectPct / 100);
            if(reflected > 0){ enemy.hp = Math.max(0, enemy.hp - reflected); log(`Roues de Feu : ${reflected} dégâts renvoyés à ${enemy.name}.`); }
        }
        if(result.ko){
            log(`${ally.name} est hors de combat !`);
            if(gameState.heroKo && !livingAllies(gameState.allies).length && gameState.combatState === 'active') handlePlayerDeath();   // toute l'équipe est à terre
        }
        updateStats();
        return result.damage;
    }
    if(target === player) gameState.lastVictim = player.name || 'Hou Yi';
    let normalizedDamage = Math.max(0, Math.floor(damage || 0));
    // Fureur du Tigre Blanc (Xiūxiān du Guerrier) : les dégâts de l'arme et des crânes sont multipliés.
    if(target === enemy && (options.damageSource === 'weapon' || options.damageSource === 'skull')) normalizedDamage *= xiuEffect().physMult || 1;
    // Talisman de Résonance de l'ennemi : ses sorts frappent plus fort (dégâts directs et dégâts par case des sorts de plateau).
    if(options.sourceSpell && options.caster === enemy && target === player && normalizedDamage > 0) normalizedDamage = cappedEnemyHit(normalizedDamage, spellAmplifierOf(enemy), player.maxHp, enemy.hitShareCap, enemy.hitShareStrict);   // plafond : pas de coup fatal par le multiplicateur

    // Les sorts de dégâts peuvent aussi être critiques (attaque du lanceur) et bloqués (défense de la cible).
    lastSpellStrike = null;
    if(options.sourceSpell && normalizedDamage > 0 && (target === player || target === enemy)) {
        const caster = target === player ? enemy : player;
        const weakened = caster === enemy ? Math.max(0, Math.floor(enemy.statusEffects?.weakenedAmount || 0)) : 0;
        // Les ultimes sont inblocables et imparables : on les résout contre une cible sans défense (le critique reste possible).
        const strike = resolveStrike(normalizedDamage, caster, options.sourceSpell.ultimate ? {} : target, { weakened });
        normalizedDamage = strike.damage;
        strike.damage = normalizedDamage;
        lastSpellStrike = strike;
        if(strike.crit) log(`${options.sourceSpell.name} : coup critique !`);
        if(strike.block === 'total') log(`${escapeHtml(target.name)} bloque entièrement ${options.sourceSpell.name}.`);
        else if(strike.block === 'partial') log(`${escapeHtml(target.name)} pare ${options.sourceSpell.name}.`);
    }

    // Style de jeu du héros (playStyles.js) : multiplicateurs de dégâts infligés et subis, sans toucher aux statistiques.
    if(normalizedDamage > 0 && !options.sourceSpell?.ultimate) {
        if(target === enemy) normalizedDamage = styleDamageDealt(player, normalizedDamage, Boolean(options.sourceSpell));
        else if(target === player) normalizedDamage = styleDamageTaken(player, normalizedDamage);
    }

    // Effets d'équipement (gearEffects.js) : bonus du héros contre une altération ou une couleur de sort, résistances selon la source des dégâts.
    // Ni poison, ni reflet, ni ultime : seulement les coups (crânes, armes, sorts).
    if(normalizedDamage > 0 && !options.sourceSpell?.ultimate && (options.sourceSpell || options.damageSource === 'skull' || options.damageSource === 'weapon')){
        if(target === enemy){
            const boosted = boostedDamageDealt(player, enemy, normalizedDamage, { colors: options.sourceSpell ? spellColorsOf(options.sourceSpell) : [] });
            if(boosted.damage > normalizedDamage){ log(`Équipement : +${boosted.damage - normalizedDamage} dégâts (${boosted.notes.join(', ')}).`); normalizedDamage = boosted.damage; }
        } else if(target === player){
            const source = options.sourceSpell ? 'spell' : options.damageSource;
            const resisted = resistedDamageTaken(player, normalizedDamage, source);
            if(resisted.damage < normalizedDamage){ log(`Équipement : −${normalizedDamage - resisted.damage} dégâts subis (résistance ${resisted.pct} %).`); normalizedDamage = resisted.damage; }
        }
    }

    // Comportement du boss (enemyBehaviors.js) : armure de givre, garde du chevalier, rupture de l'échauffement du dragon.
    if(target === enemy && normalizedDamage > 0 && !options.sourceSpell?.ultimate && enemy.behavior){
        const kind = damageKindOf(options);
        const adj = adjustDamageTaken(enemy.behavior, normalizedDamage, { kind, colors: options.sourceSpell ? spellColorsOf(options.sourceSpell) : [] });
        if(adj.notes.length) log(`${escapeHtml(enemy.name)} : ${adj.notes.join(', ')}.`);
        normalizedDamage = adj.damage;
        if(adj.melted) playSfx('armorMelt');
        if(adj.melted && cureStatuses(player, ['chilled']).length) log('La chaleur dissipe le ralentissement : vous retrouvez votre rythme !');
        if(adj.counterReady) log(`${escapeHtml(enemy.name)} prépare une contre-attaque !`);
    }
    if(target === enemy && normalizedDamage > 0 && enemy.bossScript && noteChargeDamage(enemy.bossScript, enemy, normalizedDamage)){
        log(`Brèche ! ${escapeHtml(enemy.name)} est déséquilibré : ${enemy.bossScript.name} sera interrompu.`);
    }

    normalizedDamage = cursedDamage(target, normalizedDamage);   // Maudit : dégâts majorés
    // Calibrage de la durée (combatBalance.js) : multiplicateur des dégâts infligés au héros par l'ennemi (1 tant qu'il n'y a pas de mesures).
    const enemyDamageScale = (target === player && enemy.damageScale > 0) ? enemy.damageScale : 1;
    if(enemyDamageScale !== 1 && normalizedDamage > 0) normalizedDamage = Math.max(1, Math.round(normalizedDamage * enemyDamageScale));

    const sourceColor = options.sourceColor || getPrimarySpellColor(options.sourceSpell, target);
    const affinityResult = applyEnemyColorAffinityModifier(target, normalizedDamage, sourceColor);
    normalizedDamage = affinityResult.modifiedDamage;
    if(cheatOneShot && target === enemy && normalizedDamage > 0) normalizedDamage = Math.max(normalizedDamage, (enemy.hp || 0) + (enemy.shield || 0) + 1);

    if(affinityResult.affinityType === 'force' && affinityResult.delta > 0) {
        log(`${escapeHtml(target.name)} résiste (${target.preferredColor}) : -${affinityResult.delta} dégâts (niveau ${target.level}).`);
    } else if(affinityResult.affinityType === 'faiblesse' && affinityResult.delta > 0) {
        log(`${escapeHtml(target.name)} est faible à ${sourceColor} : +${affinityResult.delta} dégâts (niveau ${target.level}).`);
    }

    // Bouclier équipé : absorbe un total de dégâts par combat (`absorbDamage`).
    if(target === player && normalizedDamage > 0 && player.shieldAbsorbLeft > 0) {
        const absorbedByShield = Math.min(player.shieldAbsorbLeft, normalizedDamage);
        player.shieldAbsorbLeft -= absorbedByShield;
        normalizedDamage -= absorbedByShield;
        log(`${player.equipment?.leftHand?.name || 'Votre bouclier'} absorbe ${absorbedByShield} dégâts.`);
    }

    // Bouclier mana: certains sorts redirigent les dégâts subis vers une réserve de qì.
    if(target === player && normalizedDamage > 0) {
        const manaShield = player.statusEffects?.manaShield;
        const shieldColor = manaShield?.color;
        const shieldTurns = Math.max(0, Math.floor(manaShield?.turns || 0));
        if(shieldColor && shieldTurns > 0) {
            const availableMana = Math.max(0, Math.floor(player.mana?.[shieldColor] || 0));
            const absorbed = Math.min(availableMana, normalizedDamage);
            if(absorbed > 0) {
                player.mana[shieldColor] = availableMana - absorbed;
                normalizedDamage -= absorbed;
                log(`Bouclier de qì (${shieldColor}) absorbe ${absorbed} dégâts.`);
            }

            if(player.mana[shieldColor] <= 0) {
                delete player.statusEffects.manaShield;
                log(`Le bouclier de qì se dissipe.`);
            }
        }
    }

    const currentHp = Math.max(0, Math.floor(target.hp || 0));
    // Tutoriel : plancher de PV de l'adversaire (il ne meurt qu'à l'étape finale, sans gonfler ses PV).
    const hpFloor = target === enemy ? Math.max(0, Math.min(currentHp, tutorialCallbacks.enemyHpFloor || 0)) : 0;
    const nextHp = Math.max(hpFloor, currentHp - normalizedDamage);
    target.hp = nextHp;
    if(gameState.combatState === 'active') { if(target === enemy) recordDamageDealt(currentHp - nextHp, Date.now(), options.sourceSpell ? 'spell' : (options.damageSource || 'other')); else if(target === player) recordDamageTaken(currentHp - nextHp, (currentHp - nextHp) / (options.damageSource === 'boss' ? 1 : enemyDamageScale * (enemy.bakedDamageMult || 1))); }   // mesures d'équilibrage (combatBalance.js)
    if(normalizedDamage > 0 && nextHp > 0 && wakeIfAsleep(target)) log(`${escapeHtml(target.name)} se réveille en subissant des dégâts !`);   // Endormi : un dégât réveille
    // Le téléphone vibre quand le joueur subit des dégâts (plus long si le coup est lourd ; option « Vibrations »).
    if(target === player && currentHp - nextHp > 0) vibrate(Math.min(260, 70 + Math.round(190 * (currentHp - nextHp) / Math.max(1, player.maxHp))), true);

    // Jauge de rage : se charge quand le joueur perd des PV en combat.
    if(target === player && currentHp - nextHp > 0 && gameState.combatState === 'active') {
        addRage(player, boostedRageGain(player, rageFromDamage(currentHp - nextHp, player.maxHp)));
    }

    if(target === player && normalizedDamage > 0 && enemy.hp > 0) {
        // Gorgerin antique de la Charrette : une part des dégâts reçus retourne à l'ennemi.
        const ancientReflect = Math.min(100, stuffTotals(player).reflectPct + (xiuEffect().reflectPct || 0));   // + Muraille de Jade (Xiūxiān du Commandant)
        if(ancientReflect > 0) {
            const reflected = Math.floor((normalizedDamage * ancientReflect) / 100);
            if(reflected > 0) {
                enemy.hp = Math.max(0, enemy.hp - reflected);
                log(`${xiuEffect().reflectPct ? 'Roues de Feu' : 'Gorgerin antique'} : ${reflected} dégâts renvoyés à ${enemy.name}.`);
            }
        }
        const reflectTurns = Math.max(0, Math.floor(player.statusEffects?.reflectDamage || 0));
        const reflectPercent = Math.max(0, Math.floor(player.statusEffects?.reflectDamagePercent || 0));
        if(reflectTurns > 0 && reflectPercent > 0) {
            const reflected = Math.max(0, Math.floor((normalizedDamage * reflectPercent) / 100));
            if(reflected > 0) {
                const enemyHpBefore = enemy.hp;
                const enemyHpAfter = Math.max(0, enemyHpBefore - reflected);
                enemy.hp = enemyHpAfter;
                log(`Miroir de Bronze renvoie ${enemyHpBefore - enemyHpAfter} dégâts à ${enemy.name}.`);
            }
        }

        const counterTurns = Math.max(0, Math.floor(player.statusEffects?.counterOnBlock || 0));
        const counterDmg = Math.max(0, Math.floor(player.statusEffects?.counterOnBlockDmg || 0));
        if(counterTurns > 0 && counterDmg > 0 && (player.defense || 0) > 0) {
            const enemyHpBefore = enemy.hp;
            const enemyHpAfter = Math.max(0, enemyHpBefore - counterDmg);
            enemy.hp = enemyHpAfter;
            log(`Contre-attaque inflige ${enemyHpBefore - enemyHpAfter} dégâts à ${enemy.name}.`);
        }
    }

    if(target === enemy && normalizedDamage > 0) {
        const drainTurns = Math.max(0, Math.floor(player.statusEffects?.drainOnHit || 0));
        const drainAmount = Math.max(0, Math.floor(player.statusEffects?.drainOnHitAmount || 0));
        if(drainTurns > 0 && drainAmount > 0) {
            const manaColors = ['red', 'blue', 'green', 'yellow', 'purple'];
            let remaining = drainAmount;
            for(const color of manaColors) {
                if(remaining <= 0) break;
                const available = Math.max(0, Math.floor(enemy.mana[color] || 0));
                if(available <= 0) continue;
                const steal = Math.min(available, remaining);
                enemy.mana[color] -= steal;
                remaining -= steal;
            }
            const drained = drainAmount - remaining;
            if(drained > 0) {
                log(`Flèches Sifflantes drainent ${drained} qì ennemi.`);
            }
        }
    }

    if(gameState.combatState === 'active') {
        if(player.hp <= 0 && !gameState.heroKo) {
            handlePlayerDeath();   // première chute : Hou Yi à terre (un compagnon tient) ou défaite
        } else if(partyWiped()) {
            handlePlayerDeath();
        } else if(enemy.hp <= 0) {
            handleEnemyDefeated();
        }
    }

    return currentHp - nextHp;
}

function getMissingManaColor(entity, spell){
    if(!entity || !entity.mana || !spell) return null;

    if(typeof spell.cost === 'number') {
        return (entity.mana[spell.color] || 0) >= spellCostFor(entity, spell.cost) ? null : spell.color;
    }

    if(spell.cost && typeof spell.cost === 'object') {
        for(const [color, amount] of Object.entries(spell.cost)) {
            if((entity.mana[color] || 0) < spellCostFor(entity, amount)) return color;
        }
    }

    return null;
}

export function consumeSpellMana(entity, spell){
    if(!entity || !entity.mana || !spell) return;
    if(entity.cheatFreeSpells === true) return;

    const paid = {};
    if(typeof spell.cost === 'number') {
        paid[spell.color] = spellCostFor(entity, spell.cost);
    } else if(spell.cost && typeof spell.cost === 'object') {
        Object.entries(spell.cost).forEach(([color, amount]) => { paid[color] = spellCostFor(entity, amount); });
    }
    Object.entries(paid).forEach(([color, amount]) => {
        entity.mana[color] = Math.max(0, (entity.mana[color] || 0) - amount);
    });
    flyManaSpend(entity === player, paid, { toSpellId: entity === player ? spell.id : null });
}

function enemyInflictsAlteration(caster, target, spell){
    const turns = Math.max(1, Math.floor(spell.duration || 1));
    let label, landed;
    if(spell.effect === 'preventItems'){
        label = { icon: 'lock', name: 'Scellé', text: 'armes et objets bloqués' };
        landed = inflictAlteration(target, 'sealed', turns);
        if(landed && (spell.weakenAmount ?? 4) > 0) inflictAlteration(target, 'weakened', turns, { weakenedAmount: spell.weakenAmount ?? 4 });
    } else {
        const alt = alterationOfSpell(spell);
        if(!alt) return;
        label = alt.label;
        landed = inflictAlteration(target, alt.key, alt.turns, alt.extra);
        if(spell.alsoChill){   // Paume de Givre : étourdi et ralenti ; le ralentissement est posé même si l'étourdissement est refusé
            const chilled = inflictAlteration(target, 'chilled', turns);
            if(chilled && !landed){ label = { icon: 'snow', name: 'Ralenti', text: 'gagne moins de points de combat' }; landed = true; }
            else if(chilled) label = { icon: 'snow', name: 'Étourdi et ralenti', text: 'perd son prochain tour et gagne moins de points de combat' };
        }
    }
    showCombatAnimation({ icon: label.icon, title: spell.name, damage: landed ? `${label.name} ${turns} tours` : 'Résisté', source: caster.name, target: `→ ${partyTargetName()}` }, false);
    log(landed
        ? `${escapeHtml(caster.name)} lance ${spell.name} : vous êtes ${label.name.toLowerCase()} pendant ${turns} tours (${label.text}).`
        : `${escapeHtml(caster.name)} lance ${spell.name}, mais vous y résistez (immunité ou équipement).`);
}

// Équivalents ennemis des sorts du héros (`enemyOps`, voir enemies.js) : l'ennemi se renforce, vole du qì ou des points d'action, ou affaiblit le héros.
// Renvoie les textes d'effet (animation) ; chaque effet est aussi écrit dans le journal.
function runEnemyOps(caster, target, spell){
    const out = [];
    const name = escapeHtml(caster.name);
    (spell.enemyOps || []).forEach(op => {
        if(op.op === 'buff'){
            addStatBuff(caster, { attack: op.attack || 0, defense: op.defense || 0, turns: op.turns });
            out.push(describeStatBuff({ attack: op.attack || 0, defense: op.defense || 0, turns: op.turns }));
        } else if(op.op === 'status'){
            caster.statusEffects = caster.statusEffects || {};
            caster.statusEffects[op.key] = Math.max(caster.statusEffects[op.key] || 0, op.turns);
            out.push(`${op.key === 'immunityEffects' ? 'Immunisé' : op.key} ${op.turns} tours`);
        } else if(op.op === 'alter'){
            const landed = inflictAlteration(target, op.key, op.turns, op.extra || {});
            out.push(landed ? `Vous : ${op.key === 'weakened' ? 'affaibli' : 'ralenti'} ${op.turns} tours` : 'Résisté');
        } else if(op.op === 'poison'){
            const dmg = inflictPoison(target, op.dmg, op.turns);
            out.push(dmg > 0 ? `Empoisonné (${dmg}/tour)` : 'Résisté');
        } else if(op.op === 'gainMana'){
            const colorsToFill = op.color && caster.mana && op.color in caster.mana ? [op.color] : Object.keys(caster.mana || {});
            colorsToFill.forEach(c => addManaForColor(caster, c, op.amount, { applyGainBonus: false }));
            out.push(`+${op.amount} qì`);
        } else if(op.op === 'drainMana'){
            let total = 0;
            Object.keys(target.mana || {}).forEach(c => {
                const lost = Math.min(Math.floor(target.mana[c] || 0), op.amount);
                if(lost <= 0) return;
                target.mana[c] -= lost;
                total += lost;
                addManaForColor(caster, c, lost, { applyGainBonus: false });
            });
            out.push(total ? `-${total} qì` : 'Aucun qì à absorber');
        } else if(op.op === 'gainCP'){
            caster.combatPoints = (caster.combatPoints || 0) + op.amount;
            out.push(`+${op.amount} point${op.amount > 1 ? 's' : ''} d'action`);
        } else if(op.op === 'stealCP'){
            const stolen = Math.min(Math.max(0, Math.floor(target.combatPoints || 0)), op.amount);
            target.combatPoints = (target.combatPoints || 0) - stolen;
            caster.combatPoints = (caster.combatPoints || 0) + stolen;
            out.push(stolen ? `Vole ${stolen} point${stolen > 1 ? 's' : ''} d'action` : 'Aucun point à voler');
        }
    });
    if(out.length) log(`${name} lance ${spell.name} : ${out.join(', ')}.`);
    return out;
}

export function applyStandardSpellEffects(caster, target, spell, isPlayerCaster){
    if(spell.effect === 'statBuff' && !isPlayerCaster){
        const buff = { attack: spell.atkBuff || 0, defense: spell.defBuff || 0, turns: spell.duration || 1 };
        addStatBuff(caster, buff);
        showCombatAnimation({ icon: buff.attack > 0 ? 'sword' : 'shield', title: spell.name, heal: describeStatBuff(buff), source: caster.name, target: `→ ${caster.name}` }, false);
        log(`${escapeHtml(caster.name)} lance ${spell.name} : ${describeStatBuff(buff)}.`);
        return;
    }
    // Altérations lancées par l'ennemi contre le héros (Muet, Maudit, Pétrifié, Endormi, Épuisé, Corrompu, Scellé).
    if(!isPlayerCaster && (spell.effect === 'alterEnemy' || spell.effect === 'preventItems')){
        enemyInflictsAlteration(caster, target, spell);
        return;
    }
    const opsText = !isPlayerCaster && spell.enemyOps ? runEnemyOps(caster, target, spell) : [];   // équivalents ennemis des sorts du héros (rage, gemmes, bouclier…)
    const intelligenceBonus = getPrimaryAttributeEffect(caster, "intelligence");
    if(spell.dmg && confusedSelfHit(caster)){ target = caster; log(`${escapeHtml(caster.name)} est confus : ${spell.name} se retourne contre lui !`); }   // Confus : peut subir ses propres attaques
    let enemyAnimShown = false;   // sort ennemi sans dégâts ni soin : une annonce générique est affichée en fin de fonction

    if(spell.dmg){
        enemyAnimShown = true;
        let spellFlags = '';
        const spellColors = spellColorsOf(spell);
        const targetResistance = spellColors.length
            ? spellColors.reduce((sum, c) => sum + (target.resistances?.[c] || 0), 0) / spellColors.length   // multi-qì : résistance moyenne
            : (target.resistances?.[spell.color] || 0);
        const allyBonus = isPlayerCaster && gameState.turnClass && gameState.turnClass !== 'assassin' ? allyWeaponBonus(allyEquippedWeapon(player, gameState.turnClass)) : 0;   // arme équipée du compagnon qui lance le sort
        let dmg = Math.floor((spell.dmg + intelligenceBonus + allyBonus) * (1 - targetResistance));
        if(isPlayerCaster && target !== caster){   // synergies (synergy.js) : couleur partagée dans le grimoire, alternance des classes
            const cls = gameState.turnClass || 'assassin';
            const loadout = cls === 'assassin' ? player.activeSpells : activeAllySpells(player, cls);
            const grimoire = grimoireSynergyPct(loadout, spell), alternate = alternationPct(gameState.lastStrikeClass, cls);
            dmg = applySynergy(dmg, grimoire, alternate);
            gameState.lastStrikeClass = cls;
            if(grimoire || alternate) log(`Synergie : ${[grimoire ? 'grimoire accordé' : '', alternate ? 'relais entre classes' : ''].filter(Boolean).join(' et ')} (+${Math.min(10, grimoire + alternate)} %).`);
        }
        if(isPlayerCaster && target.prep?.weaknessRevealed){
            dmg = weaknessDamage(dmg, spellColors.includes(target.weakColor) ? target.weakColor : spell.color, target.weakColor, true);
        }
        if(!isPlayerCaster && target.damageReduction > 0) {
            dmg = Math.max(1, Math.floor(dmg * (1 - target.damageReduction)));
        }
        applyDamage(target, dmg, { sourceSpell: spell, caster });
        if(lastSpellStrike) {
            dmg = lastSpellStrike.damage;
            spellFlags = `${lastSpellStrike.crit ? ' CRITIQUE !' : ''}`;
        }
        const spellStrike = lastSpellStrike && (lastSpellStrike.block !== 'none') ? lastSpellStrike : null;

        if(isPlayerCaster) {
            playSfx('spellHit', { isPlayer: true });
            if(spellStrike) showStrikeAnimation({ icon: 'fire', title: spell.name, target: `→ ${target.name}` }, spellStrike, true, dmg);
            else showCombatAnimation({ icon: 'fire', title: spell.name, damage: `-${Math.floor(dmg)} dégâts${spellFlags}`, target: `→ ${target.name}` }, true);
            log(`${spell.name} inflige ${dmg} dégâts.`);
        } else {
            playSfx('spellHit', { isPlayer: false });
            if(spellStrike) showStrikeAnimation({ icon: 'fire', title: spell.name, source: caster.name, target: `→ ${partyHitName()}` }, spellStrike, false, dmg);
            else showCombatAnimation({ icon: 'fire', title: spell.name, damage: `-${Math.floor(dmg)} dégâts${spellFlags}`, source: caster.name, target: `→ ${partyHitName()}` }, false);
            log(`${escapeHtml(caster.name)} lance ${spell.name} ! ${dmg} dégâts.`);
        }
    }

    if(spell.poisonDmg){   // Poison du Lotus Noir : le sort empoisonne sa cible en plus des dégâts
        const turns = Math.max(1, Math.floor(spell.poisonTurns || 1));
        const poisonDmg = cappedEnemyHit(spell.poisonDmg, spellAmplifierOf(caster), target.maxHp, caster?.hitShareCap, caster?.hitShareStrict);   // talisman de l'ennemi (plafonné)
        const poisoned = inflictAlteration(target, 'poisoned', turns, { poisonDamage: poisonDmg });
        log(poisoned ? `${escapeHtml(target.name)} est empoisonné : ${poisonDmg} dégâts par tour pendant ${turns} tours.` : `${escapeHtml(target.name)} résiste au poison.`);
    }

    if(spell.effect === 'bonusTurn'){   // Tir Furtif : le lanceur rejoue, quel qu'il soit
        log(grantActionBonus(caster, spell) ? `${spell.name} : la barre d'action de ${escapeHtml(caster.name)} se remplit aussitôt !` : `${spell.name} : ${escapeHtml(caster.name)} gagne un tour bonus !`);
    }

    if(spell.heal){
        enemyAnimShown = true;
        const healAmount = spell.heal + intelligenceBonus;
        const healResult = healEntity(caster, healAmount);   // Corrompu : le soin devient des dégâts
        if(healResult.harmed === 0) flyHeal(isPlayerCaster, healAmount);
        playSfx('heal', { isPlayer: isPlayerCaster });

        if(isPlayerCaster) {
            showCombatAnimation({ icon: 'leaf', title: spell.name, heal: `+${healAmount} HP`, target: '→ Vous' }, true);
            log(`${spell.name} soigne ${healAmount} HP.`);
        } else {
            showCombatAnimation({ icon: 'leaf', title: spell.name, heal: `+${healAmount} HP`, source: caster.name }, false);
            log(`${escapeHtml(caster.name)} utilise ${spell.name} et soigne ${healAmount} HP.`);
        }
    }

    // Tout sort lancé par l'ennemi (tour bonus, défense, statut…) doit montrer son animation, même sans dégâts ni soin.
    if(!isPlayerCaster && !enemyAnimShown){
        const detail = spell.effect === 'bonusTurn' ? 'Tour bonus !' : (opsText.join(' • ') || null);
        showCombatAnimation({ icon: 'spark', title: spell.name, heal: detail, source: caster.name, target: `→ ${caster.name}` }, false);
    }
}

// joueur
export let player = {
    name: "Hou Yi",
    hp: 100,
    maxHp: 100,
    mana: { ...EMPTY_MANA_POOL },
    maxMana: BASE_MANA_CAP,
    manaCaps: { red:BASE_MANA_CAP, blue:BASE_MANA_CAP, green:BASE_MANA_CAP, yellow:BASE_MANA_CAP, purple:BASE_MANA_CAP },
    attack: 15,
    level: 1,
    xp: 0,
    xpToNextLevel: 100,
    attributes: { strength:0, agility:0, intelligence:0, stamina:0, morale:0 },
    spells: [],
    activeSpells: [],  // sorts équipés (max 4)
    archivedSpells: [], // ids des sorts rangés dans les archives (masqués de la liste des sorts disponibles)
    equippedUltimate: null,  // id de l'ultime choisi (le seul utilisable en combat, via la jauge de rage)
    potions: { small: 0, medium: 0, large: 0 },   // potions de soin à usage unique (potions.js)
    skills: { progress: {}, learned: [], active: [] },   // compétences : PA par compétence, apprises, soutien activé (skills.js)
    unlockedUltimates: [],   // ultimes de légende (Quatre Gardiens Célestes) gagnés par quête, toutes classes (ultimates.js)
    availableSpells: [], // sorts débloqués
    weapons: [],  // armes possédées
    equippedWeapon: null,  // arme équipée
    availableWeapons: [],  // armes débloquées
    equipment: { rightHand: null, leftHand: null, item: null },  // système d'équipement multi-slot
    stuffOwned: [],  // casques, colliers, bracelets et bagues possédés (stuff.js)
    stuff: { head: null, neck: null, wrist: null, ring: null },  // stuff porté (ids)
    combatPoints: 0,
    bonusTurn: 0,
    abilities: [],  // aptitudes acquises
    class: null,  // classe du joueur (sorcerer, assassin, templar, barbarian)
    statusEffects: {},  // effets de statut actifs (poison, stun, buffs, etc.)
    defense: 0,  // défense du joueur
    inventory: [],  // inventaire des objets possédés
    activeInventoryIndex: null,  // index de l'objet actif n°1
    activeInventoryIndex2: null,  // index de l'objet actif n°2 (optionnel, d'un autre type que le n°1)
    sellTags: [],  // ids des objets dont l'excédent est à vendre au prochain marchand
    tempAttack: 0,  // bonus d'attaque temporaire
    tempDefense: 0,  // bonus de défense temporaire
    hasRevive: false,  // possède un effet de résurrection
    revivePercent: 0,  // pourcentage de HP à la résurrection
    unspentLevelPoints: 0, // points d'attribut a depenser apres les gains de niveaux
    gold: 0,  // zhu accumulés
    torch: false,  // torche achetée : éclaire les souterrains (world/underground.js)
    mount: null,  // monture achetée ('horse') : déplacements plus rapides sur les cartes
    defeatedBossTiers: [], // paliers de boss déjà nettoyés (5, 10, 15, ...)
    pendingBoss: null, // boss imposé tant qu'il n'est pas vaincu
    worldMap: { currentZoneId: null, visitedZoneIds: [] }, // régions découvertes (carte du monde)
    exploration: null // progression sur la carte d'exploration (voir exploration.js, arène comprise), créée au premier lancement
};

// Équipe automatiquement une arme de départ si le joueur n'en a encore aucune.
// Appelé à la création du personnage (choix de classe) et comme garde-fou
// pour les sauvegardes existantes créées avant l'introduction de cette règle.
export function grantStartingWeapon(weaponId){
    if(player.equippedWeapon) return null;
    if(Array.isArray(player.weapons) && player.weapons.length > 0) return null;

    const weapon = getWeaponById(weaponId) || allWeapons.find(w => w.minLevel <= player.level) || allWeapons[0];
    if(!weapon) return null;

    if(!player.weapons) player.weapons = [];
    if(!player.weapons.some(w => w.id === weapon.id)) {
        player.weapons.push(weapon);
    }
    player.equippedWeapon = weapon;
    if(player.equipment) player.equipment.rightHand = weapon;
    updateAvailableWeapons();
    log(`Vous recevez votre arme de départ : ${weapon.name}.`);
    return weapon;
}

// Un butin déjà possédé (même id dans le sac) est converti en zhu au prix de revente, sans message. Retourne vrai si converti.
export function sellDuplicateItem(item){
    if(!item || !Array.isArray(player.inventory) || !player.inventory.some(i => i?.id === item.id)) return false;
    player.gold = (player.gold || 0) + sellPriceOf('item', item);
    return true;
}

// Range dans le sac le butin d'un coffre d'exploration (tiré par chestLoot.js : rollChestLoot).
// Retourne les libellés à afficher en texte (ex. « Bague d'Archer en Jade (rare) »).
const RARITY_LABEL = { common: 'commune', uncommon: 'peu commune', rare: 'rare', legendary: 'légendaire' };
export function grantChestLoot({ loot = [] } = {}){
    if(!Array.isArray(player.inventory)) player.inventory = [];
    if(!Array.isArray(player.weapons)) player.weapons = [];
    const labels = [];
    loot.forEach(entry => {
        const rarityIcon = getRarityIcon(entry.rarity);
        const rarityText = RARITY_LABEL[entry.rarity] || entry.rarity;
        if(entry.kind === 'weapon' && entry.weapon) {
            if(player.weapons.some(w => w.id === entry.weapon.id)) return;
            player.weapons.push(entry.weapon);
            const lvl = entry.weapon.minLevel > player.level ? `, niv. ${entry.weapon.minLevel}` : '';
            labels.push(`${entry.weapon.name} (${rarityText}${lvl})`);
            log(`${getWeaponIcon(entry.weapon.type, entry.weapon.rarity)} Trouvé dans un coffre : ${entry.weapon.name} !`);
        } else if(entry.kind === 'item' && entry.item) {
            if(sellDuplicateItem(entry.item)) return;   // déjà possédé : converti en zhu, sans le dire
            player.inventory.push({ ...entry.item, applied: false });
            // Une relique n'a pas d'emplacement : on dit où elle va (bonus permanent, listée dans l'onglet Stuff).
            labels.push(entry.item.type === 'artifact' ? `${entry.item.name} (relique permanente, ${rarityText}, onglet Stuff)` : `${entry.item.name} (${rarityText})`);
            log(`${rarityIcon} Trouvé dans un coffre : ${entry.item.name} !`);
            if(entry.item.type === 'artifact') {
                applyArtifactEffects(player);
                log(entry.item.description);
            }
        }
    });
    if(labels.length) {
        normalizeActiveInventoryIndex();
        updateAvailableWeapons();
        updateInventoryTab();
    }
    return labels;
}

// Range un stuff (casque, collier, bracelet, bague) dans la collection du héros ; renvoie son libellé, ou null s'il l'avait déjà.
export function grantStuffPiece(id, origin = 'Trouvé'){
    const s = grantStuff(player, id);
    if(!s) return null;
    log(`${getRarityIcon(s.rarity)} ${origin} : ${s.name} (onglet Stuff) !`);
    document.dispatchEvent(new Event('stuff-changed'));
    return s.name;
}

// Récompense de quête : une relique permanente (items.js, `quest: true`), rangée dans le sac et portée si un emplacement est libre.
export function grantQuestRelic(id, origin = 'Récompense de quête'){
    const item = allItems.find(i => i.id === id && i.type === 'artifact');
    if(!item) return null;
    if(!Array.isArray(player.inventory)) player.inventory = [];
    if(player.inventory.some(i => i.id === id)) return null;
    player.inventory.push({ ...item, applied: false });
    log(`${getRarityIcon(item.rarity)} ${origin} : ${item.name} (relique permanente, onglet Stuff) !`);
    applyArtifactEffects(player);
    log(item.description);
    normalizeActiveInventoryIndex();
    updateInventoryTab();
    document.dispatchEvent(new Event('stuff-changed'));
    return item.name;
}

// Récompense de quête : un ultime de légende, pour toutes les classes. Retourne le sort s'il vient d'être débloqué, sinon null (déjà acquis ou inconnu).
export function grantUltimate(id, origin = 'Récompense de quête'){
    if(!unlockUltimate(player, id)) return null;
    const spell = getUltimateById(id);
    log(`✦ ${origin} : ultime « ${spell.name} » débloqué (onglet Sorts, niveau ${spell.minLevel} requis) !`);
    saveUpdate();
    if(typeof document !== 'undefined' && document.getElementById('ultimate-spells-list')) updateUltimatePicker();
    return spell;
}

// tour actuel
export let currentTurn = 'player';
export function setCurrentTurn(value){ currentTurn = value; }   // une liaison importée ne s'assigne pas : les modules extraits passent par ici

// Compagnons actifs transmis par l'exploration (ids comme 'xiao_gui', 'zhi', 'dawa').
export let activeCompanionIds = new Set();
export function setActiveCompanions(ids) { activeCompanionIds = new Set(ids || []); }

// Garde-fou : Xiao Gui ne joue qu'une seule fois par tour du joueur.
export const turnFlags = { foxActed: false, companionsActed: false, pendingOutcome: null, foxPlaying: false };   // état du tour (renard, pouvoirs des compagnons) : objet partagé avec gameTurnFlow.js
export const isFoxPlaying = () => turnFlags.foxPlaying;

// état du combat (objet pour pouvoir modifier la propriété)
export const gameState = { 
    combatState: 'ready', // 'ready' (avant combat), 'active' (en cours), 'finished' (terminé)
    turnClass: null,      // classe choisie pour le tour en combat (null = classe du héros) ; jamais sauvegardée
    forcedClass: null,    // classe imposée par un entraînement (enemy.training), sinon null
    transeApplied: null,  // classes dont l'effet de Xiūxiān a déjà été appliqué ce tour
    charge: newCharge(),  // temps de chargement des classes et de l'ennemi (classCharge.js)
    actionQueue: newActionQueue(),   // actions (sort, compétence, objet, arme) en attente de chargement ; l'ordre n'est jamais montré
    enemyPending: null,   // (ancien) sort de plateau de l'ennemi en attente
    foePool: null,        // qì et PA mutualisés des ennemis (foes.js)
    foes: [],             // ennemis du combat (foes.js) : jusqu'à MAX_ENEMIES ; `enemy` est celui qui est ciblé
    allies: {},           // compagnons de l'équipe de combat : { classId: entité avec PV } (allies.js), reconstruits à chaque combat
    heroKo: false,        // Hou Yi est à terre mais un compagnon tient encore : le combat continue (défaite quand toute l'équipe est à terre)
    allyShield: null,     // compagnon visé par l'action ennemie en cours : il reçoit les dégâts à la place de Hou Yi
    boundaryResume: null, // fin de tour à relancer si l'action de plateau en cours ne le fait pas
    boundaryToken: 0,
    casterOverride: null  // 'player' | 'enemy' : lanceur d'un sort de la file quand ce n'est pas le camp du tour de plateau en cours
};

// ── Classe du tour et Xiūxiān ───────────────────────────────────────────────
// Le joueur choisit une classe par tour (gratuit, avant d'agir) : elle décide des sorts de classe proposés, de l'effet de la Xiūxiān
// et de la possibilité de lancer l'ultime (sorcier uniquement). Voir transe.js.
/** Une jauge de Xiūxiān par classe : la jauge affichée est celle de la classe du tour. */
export function syncGauge(){
    player.turnClassId = getTurnClass();   // les compétences de classe (skills.js) ne jouent que pour cette classe
    switchGauge(player, 'assassin');   // la jauge de Hou Yi ne change plus avec la classe du tour : chaque compagnon a la sienne
}

export function setTurnClass(classId){
    if(gameState.combatState !== 'active' || (currentTurn !== 'player' && !decoupled())) return false;   // actions indépendantes du plateau : on choisit la classe (dont la barre est chargée) même pendant le tour de plateau adverse
    if(!usableClasses(player, enemy?.biome, gameState.forcedClass).includes(classId)) return false;   // classes de combat, ou classe imposée
    gameState.turnClass = classId;
    syncGauge();
    applyTranseClassEffect();
    return true;
}

// Récompense de quête : une nouvelle classe (classRoster.js). Elle rejoint les classes de combat s'il reste de la place (4 au plus).
export function grantClassReward(classId, origin = 'Récompense de quête'){
    const res = grantClass(player, classId);
    if(!res.added) return null;
    const ally = ALLIES[classId];
    log(`✦ ${origin} : ${ally ? ally.name : CLASS_SHORT[classId]} rejoint votre équipe${res.inLoadout ? ' de combat' : ' (l\'équipe de combat est pleine : changez de compagnons dans l\'onglet Compétences)'} !`);
    const armed = ensureAllyWeapon(player, classId);   // chaque personnage a au moins une arme quand il est obtenu
    if(ally && (armed.given || armed.equipped)) log(`${ally.name} reçoit ${(armed.given || armed.equipped).name}.`);
    saveUpdate();
    return classId;
}

// Effet de Xiūxiān de la classe du tour, appliqué une seule fois par tour et par classe.
export function applyTranseClassEffect(){
    if(gameState.combatState !== 'active') return;
    const members = xiuMembers();
    if(player.cheatMaxRage === true && !members.some(m => m.entity === player)) members.push({ entity: player, classId: getTurnClass() });
    gameState.transeApplied = gameState.transeApplied || [];
    members.forEach(({ classId: cls }) => {
        const effect = transeEffectFor(cls);
        if(!cls || !effect.name || gameState.transeApplied.includes(cls)) return;
        gameState.transeApplied.push(cls);
        log(`${effect.name} : ${effect.text}.`);
        if(effect.strikePct && enemy.hp > 1){   // attaque gratuite de l'arme : vraie attaque (animation, critique, blocage), sans PA ; jamais mortelle (le combat se finit par un vrai coup)
            const weapon = player.equippedWeapon;
            if(weapon) strikeWithWeapon(weapon, { free: true, pct: effect.strikePct, nonLethal: true });
            else { const hit = Math.min(enemy.hp - 1, Math.max(1, Math.round((player.attack || 10) * effect.strikePct / 100))); applyDamage(enemy, hit, { damageSource: 'other' }); log(`${effect.name} : ${hit} dégâts à ${enemy.name}.`); }
        }
        if(effect.dotPct && enemy.hp > 1){   // vapeurs de Shennong
            const vapor = Math.min(enemy.hp - 1, Math.max(1, Math.round(enemy.maxHp * effect.dotPct / 100)));
            applyDamage(enemy, vapor, { damageSource: 'other' });
        }
        if(effect.actionPoints){ player.combatPoints = (player.combatPoints || 0) + effect.actionPoints; }
        if(effect.attack || effect.defense){ addStatBuff(player, { attack: effect.attack || 0, defense: effect.defense || 0, turns: 1 }); }
        if(effect.healPct){   // Fuxi : soigne toute l'équipe (Hou Yi et les compagnons debout)
            const heal = Math.max(1, Math.round(player.maxHp * effect.healPct / 100));
            if(!gameState.heroKo){ healEntity(player, heal); flyHeal(true, heal); }
            Object.values(gameState.allies || {}).forEach(a => healAlly(a, Math.max(1, Math.round(a.maxHp * effect.healPct / 100))));
        }
        if(effect.mana){ Object.keys(player.mana).forEach(color => addManaForColor(player, color, effect.mana, { applyGainBonus: false })); }
    });
}

/** Membres de l'équipe en Xiūxiān : [{ entity, classId }] (Hou Yi et chaque compagnon vivant, chacun avec sa propre Xiūxiān). */
export function xiuMembers(){
    const out = [];
    if(Math.floor(player.transe || 0) > 0 && player.transeClass) out.push({ entity: player, classId: player.transeClass });
    Object.values(gameState.allies || {}).forEach(a => { if(!a.ko && Math.floor(a.transe || 0) > 0 && a.transeClass) out.push({ entity: a, classId: a.transeClass }); });
    return out;
}

/** Effet cumulé des Xiūxiān en cours dans l'équipe (objet vide si aucune). */
export function xiuEffect(){
    return mergeTranseEffects(xiuMembers().map(m => m.classId));
}

/** Xiūxiān du compagnon donné en cours ? (Longwang : l'ultime) */
export const allyInXiuxian = classId => { const a = gameState.allies?.[classId]; return !!a && !a.ko && Math.floor(a.transe || 0) > 0; };

// Déclenchement VOLONTAIRE de la Xiūxiān : jauge pleine, en combat, à tout moment (toucher la jauge). Gratuit : ne prend pas le tour.
export function activateXiuxian(classId = 'assassin'){
    if(gameState.combatState !== 'active' || (currentTurn !== 'player' && !decoupled())) return false;   // jauge pleine : à tout moment, même pendant le tour de plateau adverse
    if(tutorialCallbacks.allowXiuxian && !tutorialCallbacks.allowXiuxian()) return false;   // tutoriel : la Xiūxiān n'est acceptée qu'à l'étape prévue
    const member = classId === 'assassin' ? player : gameState.allies?.[classId];
    if(!member || (classId !== 'assassin' && member.ko)){ log('Ce compagnon ne peut pas déclencher sa Xiūxiān.'); return false; }
    const name = classId === 'assassin' ? 'Hou Yi' : member.name;
    if(isInTranse(member)){ log(`La Xiūxiān de ${name} est déjà en cours.`); return false; }
    if(!isRageFull(member)){ log(`La jauge de Xiūxiān de ${name} n'est pas pleine !`); return false; }
    if(!startTranse(member)) return false;
    log(`✦ XIŪXIĀN de ${name} ! ${describeTranse(member.transeClass)}`);
    applyTranseClassEffect();
    updateStats();
    saveUpdate();
    tutorialCallbacks.onXiuxian?.();   // tutoriel scripté : étape suivante
    return true;
}

// Fin de combat : une Xiūxiān encore en cours s'éteint (la jauge est consommée) ; sinon la jauge est conservée telle quelle pour le prochain combat.
export function endXiuxianAtCombatEnd(){
    if(Math.floor(player.transe || 0) > 0) endTranse(player);   // consomme la jauge de la classe de la Xiūxiān
    // Chaque compagnon : sa Xiūxiān en cours s'éteint (jauge consommée) et sa jauge est conservée pour le prochain combat.
    Object.values(gameState.allies || {}).forEach(a => {
        if(Math.floor(a.transe || 0) > 0) endTranse(a);
        player.rages = { ...(player.rages || {}), [a.classId]: Math.max(0, Math.min(100, Math.floor(a.rage || 0))) };
    });
    gameState.transeApplied = null;
}

// ── Potions (potions.js) : à usage unique, 0 PA en combat (payées en or chez le marchand) ──
/** Potion donnée à un compagnon (choisi dans « sur qui ? ») : elle rend une part des PV max du compagnon. */
/** Hors combat (exploration) : une potion pour un compagnon debout et blessé. Ses PV sont mémorisés dans `player.allyHp` (rendus au prochain combat). */
function drinkPotionForAllyAtRest(size, classId){
    const a = ALLIES[classId];
    if(!a || !recruitedAllies(player).includes(classId)) return false;
    const potion = POTIONS[size];
    if(!potion || (player.potions?.[size] || 0) <= 0){ log(`Aucune ${potion ? potion.name.toLowerCase() : 'potion'}.`); return false; }
    const max = allyMaxHp(player, classId), current = allyHpOf(player, classId);
    if(current <= 0){ log(`${a.name} est hors de combat : une potion ne le relève pas.`); return false; }
    if(current >= max){ log(`${a.name} est en pleine forme.`); return false; }
    player.potions[size] -= 1;
    const healed = healAllyAtRest(player, classId, potionHeal({ maxHp: max }, size));
    const live = gameState.allies?.[classId];
    if(live && !live.ko) live.hp = Math.min(live.maxHp, (player.allyHp?.[classId] ?? live.hp));   // l'équipe du dernier combat suit
    log(`${potion.name} : ${a.name} récupère ${healed} PV.`);
    document.dispatchEvent(new Event('potions-changed'));
    document.dispatchEvent(new Event('team-hp-changed'));
    saveUpdate();
    return true;
}
function drinkPotionForAlly(size, classId){
    if(gameState.combatState !== 'active') return drinkPotionForAllyAtRest(size, classId);
    const ally = gameState.allies?.[classId];
    if(!ally) return false;
    if(!decoupled() && currentTurn !== 'player'){ log("Ce n'est pas votre tour."); return false; }
    if(rejectRushedAction()) return false;
    if((player.statusEffects?.sealed || 0) > 0){ log("Vous êtes scellé : impossible d'utiliser un objet."); return false; }
    if(!classCanAct()) return false;
    if(ally.ko){ log(`${ally.name} est hors de combat : une potion ne le relève pas.`); return false; }
    if(ally.hp >= ally.maxHp){ log(`${ally.name} est en pleine forme.`); return false; }
    const potion = POTIONS[size];
    if(!potion || (player.potions?.[size] || 0) <= 0){ log(`Aucune ${potion ? potion.name.toLowerCase() : 'potion'}.`); return false; }
    player.potions[size] -= 1;
    actionGuard.markPlayerAction();
    const effect = () => {
        const healed = healAlly(ally, potionHeal(ally, size));
        log(`${potion.name} : ${ally.name} récupère ${healed} PV.`);
        logActiveAction(`donne une ${potion.name.toLowerCase()} à ${ally.name}`);
        showCombatAnimation({ icon: 'potion', title: potion.name, heal: `+${healed} PV`, target: `→ ${ally.name}`, healTarget: ally.classId }, true);
        document.dispatchEvent(new Event('potions-changed'));
        updateStats();
        endAction();
    };
    if(decoupled()) chooseAction(effect, { info: { name: potion.name, target: ally.name } }); else { spendActionCharge(); effect(); }
    return true;
}

export function drinkPotionAction(size, targetClass = null){
    if(targetClass && targetClass !== 'assassin') return drinkPotionForAlly(size, targetClass);
    const inCombat = gameState.combatState === 'active';
    if(inCombat){
        if(tutorialCallbacks.allowPotion && !tutorialCallbacks.allowPotion()) return false;   // tutoriel : la potion n'est acceptée qu'à l'étape prévue
        if(!decoupled() && currentTurn !== 'player'){ log("Ce n'est pas votre tour."); return false; }
        if(rejectRushedAction()) return false;
        if((player.statusEffects?.sealed || 0) > 0){ log("Vous êtes scellé : impossible d'utiliser un objet."); return false; }
        if(!classCanAct()) return false;   // la classe du tour doit être chargée (barre pleine) pour choisir une action
        if(gameState.heroKo){ log('Hou Yi est à terre : il ne peut pas boire.'); return false; }
    }
    if(inCombat && decoupled()){
        // Actions indépendantes du plateau : la potion est validée et payée au choix, puis son effet part (tout de suite ou depuis la file).
        const free = !!xiuEffect().freePotions;
        const reason = drinkBlockReason(player, size, true, free);
        if(reason){ log(reason); return false; }
        const potion = POTIONS[size];
        player.potions[size] -= 1;
        if(!free) player.combatPoints -= potion.actionPoints;
        actionGuard.markPlayerAction();
        const effect = () => {
            const { ok, healed } = applyQueuedPotion(player, size, gameState.heroKo);
            if(!ok){ log(`Hou Yi est à terre : la ${potion.name.toLowerCase()} est rendue au sac.`); showCombatAnimation({ icon: 'potion', title: 'Potion rendue', plain: true, damage: 'Hou Yi est à terre', target: 'Elle revient au sac' }, true); document.dispatchEvent(new Event('potions-changed')); endAction(); return; }
            flyHeal(true, healed);
            log(`${potion.name} : +${healed} PV.`);
            logActiveAction(`boit une ${potion.name.toLowerCase()}`);
            showCombatAnimation({ icon: 'potion', title: potion.name, heal: `+${healed} PV`, target: '→ Vous' }, true);
            document.dispatchEvent(new Event('potions-changed'));
            endAction();
        };
        chooseAction(effect, { info: { name: potion.name, target: player.name || 'Hou Yi' } });
        return true;
    }
    const heal = potionHeal(player, size);
    const res = drinkPotion(player, size, { inCombat, free: !!xiuEffect().freePotions });
    if(!res.ok){ log(res.message); return false; }
    if(inCombat){ actionGuard.markPlayerAction(); spendActionCharge(); }
    flyHeal(true, res.healed || heal);
    log(res.message);
    if(inCombat){
        logActiveAction(`boit une ${POTIONS[size].name.toLowerCase()}`);
        showCombatAnimation({ icon: 'potion', title: POTIONS[size].name, heal: `+${res.healed} PV`, target: '→ Vous' }, true);
        document.dispatchEvent(new Event('potions-changed'));
        updateStats();
        saveUpdate();
        tutorialCallbacks.onPotionUsed?.();   // tutoriel scripté : étape suivante, avant la fin du tour
        endAction();
    } else {
        updateStats();
        saveUpdate();
        document.dispatchEvent(new Event('potions-changed'));
    }
    return true;
}

// Fin d'un tour du joueur : la liste des classes déjà appliquées repart à zéro.
export function resetTranseTurn(){
    gameState.transeApplied = [];
}

export const combatRewards = {
    xpGained: 0,
    xpApplied: false,
    items: [],
    skills: [],           // compétences apprises pendant ce combat (écran de résultat)
    weapons: [],
    gold: 0,
    levelsGained: 0,      // niveaux gagnés en fin de combat (écran de résultat)
    levelReached: 0
};

const PLAYER_DEATH_DELAY_MS = 900;
const DEFEAT_REVIVE_PCT = 0.5;   // part des PV max rendue au héros qui reprend après une défaite
const LEVEL_UP_MAX_HP_GAIN = 5;
const LEVEL_UP_HEAL_GAIN = 20;
let pendingPlayerDeathTimeout = null;

function resetCombatRewards(){
    combatRewards.xpGained = 0;
    combatRewards.xpApplied = false;
    combatRewards.items = [];
    combatRewards.skills = [];
    combatRewards.weapons = [];
    combatRewards.gold = 0;
    combatRewards.levelsGained = 0;
    combatRewards.levelReached = 0;
}

export function queueCombatXP(xpAmount){
    const safeXP = Math.max(0, Math.floor(xpAmount || 0));
    if(safeXP <= 0) return 0;
    combatRewards.xpGained += safeXP;
    return safeXP;
}

// Récompenses d'un gain de niveau (hors XP) : points d'attribut, PV max et soin. Commun au combat et à l'exploration.
function applyLevelUpRewards(levelUpResult){
    let maxHpGained = 0;
    let hpRecovered = 0;
    if(levelUpResult?.leveledUp) {
        const levelsGained = Math.max(1, levelUpResult.levelsGained || 1);
        player.unspentLevelPoints = Math.max(0, player.unspentLevelPoints || 0) + levelsGained;

        maxHpGained = levelsGained * LEVEL_UP_MAX_HP_GAIN;
        if(maxHpGained > 0) {
            player.maxHp += maxHpGained;
        }
        // croissance innée (attaque après le niveau 18, PV après le niveau 20) : voir progression.js
        const extras = applyGrowth(player);
        applyArtifactEffects(player);   // un niveau de plus peut libérer un emplacement de relique
        maxHpGained += extras.maxHp;
        if(extras.attack > 0) log(`+${extras.attack} attaque (maîtrise du niveau ${player.level}).`);

        const beforeHeal = player.hp;
        const healAmount = levelsGained * LEVEL_UP_HEAL_GAIN;
        if((healAmount > 0 || maxHpGained > 0) && beforeHeal > 0) {   // un Hou Yi à terre n'est pas relevé par un niveau : il lui faut un point de repos ou une résurrection
            // Le gain de HP max est aussi applique aux HP actuels pour eviter une perte relative.
            player.hp = Math.min(player.maxHp, player.hp + healAmount + maxHpGained);
            hpRecovered = Math.max(0, player.hp - beforeHeal);
        }
        // le nouveau niveau déverrouille des pièces : l'onglet Stuff (rendu une seule fois) doit se rafraîchir
        document.dispatchEvent(new Event('stuff-changed'));
    }
    return { maxHpGained, hpRecovered };
}

// XP gagnée hors combat (quêtes, exploration) : même traitement qu'un niveau gagné en combat — points d'attribut,
// PV, sorts/armes débloqués, journal, sauvegarde. Renvoie { leveledUp, newLevel, levelsGained } ; l'appelant affiche la
// notification et ouvre l'écran de choix (`showAttributeMenu`).
export function grantExplorationXP(amount){
    const res = addXP(player, Math.max(0, Math.floor(amount || 0)));
    if(!res.leveledUp) return res;
    const { maxHpGained, hpRecovered } = applyLevelUpRewards(res);
    log(`Niveau ${player.level} atteint ! +${maxHpGained} HP max, +${hpRecovered} HP de recuperation.`);
    if((res.levelsGained || 1) > 1) log(`Vous avez gagné ${res.levelsGained} niveaux d'un coup !`);
    updateAvailableSpells();
    updateAvailableWeapons();
    updateInventoryTab();
    updateLevelHud();
    saveUpdate();
    return res;
}

export function applyCombatXPAtEnd(){
    if(combatRewards.xpApplied) {
        return {
            xpApplied: 0,
            leveledUp: false,
            levelsGained: 0,
            maxHpGained: 0,
            hpRecovered: 0
        };
    }

    const pendingXP = Math.max(0, Math.floor(combatRewards.xpGained || 0));
    combatRewards.xpApplied = true;

    if(pendingXP <= 0) {
        return {
            xpApplied: 0,
            leveledUp: false,
            levelsGained: 0,
            maxHpGained: 0,
            hpRecovered: 0
        };
    }

    const levelUpResult = addXP(player, pendingXP);
    const { maxHpGained, hpRecovered } = applyLevelUpRewards(levelUpResult);
    combatRewards.levelsGained = levelUpResult.leveledUp ? (levelUpResult.levelsGained || 1) : 0;
    combatRewards.levelReached = player.level;

    return {
        xpApplied: pendingXP,
        leveledUp: levelUpResult.leveledUp,
        levelsGained: levelUpResult.levelsGained,
        maxHpGained,
        hpRecovered
    };
}

function hideCombatResultScreen(){
    const screen = document.getElementById('battle-result-screen');
    if(screen){
        screen.classList.remove('active');
    }
}

function showCombatResultScreen(isVictory){
    const screen = document.getElementById('battle-result-screen');
    const title = document.getElementById('battle-result-title');
    const subtitle = document.getElementById('battle-result-subtitle');
    const summary = document.getElementById('battle-result-summary');
    if(!screen || !title || !subtitle || !summary) return;

    title.textContent = isVictory ? 'Victoire' : 'Défaite';
    subtitle.textContent = isVictory ? 'Combat terminé avec succès.' : 'Vous avez été vaincu.';

    const allLoot = [...combatRewards.weapons, ...combatRewards.items];
    const lootLines = allLoot.length > 0
        ? allLoot.map(name => `<li>${name}</li>`).join('')
        : '<li class="battle-result-empty">Aucun butin</li>';

    const gold = combatRewards.gold || 0;
    const levelLine = combatRewards.levelsGained > 0
        ? `<div class="battle-result-levelup">${svgIcon('star')} Niveau ${combatRewards.levelReached} atteint${combatRewards.levelsGained > 1 ? ` (+${combatRewards.levelsGained})` : ''} !</div>`
        : '';

    // Anti try-hard : après trois défaites d'affilée contre le même boss, un conseil pour progresser autrement.
    const tip = !isVictory && enemy?.isBoss
        ? pickBossTip(player.bossLossStreak, { playerLevel: player.level, bossLevel: enemy.level, gold: player.gold, unspentPoints: player.unspentLevelPoints })
        : null;
    // Trois sections nettement séparées (cadre, titre, icône) qui se partagent la hauteur de l'écran.
    const section = (cls, icon, label, body) => `
        <section class="battle-result-section battle-result-sec-${cls}">
            <h3 class="battle-result-section-title">${svgIcon(icon)} <span>${label}</span></h3>
            <div class="battle-result-section-body">${body}</div>
        </section>`;
    const lesson = nextLesson();
    summary.innerHTML = `
        ${tip ? `<p class="battle-result-tip">${svgIcon('scroll')} <strong>Conseil :</strong> ${tip}</p>` : ''}
        ${section('xp', 'star', 'Expérience', `<div class="battle-result-xp">+${combatRewards.xpGained} XP</div>${levelLine}`)}
        ${section('gold', 'coin', 'Zhu', `<div class="battle-result-gold">${gold > 0 ? `+${gold} zhu` : 'Aucun zhu'}</div>`)}
        ${section('items', 'bag', 'Objets', `<ul class="battle-result-loot">${lootLines}</ul>`)}
        ${lesson ? section('zh', 'scroll', 'Un mot de chinois', lessonBodyHtml(lesson)) : ''}
    `;
    if(lesson) bindLessons(summary.querySelector('.battle-result-sec-zh'));

    screen.classList.add('active');
}

// Boucles pixel art plein écran derrière le mot (tools/gen-combat-end.py, planches `combatend_<issue>-seq`) : un feu d'artifice pour la
// victoire, un cœur qui ne bat presque plus pour la défaite. Sans la planche (hors ligne, pas encore chargée), le mot reste sur fond noir.
const COMBAT_END_SEQUENCES = { victory: 'combatend_victory', defeat: 'combatend_defeat' };
export function preloadCombatEndSequences(){
    Object.values(COMBAT_END_SEQUENCES).forEach(id => loadSequence(id).catch(() => null));
}
function playCombatEndLoop(fade, isVictory, reduced){
    loadSequence(COMBAT_END_SEQUENCES[isVictory ? 'victory' : 'defeat']).then(seq => {
        if(!seq || !fade.isConnected) return;
        const canvas = document.createElement('canvas');
        canvas.className = 'combat-end-loop';
        canvas.width = seq.size[0];
        canvas.height = seq.size[1];
        fade.prepend(canvas);
        const ctx = canvas.getContext('2d');
        if(!ctx) return;
        ctx.imageSmoothingEnabled = false;
        const start = performance.now();
        let shown = -1;
        const draw = () => {
            const fi = reduced ? 0 : Math.floor((performance.now() - start) / 1000 * seq.fps) % seq.frames;
            if(fi !== shown){   // ne redessine qu'au changement d'image de la planche (batterie)
                shown = fi;
                const [sx, sy, sw, sh] = sequenceRect(seq, fi);
                ctx.drawImage(seq.img, sx, sy, sw, sh, 0, 0, canvas.width, canvas.height);
            }
            if(!reduced && fade.isConnected) requestAnimationFrame(draw);
        };
        draw();
    }).catch(() => {});
}

// Fin de combat : écran noir avec le mot « Victoire » / « Défaite » (la musique de l'issue démarre avec lui), qui s'efface ensuite
// sur l'écran de résultat. Rappelle `reveal` quand l'écran est plein : c'est là que le résultat se met en place, sous le mot.
export const COMBAT_END_BANNER_MS = 2600;
function playCombatEndBanner(isVictory, reveal){
    document.getElementById('combat-end-fade')?.remove();
    const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    const total = reduced ? 400 : COMBAT_END_BANNER_MS;
    const fade = document.createElement('div');
    fade.id = 'combat-end-fade';
    fade.className = `combat-end-fade ${isVictory ? 'victory' : 'defeat'}`;
    fade.textContent = isVictory ? 'VICTOIRE' : 'DÉFAITE';
    fade.style.pointerEvents = 'none';
    fade.style.animationDuration = `${total}ms`;
    document.body.appendChild(fade);
    playCombatEndLoop(fade, isVictory, reduced);
    setTimeout(reveal, total * 0.7);
    setTimeout(() => fade.remove(), total);
}

// Points d'accroche de la phase d'exploration : onVictory est appelé dès la victoire (avant la
// sauvegarde), onEnd quand l'écran de résultat s'affiche (victoire, défaite ou abandon).
export const combatHooks = { onVictory: null, onEnd: null };
// Menu des compagnons (branché par main.js sur l'exploration) : { getChoices(): { companions, activeId }, setActive(id) }.
export const companionMenuHooks = { getChoices: null, setActive: null };

function finalizeCombatEndUI(isVictory){
    introToken++;
    dismissCombatIntro();
    // Ordre : 1. le mot Victoire / Défaite plein écran (et la musique de l'issue, qui boucle jusqu'au retour à l'exploration),
    // 2. l'écran de résultat, 3. le bouton « Retour à l'exploration » (apparition retardée, style.css body.combat-ended).
    document.body.dataset.combatEnd = isVictory ? 'victory' : 'defeat';
    playCombatEndBanner(isVictory, () => {
        if(gameState.combatState !== 'finished') return;   // un nouveau combat a démarré entre-temps
        revealCombatEndUI(isVictory);
    });
}

function revealCombatEndUI(isVictory){
    showCombatResultScreen(isVictory);
    // Fin de partie : « Retour à l'exploration » est la seule action possible (voir style.css, body.combat-ended).
    document.body.classList.add('combat-ended');

    const statsContainer = document.querySelector('.stats-container');
    if(statsContainer) {
        statsContainer.style.display = 'none';
    }

    const boardEl = document.getElementById('board');
    if(boardEl) {
        boardEl.style.display = 'none';
    }

    const spellsContainer = document.getElementById('spells-container');
    if(spellsContainer) {
        spellsContainer.style.display = 'none';
    }

    const abandonBtn = document.getElementById('abandon-combat-btn');
    if(abandonBtn) {
        abandonBtn.style.display = 'none';
    }

    const newCombatBtn = document.getElementById('new-combat-btn');
    if(newCombatBtn) {
        newCombatBtn.style.display = 'block';
    }

    const tabs = document.querySelector('.tabs');
    if(tabs) {
        tabs.style.display = 'flex';
    }

    if(isVictory) {
        log(`Cliquez sur "Retour à l'exploration" pour continuer.`);
    } else {
        log("Cliquez sur \"Retour à l'exploration\" : vous reprenez vos esprits à l'entrée de la zone.");
        restoreTeamAfterDefeat();
    }
    combatHooks.onEnd?.(isVictory);
}

// Barre de PV d'un combattant : animée par un compteur (_animateHpBar), donc « vide » seulement une fois ce compteur terminé.
function isFighterHpBarEmpty(isPlayer){
    const prefix = isPlayer ? 'player' : 'enemy';
    const bar = document.querySelector(`#${prefix}-stats .hp-bar-container progress`);
    return isHpBarEmpty({
        shownValue: bar ? Number(bar.value) : null,
        animating: Boolean(_activeCounters[`${prefix}-hp-current`])
    });
}

// Attend que la barre de PV du vaincu (l'adversaire en cas de victoire, le joueur en cas de défaite) soit réellement
// arrivée à zéro à l'écran (transition terminée, filet de sécurité de 6 s), puis une courte pause avant l'écran de fin.
// Un abandon (PV > 0) n'attend rien.
function whenLoserHpBarEmpty(isVictory, callback){
    const loser = isVictory ? enemy : player;
    if(!(loser?.hp <= 0)){ callback(); return; }
    updateStats();
    waitUntil(() => isFighterHpBarEmpty(!isVictory), () => setTimeout(callback, HP_BAR_EMPTY_PAUSE_MS * animationFactor()));
}

export function showEndCombatAnimation(isVictory){
    noteCasualOutcome(isVictory);   // mode Casual : série de défaites, équipement plus défensif si le héros perd trop
    whenLoserHpBarEmpty(isVictory, () => {
        if(gameState.combatState !== 'finished') return;   // un nouveau combat a démarré entre-temps
        // Victoire comme défaite : le mot plein écran, puis l'écran de résultat, sans second écran « Cliquez pour continuer ».
        finalizeCombatEndUI(isVictory);
    });
}

// règles de combat
export const combatCost = 5;             // points nécessaires pour une attaque normale
export const skullDamage = 1;           // dégâts infligés par crâne lors d'un match

// ennemi courant (combatPoints pour attaquer)
export let enemy = { name:"Ennemi", hp:50, maxHp:50, attack:10, resistances:{}, combatPoints:0, mana: { red:0, blue:0, green:0, yellow:0, purple:0 }, spells:[], weapon: null, abilities: [], statusEffects: {}, bonusTurn: 0, inventoryItem: null };

// si le joueur meurt, on restaure ses PV et réinitialise le combat ; `keepHp` : phase enchaînée d'un duel, les PV restent ceux du combat précédent
/** Point de repos (pierre de voyage, fontaine, couche d'hôte) : tous les personnages à terre se relèvent en pleine forme. Renvoie les PV rendus aux compagnons relevés. */
export function reviveTeamAtRest(){
    let gained = 0;
    (player.downAllies || []).forEach(id => { if(ALLIES[id]) gained += allyMaxHp(player, id); });
    player.downAllies = [];
    player.allyHp = {};   // point de repos : tous les compagnons repartent en pleine forme
    Object.values(gameState.allies || {}).forEach(a => { if(a){ a.ko = false; a.hp = a.maxHp; } });
    if(typeof document !== 'undefined') document.dispatchEvent(new Event('team-hp-changed'));
    gameState.heroKo = false;
    return gained;
}

/** Combat perdu : tous les personnages (Hou Yi et compagnons, morts compris) se relèvent à 100 % de leurs PV, une fois l'écran de défaite affiché. */
export function restoreTeamAfterDefeat(){
    const lost = defeatGoldLoss(player.level, player.gold, getOption('aiDifficulty'));   // difficile / expert : l'or d'un combat (defeatPenalty.js)
    if(lost > 0){
        player.gold -= lost;
        log(`Tout le monde se relève, en pleine forme. Dans la retraite, vous perdez ${lost} zhu (difficulté ${getOption('aiDifficulty') === 'expert' ? 'Expert' : 'Difficile'}).`);
    } else {
        log("Tout le monde se relève, en pleine forme : la défaite ne coûte rien. Reprenez quand vous voulez.");   // rassurer : aucune pénalité, pas de pression
    }
    player.hp = player.maxHp;
    reviveTeamAtRest();
    Object.values(gameState.allies || {}).forEach(a => { if(a){ a.ko = false; a.hp = a.maxHp; } });
    updateStats();
    saveUpdate();
}

export function restartCombat({ keepHp = true } = {}){
    actionGuard.reset();
    introToken++;
    turnFlags.foxActed = false;
    turnFlags.companionsActed = false;
    turnFlags.pendingOutcome = null;
    turnFlags.foxPlaying = false;
    dismissCombatIntro();
    if(pendingPlayerDeathTimeout) {
        clearTimeout(pendingPlayerDeathTimeout);
        pendingPlayerDeathTimeout = null;
    }

    // Les PV ne reviennent plus tout seuls : le héros entre dans le combat avec les PV qu'il avait en sortant du précédent (potions : potions.js).
    // Un héros tombé au combat précédent est relevé à la moitié de ses PV max. `keepHp: false` : réinitialisation complète (tests, outils).
    // Un personnage tombé au combat précédent reste à terre (Hou Yi : 0 PV ; un compagnon : `downAllies`) jusqu'à un point de repos ou un objet de résurrection.
    // Seule une défaite (toute l'équipe à terre) relève tout le monde : Hou Yi à la moitié de ses PV, les compagnons en pleine forme.
    if(!keepHp) player.allyHp = {};
    const roster = teamAllies(player);
    let downIds = keepHp ? (Array.isArray(player.downAllies) ? player.downAllies : []).filter(id => roster.includes(id)) : [];
    const heroDead = keepHp && player.hp <= 0;
    const wholeTeamDown = heroDead && downIds.length >= roster.length;
    if(wholeTeamDown) downIds = [];
    const heroDown = heroDead && !wholeTeamDown;
    player.downAllies = downIds;
    player.hp = !keepHp ? player.maxHp : (heroDown ? 0 : (player.hp <= 0 ? Math.max(1, Math.ceil(player.maxHp * DEFEAT_REVIVE_PCT)) : Math.max(1, Math.min(player.hp, player.maxHp))));
    player.combatPoints = 0;
    player.bonusTurn = 0;
    // La jauge de Xiūxiān est conservée d'un combat à l'autre ; seul son état actif (3 tours) ne l'est pas. Les points de Bataille la remontent au moins à leur niveau.
    player.transe = 0; player.transeClass = null;
    gameState.turnClass = null;   // la classe du tour revient à celle du héros
    dropGuard(player);   // la garde ne se garde pas d'un combat à l'autre
    gameState.foes = [];   // groupe d'ennemis reconstruit par newEnemy (foes.js)
    gameState.charge = newCharge();   // les barres sont initialisées plus bas (initCharge), une fois l'ennemi en place
    gameState.actionQueue = newActionQueue(); gameState.runningAction = null; gameState.enemyPending = null;
    gameState.allies = buildTeam(player); gameState.allyShield = null; gameState.threat = {}; gameState.targetHistory = []; gameState.heroKo = heroDown;   // équipe de combat : pleine forme, sauf les personnages restés à terre
    downIds.forEach(id => { const a = gameState.allies[id]; if(a){ a.ko = true; a.hp = 0; } });
    prepareAllyPortraits();               // dessins des compagnons puis barres de vie
    gameState.playedClasses = new Set();
    gameState.lastStrikeClass = null;   // bonus d'alternance (synergy.js) : classe du dernier coup porté   // classes jouées ce combat (PA de classe)
    gameState.forcedClass = enemy?.training || null;   // entraînement : une seule classe, imposée par le maître
    if(gameState.forcedClass) log(`Entraînement : ce combat se mène avec ${ALLIES[gameState.forcedClass] ? ALLIES[gameState.forcedClass].name : 'Hou Yi'} seul.`);
    gameState.transeApplied = null;
    gameState.doubleCastUsed = false;
    syncGauge();   // une jauge par classe : on affiche celle de la classe du tour
    player.rage = Math.max(Math.floor(player.rage || 0), startingRage(player));
    resetUltimateMana(player);
    enemy.hp = enemy.maxHp;
    enemy.combatPoints = 0;
    enemy.bonusTurn = 0;
    // Réinitialiser le qì à 0
    player.mana = { ...EMPTY_MANA_POOL };
    enemy.mana = { ...EMPTY_MANA_POOL };
    initCharge(gameState.charge, player, normalizeRoster(player).loadout, enemy, chargeFactor());   // barres vides au départ (sauf bonus de chargement initial)
    // Réinitialiser les bonus temporaires
    if(player.tempAttack) {
        player.attack -= player.tempAttack;
        player.tempAttack = 0;
    }
    if(player.tempDefense) {
        player.defense -= player.tempDefense;
        player.tempDefense = 0;
    }
    const wornShield = player.equipment?.leftHand;
    player.shieldAbsorbLeft = wornShield?.type === 'shield' ? (wornShield.absorbDamage || 0) : 0;
    player.hasRevive = false;
    player.revivePercent = 0;
    player.itemBuffs = {};
    player.regenEffect = null;
    player.lifesteal = 0;
    player.manaMultiplier = null;
    player.damageReduction = 0;
    player.tempCritChance = 0;
    clearStatBuffs(player);
    clearStatBuffs(enemy);
    if(player.statusEffects){ clearEnvironmentStatuses(player); delete player.statusEffects.poisoned; delete player.statusEffects.poisonDamage; delete player.statusEffects.controlResist; }   // le poison et la résistance aux contrôles ne survivent pas au combat
    // Réinitialiser le statut du jeu
    setGameStarted(false);
    // Appliquer les aptitudes de début de combat
    applyStartingAbilities();
    
    log(keepHp ? `Le duel se poursuit sans répit : vous gardez vos ${player.hp}/${player.maxHp} PV.` : "Combat réinitialisé, vous êtes en pleine santé.");
    updateStats();
    saveUpdate();
}

// Gérer la mort du joueur
/** Toute l'équipe est à terre : Hou Yi à 0 PV et plus aucun compagnon debout (la défaite). Tant qu'un compagnon tient, le combat continue. */
export function partyWiped(){
    return (player.hp || 0) <= 0 && !livingAllies(gameState.allies).length;
}

/** Soin, ranimation ou bonus d'un objet sur un membre de l'équipe (`classId` : le Chasseur est Hou Yi). Renvoie { ok, message }. */
export function applyAllyItemEffect(effect, classId){
    const isHero = classId === 'assassin';
    const ally = isHero ? null : gameState.allies?.[classId];
    if(!isHero && !ally) return { ok: false, message: 'Choisissez un équipier.' };
    const name = isHero ? 'Hou Yi' : ally.name;
    const down = isHero ? gameState.heroKo : ally.ko;
    if(effect.revive){
        if(!down) return { ok: false, message: `${name} est encore debout.` };
        if(isHero){ gameState.heroKo = false; player.hp = Math.max(1, Math.round(player.maxHp * effect.revive.pct)); log(`${name} se relève avec ${player.hp} PV !`); }
        else { reviveAlly(ally, effect.revive.pct); log(`${name} se relève avec ${ally.hp} PV !`); }
        updateStats();
        return { ok: true, message: `${name} est ranimé. ` };
    }
    if(down) return { ok: false, message: `${name} est hors de combat : il faut d'abord le ranimer.` };
    let message = '';
    if(effect.allyHeal){
        const target = isHero ? player : ally;
        const amount = Math.round(target.maxHp * effect.allyHeal.pct);
        if(target.hp >= target.maxHp) return { ok: false, message: `${name} est en pleine forme.` };
        const healed = isHero ? healEntity(player, amount).healed : healAlly(ally, amount);
        log(`${name} récupère ${healed} PV.`);
        message += `${name} récupère ${healed} PV. `;
    }
    if(effect.allyBuff){
        const { key, turns } = effect.allyBuff;
        const target = isHero ? player : ally;
        if(inflictBuff(target, key, turns)){ log(`${name} : ${ALTERATION_LABELS[key].name} pendant ${turns} tours.`); message += `${name} : ${ALTERATION_LABELS[key].name} pendant ${turns} tours. `; }
    }
    updateStats();
    return { ok: true, message };
}

export function handlePlayerDeath(){
    if(gameState.combatState === 'finished') {
        return;
    }

    // Vérifier si le joueur a un effet de résurrection
    if(player.hasRevive && player.revivePercent > 0) {
        const reviveHp = Math.floor(player.maxHp * player.revivePercent);
        player.hp = reviveHp;
        player.hasRevive = false;
        player.revivePercent = 0;
        log(`Vous êtes ressuscité avec ${reviveHp} HP !`);
        updateStats();
        saveUpdate();
        return;
    }

    // Des compagnons tiennent encore debout : Hou Yi est à terre, mais le combat continue.
    if(livingAllies(gameState.allies).length){
        if(!gameState.heroKo){
            gameState.heroKo = true;
            player.hp = 0;
            log('Hou Yi est à terre ! Ses compagnons continuent le combat.');
            if(gameState.turnClass === 'assassin') gameState.turnClass = null;
            updateStats();
        }
        return;
    }
    saveCombatRecord(finishCombatRecord('defeat'));   // mesure d'équilibrage : les défaites comptent autant que les victoires
    endXiuxianAtCombatEnd();
    
    const xpResult = applyCombatXPAtEnd();
    if(xpResult.xpApplied > 0) {
        log(`${xpResult.xpApplied} XP appliquee(s) a la fin du combat.`);
        if(xpResult.leveledUp) {
            log(`Niveau ${player.level} atteint en fin de combat.`);
            if(xpResult.maxHpGained > 0) {
                log(`+${xpResult.maxHpGained} HP max, +${xpResult.hpRecovered} HP recuperes.`);
            }
            if(xpResult.levelsGained > 1) {
                log(`Vous avez gagne ${xpResult.levelsGained} niveaux d'un coup !`);
            }
            updateAvailableSpells();
            updateAvailableWeapons();
            updateInventoryTab();
            showAttributeMenu();
        }
    }
    log("Vous êtes mort ! Le combat est terminé.");
    if(enemy?.isBoss) player.bossLossStreak = recordBossLoss(player.bossLossStreak, enemy.mapEnemyId || enemy.name);
    playSfx('defeat');
    
    // Marquer le combat comme terminé
    gameState.combatState = 'finished';
    updateStats();
    saveUpdate();

    // Laisse le coup fatal visible avant l'écran de défaite.
    pendingPlayerDeathTimeout = setTimeout(() => {
        pendingPlayerDeathTimeout = null;
        showEndCombatAnimation(false);
    }, PLAYER_DEATH_DELAY_MS);
}

const syncCombatRecordPause = () => { if(document.hidden || document.documentElement.classList.contains('focus-paused')) pauseCombatRecord(); else resumeCombatRecord(); };
document.addEventListener('visibilitychange', syncCombatRecordPause);
document.addEventListener('focuspausechange', syncCombatRecordPause);   // page masquée : le chrono du combat s'arrête

// démarre un nouveau combat
export function startNewCombat(selectedEnemy = null){
    runCasualAutopilot();   // mode Casual : équipement choisi par le jeu avant le combat
    playSfx('uiClick');
    document.body.classList.remove('combat-ended');
    delete document.body.dataset.combatEnd;
    preloadCombatEndSequences();   // les boucles de fin de combat sont prêtes avant la fin du combat
    gameState.combatState = 'active';
    beginCombatRecord({ enemyLevel: selectedEnemy?.level || 0, playerLevel: player.level || 0, boss: Boolean(selectedEnemy?.isBoss), enemyMaxHp: selectedEnemy?.maxHp || 0 });
    resetSpellCooldowns();
    setBoardSize((selectedEnemy?.isBoss && !selectedEnemy.isTutorialEnemy) ? BOSS_BOARD_SIZE : BASE_BOARD_SIZE);   // plateau 10×10 contre un boss, 8×8 sinon (et pour le duel-tutoriel, dont le plateau figé est en 8×8)
    window.dispatchEvent(new CustomEvent('houyi:combat-start', { detail: { boss: Boolean(selectedEnemy?.isBoss) } }));   // le jingle de boss a déjà joué avec l'annonce du combat
    ensureCombatUsableActiveItem();
    resetCombatRewards();
    hideCombatResultScreen();
    // Cacher le bouton "Nouveau Combat"
    const newCombatBtn = document.getElementById('new-combat-btn');
    if(newCombatBtn) {
        newCombatBtn.style.display = 'none';
    }
    // Afficher le bouton "Abandonner"
    const abandonBtn = document.getElementById('abandon-combat-btn');
    if(abandonBtn) {
        abandonBtn.style.display = 'inline-block';
    }
    // Cacher les onglets pendant le combat
    const tabs = document.querySelector('.tabs');
    if(tabs) {
        tabs.style.display = 'none';
    }
    // Préparer le combat (les PV sont conservés)
    restartCombat({ keepHp: true });   // PV conservés d'un combat à l'autre
    newEnemy(selectedEnemy);
}

// Abandonner le combat en cours
export function abandonCombat(){
    if(gameState.combatState === 'active') saveCombatRecord(finishCombatRecord('abandon'));   // gardé à part (exclu des mesures)
    else abandonCombatRecord();
    if(gameState.combatState !== 'active') {
        return;
    }
    
    const xpResult = applyCombatXPAtEnd();
    if(xpResult.xpApplied > 0) {
        log(`${xpResult.xpApplied} XP appliquee(s) a la fin du combat.`);
        if(xpResult.leveledUp) {
            log(`Niveau ${player.level} atteint en fin de combat.`);
            if(xpResult.maxHpGained > 0) {
                log(`+${xpResult.maxHpGained} HP max, +${xpResult.hpRecovered} HP recuperes.`);
            }
            if(xpResult.levelsGained > 1) {
                log(`Vous avez gagne ${xpResult.levelsGained} niveaux d'un coup !`);
            }
            updateAvailableSpells();
            updateAvailableWeapons();
            updateInventoryTab();
            showAttributeMenu();
        }
    }
    saveUpdate();

    log("Vous avez abandonné le combat...");
    playSfx('defeat');
    
    // Marquer le combat comme terminé
    gameState.combatState = 'finished';
    showEndCombatAnimation(false);
}


// bibliothèque des aptitudes
export const allAbilities = [
    {id:"fireAffinity", name:"Affinité de Feu", description:"Commence le combat avec 10 qì rouge", startMana:{red:10}},
    {id:"iceAffinity", name:"Affinité de Glace", description:"Commence le combat avec 10 qì bleu", startMana:{blue:10}},
    {id:"natureAffinity", name:"Affinité de Nature", description:"Commence le combat avec 10 qì vert", startMana:{green:10}},
    {id:"stormAffinity", name:"Affinité de Foudre", description:"Commence le combat avec 10 qì jaune", startMana:{yellow:10}},
    {id:"shadowAffinity", name:"Affinité d'Ombre", description:"Commence le combat avec 10 qì violet", startMana:{purple:10}},
    {id:"elementalist", name:"Maître des Cinq Éléments", description:"Commence le combat avec 5 qì de chaque couleur", startMana:{red:5, blue:5, green:5, yellow:5, purple:5}},
    {id:"fireMastery", name:"Maîtrise du Feu", description:"+2 qì rouge par match (5 au lieu de 3)"},
    {id:"iceMastery", name:"Maîtrise de la Glace", description:"+2 qì bleu par match (5 au lieu de 3)"},
    {id:"natureMastery", name:"Maîtrise de la Nature", description:"+2 qì vert par match (5 au lieu de 3)"},
    {id:"stormMastery", name:"Maîtrise de la Foudre", description:"+2 qì jaune par match (5 au lieu de 3)"},
    {id:"shadowMastery", name:"Maîtrise de l'Ombre", description:"+2 qì violet par match (5 au lieu de 3)"}
];

// bibliothèque des sorts (source: spells.json via spells.js)
export const allSpells = spellsCatalog;

// Fonction de chargement de la sauvegarde
export function loadGameData() {
    const savedPlayer = localStorage.getItem('player');
    if (savedPlayer) {
        try {
            const loaded = JSON.parse(savedPlayer);
            // Fusionner les données sauvegardées avec les valeurs par défaut
            player.name = loaded.name ?? player.name;
            player.hp = loaded.hp ?? player.hp;
            player.maxHp = loaded.maxHp ?? player.maxHp;
            player.mana = { ...player.mana, ...(loaded.mana || {}) };
            player.maxMana = loaded.maxMana ?? player.maxMana;
            player.attack = loaded.attack ?? player.attack;
            player.level = loaded.level ?? player.level;
            player.xp = loaded.xp ?? player.xp;
            player.xpToNextLevel = loaded.xpToNextLevel ?? player.xpToNextLevel;
            player.attributes = { ...player.attributes, ...(loaded.attributes || {}) };
            player.spells = loaded.spells ?? player.spells;
            player.activeSpells = loaded.activeSpells ?? player.activeSpells;
            player.archivedSpells = Array.isArray(loaded.archivedSpells) ? loaded.archivedSpells.filter(id => typeof id === 'string') : [];
            player.equippedUltimate = loaded.equippedUltimate ?? player.equippedUltimate;
            player.unlockedUltimates = normalizeUnlockedUltimates(loaded.unlockedUltimates);
            player.skills = loaded.skills;
            normalizeSkills(player);
            player.classes = loaded.classes;
            normalizeRoster(player);
            player.potions = loaded.potions;
            normalizePotions(player);
            // Une jauge de Xiūxiān par classe, conservée d'un combat à l'autre (transe.js). Ancienne sauvegarde : l'unique jauge revient à la classe du héros.
            player.rages = (loaded.rages && typeof loaded.rages === 'object') ? loaded.rages : (loaded.rage ? { [loaded.class || 'assassin']: loaded.rage } : {});
            player.gaugeClass = null;
            switchGauge(player, loaded.class || 'assassin');
            // Ancienne Sphère de Flammes du sorcier : elle partageait l'id « fireball » avec le Souffle du Dragon de Feu.
            (player.activeSpells || []).forEach(sp => { if(sp?.id === 'fireball' && sp.class === 'sorcerer') sp.id = 'flameSphere'; });
            player.availableSpells = loaded.availableSpells ?? player.availableSpells;
            // Armes : toujours les fiches du catalogue actuel (les anciens ids de sabres, haches… sont convertis en arcs ; les inconnues sont retirées).
            const catalogWeapon = w => (w?.id ? getWeaponById(w.id) : null);
            player.weapons = (loaded.weapons ?? []).map(catalogWeapon).filter((w, i, arr) => w && arr.findIndex(x => x?.id === w.id) === i);
            player.equippedWeapon = catalogWeapon(loaded.equippedWeapon);
            player.availableWeapons = loaded.availableWeapons ?? player.availableWeapons;
            player.combatPoints = loaded.combatPoints ?? player.combatPoints;
            player.bonusTurn = normalizeBonusTurnValue(loaded.bonusTurn ?? player.bonusTurn);
            player.abilities = loaded.abilities ?? player.abilities;
            player.class = loaded.class ?? player.class;
            player.playStyle = null;   // le choix du style de jeu a été retiré : les anciennes sauvegardes repartent sans style
            player.statusEffects = loaded.statusEffects ?? player.statusEffects;
            player.defense = loaded.defense ?? player.defense;
            player.inventory = loaded.inventory ?? player.inventory;
            player.equipment = { rightHand: null, leftHand: null, item: null, ...(loaded.equipment || {}) };
            player.equipment.rightHand = player.equippedWeapon;
            player.allySpells = loaded.allySpells && typeof loaded.allySpells === 'object' ? Object.fromEntries(Object.entries(loaded.allySpells).filter(([, ids]) => Array.isArray(ids)).map(([id, ids]) => [id, ids.filter(x => typeof x === 'string')])) : {};   // sorts choisis pour chaque compagnon (allySpells.js)
            player.downAllies = Array.isArray(loaded.downAllies) ? loaded.downAllies.filter(x => typeof x === 'string') : [];   // compagnons restés à terre
            player.allyHp = loaded.allyHp && typeof loaded.allyHp === 'object' ? Object.fromEntries(Object.entries(loaded.allyHp).filter(([, v]) => Number.isFinite(v))) : {};   // PV des compagnons entre deux combats
            player.allyWeapons = loaded.allyWeapons && typeof loaded.allyWeapons === 'object' ? { ...loaded.allyWeapons } : {};   // armes portées par les compagnons
            ensureAllyWeapons(player);   // un compagnon déjà recruté sans arme en reçoit une
            player.stuffOwned = loaded.stuffOwned ?? [];
            player.stuff = loaded.stuff ?? player.stuff;
            migrateShadowCollar(player);   // avant normalizeStuff, qui oublie les ids inconnus
            normalizeStuff(player);
            if(player.equipment.leftHand && player.equipment.leftHand.type !== 'shield') player.equipment.leftHand = catalogWeapon(player.equipment.leftHand);
            player.activeInventoryIndex = loaded.activeInventoryIndex ?? player.activeInventoryIndex;
            player.activeInventoryIndex2 = loaded.activeInventoryIndex2 ?? null;
            player.tempAttack = loaded.tempAttack ?? player.tempAttack;
            player.tempDefense = loaded.tempDefense ?? player.tempDefense;
            player.hasRevive = loaded.hasRevive ?? player.hasRevive;
            player.revivePercent = loaded.revivePercent ?? player.revivePercent;
            player.unspentLevelPoints = loaded.unspentLevelPoints ?? player.unspentLevelPoints;
            player.gold = loaded.gold ?? player.gold;
            normalizeXP(player);   // recale l'XP sur la courbe actuelle sans changer le niveau
            player.growthLevel = Number.isInteger(loaded.growthLevel) ? loaded.growthLevel : undefined;
            applyGrowth(player);   // rattrapage unique de la croissance innée (niveaux > 18)
            player.mount = loaded.mount === 'horse' ? 'horse' : null;
            player.torch = loaded.torch === true;
            player.compass = loaded.compass === true;
            player.merchantSold = loaded.merchantSold && typeof loaded.merchantSold === 'object' ? loaded.merchantSold : {};
            player.sellTags = Array.isArray(loaded.sellTags) ? loaded.sellTags.filter(t => typeof t === 'string') : [];
            player.bossLossStreak = loaded.bossLossStreak && loaded.bossLossStreak.id ? loaded.bossLossStreak : null;
            player.defeatedBossTiers = Array.isArray(loaded.defeatedBossTiers)
                ? loaded.defeatedBossTiers
                    .map(tier => Math.max(5, Math.floor(Number(tier) || 0)))
                    .filter((tier, idx, arr) => tier > 0 && arr.indexOf(tier) === idx)
                    .sort((a, b) => a - b)
                : [];
            player.pendingBoss = loaded.pendingBoss && loaded.pendingBoss.enemy
                ? loaded.pendingBoss
                : null;
            player.worldMap = {
                currentZoneId: loaded.worldMap?.currentZoneId ?? null,
                visitedZoneIds: Array.isArray(loaded.worldMap?.visitedZoneIds) ? loaded.worldMap.visitedZoneIds : []
            };
            player.exploration = loaded.exploration && typeof loaded.exploration === 'object'
                ? loaded.exploration
                : null;
            clampManaToCaps(player);
            console.log('Données du joueur chargées depuis le localStorage');
            if (player.class) {
                console.log(`Classe chargée: ${player.class}`);
            }
        } catch (e) {
            console.error('Erreur lors du chargement de la sauvegarde:', e);
        }
    }
    // Initialiser l'XP si nécessaire (pour les sauvegardes anciennes)
    initializeXP(player);
}

export function normalizeActiveInventoryIndex() {
    if(!Array.isArray(player.inventory) || player.inventory.length === 0) {
        player.activeInventoryIndex = null;
        player.activeInventoryIndex2 = null;
        return;
    }

    if(!Number.isInteger(player.activeInventoryIndex) || player.activeInventoryIndex < 0 || player.activeInventoryIndex >= player.inventory.length) {
        player.activeInventoryIndex = 0;
    }
    if(player.inventory[player.activeInventoryIndex]?.type === 'shield') {
        const usable = player.inventory.findIndex(item => item?.type !== 'shield');
        player.activeInventoryIndex = usable >= 0 ? usable : null;
    }
    // Objet n°2 : un objet d'usage du sac, différent du n°1 (sinon l'emplacement se vide)
    const second = player.activeInventoryIndex2;
    const item2 = Number.isInteger(second) ? player.inventory[second] : null;
    if(!item2 || second === player.activeInventoryIndex || item2.type === 'shield' || item2.type === 'artifact' || item2.id === player.inventory[player.activeInventoryIndex]?.id) {
        player.activeInventoryIndex2 = null;
    }
}

export function getSecondActiveInventoryItem() {
    normalizeActiveInventoryIndex();
    return Number.isInteger(player.activeInventoryIndex2) ? player.inventory[player.activeInventoryIndex2] || null : null;
}

export function getActiveInventoryItem() {
    normalizeActiveInventoryIndex();
    if(player.activeInventoryIndex === null) return null;
    return player.inventory[player.activeInventoryIndex] || null;
}

function ensureCombatUsableActiveItem() {
    normalizeActiveInventoryIndex();
    if(!Array.isArray(player.inventory) || player.inventory.length === 0) return;

    const activeItem = getActiveInventoryItem();
    if(activeItem?.type === 'reusable' && player.level >= (activeItem.minLevel || 1)) return;

    const consumableIndex = player.inventory.findIndex(item => (item?.type === 'consumable' || item?.type === 'reusable') && player.level >= (item.minLevel || 1));
    if(consumableIndex >= 0) {
        player.activeInventoryIndex = consumableIndex;
        const combatItem = player.inventory[consumableIndex];
        if(combatItem?.name) {
            log(`Objet actif pour le combat : ${combatItem.name}.`);
        }
    }
}

// Chargement de la sauvegarde au démarrage
loadGameData();
// Appliquer les effets des artefacts
normalizeRelics(player);   // sauvegarde ancienne : doublons et reliques au-delà des emplacements du niveau retirés
applyArtifactEffects(player);
repairMaxMana(player, BASE_MANA_CAP);   // la réserve de base se déduit des reliques portées, jamais d'une valeur sauvegardée dérivée
normalizeActiveInventoryIndex();
clampManaToCaps(player);

// interface minimale



// -------------------------------------
// Anti-bourrinage : arme / objet / sort refusés pendant la résolution du plateau, juste après une action plateau,
// ou dans le court délai qui suit une autre action du joueur (voir actionGuard.js).
export function isPlayerActionBlocked(){
    // Actions indépendantes du plateau : disponibles à tout moment (même pendant le tour adverse ou la résolution du plateau), seul le délai anti-martelage compte.
    if(decoupled()) return turnFlags.foxPlaying || actionGuard.cooldownActive();
    return currentTurn !== 'player' || turnFlags.foxPlaying || isBoardResolving() || actionGuard.blockReason() !== null;
}

/** Fin d'une action : si elle est indépendante du plateau elle ne prend pas le tour (le plateau continue), sinon (tutoriel, duel) elle le termine comme avant. */
export function endAction(){
    if(!decoupled()){ finishPlayerTurn(); return; }
    updateStats();
    saveUpdate();
    if(gameState.combatState !== 'active') return;
    if(enemy.hp <= 0){ handleEnemyDefeated(); return; }
    if(partyWiped()) handlePlayerDeath();
}

// Dès que le joueur ne joue plus (tour adverse, écran de début de combat), TOUS ses boutons sont désactivés :
// armes, objets, sorts (colonne #player-spells grisée ; l'appui long / survol des infobulles reste possible) et abandon ; l'actionGuard refuse aussi
// tout clic. Réactivés dès que le tour revient au joueur. Appelé à chaque updateStats().
export function syncPlayerControlsLock(){
    const locked = gameState.combatState === 'active' && !decoupled() && (currentTurn !== 'player' || turnFlags.foxPlaying);   // actions indépendantes du plateau : jamais verrouillées par le tour
    actionGuard.setTurnLocked(locked);
    if(typeof document === 'undefined') return locked;
    const column = document.getElementById('player-spells');
    if(column){
        column.classList.toggle('turn-locked', locked);
        column.setAttribute('aria-disabled', String(locked));
        column.removeAttribute('inert');   // la colonne reste interactive : appui long / survol des sorts à tout moment
    }
    const abandonBtn = document.getElementById('abandon-combat-btn');
    if(abandonBtn) abandonBtn.disabled = locked;
    return locked;
}

// Renvoie true (et ignore silencieusement le clic) si l'action doit être refusée.
export function rejectRushedAction(){
    if(!isPlayerActionBlocked()) return false;
    return true;
}

// -------------------------------------
// Combat avec arme
export function useWeapon(hand = 'right'){
    if(gameState.combatState !== 'active'){ log("Aucun combat en cours."); return; }
    if(!decoupled() && currentTurn !== 'player'){ log("Seul le joueur actif peut utiliser une attaque."); return; }
    if(rejectRushedAction()) return;
    const cls = getTurnClass();
    const ally = cls !== 'assassin' ? gameState.allies?.[cls] : null;   // le personnage choisi manie SON arme : Hou Yi son arc, un compagnon son arme de type
    if(cls !== 'assassin' && !ally){ log("L'arme est celle de Hou Yi : choisissez-le dans la barre d'action."); return; }
    if(tutorialCallbacks.allowWeapon && !tutorialCallbacks.allowWeapon()) return;   // tutoriel : l'arme n'est acceptée qu'à l'étape prévue
    if(!classCanAct()) return;   // la classe du tour doit être chargée (barre pleine) pour choisir une action
    if(ally ? ally.ko : gameState.heroKo){ log(`${ally ? ally.name : 'Hou Yi'} est à terre : il ne peut plus manier son arme.`); return; }
    const weapon = ally ? allyEquippedWeapon(player, cls) : hand === 'left' ? getLeftHandWeapon() : player.equippedWeapon;
    if(!weapon){ log("Aucune arme équipée !"); return; }
    if((player.statusEffects?.sealed || 0) > 0){ log("Vous êtes scellé : impossible d'utiliser une arme."); return; }
    if(player.combatPoints < weapon.actionPoints){ 
        log(`Il faut ${weapon.actionPoints} points d'action pour utiliser ${weapon.name}.`); 
        return; 
    }
    if(partyWiped()){ handlePlayerDeath(); return; }
    if(player.level < weapon.minLevel){ 
        log(`Nécessite niveau ${weapon.minLevel} pour utiliser ${weapon.name}`); 
        return; 
    }
    
    if(targetGate(isAreaWeapon(weapon), () => useWeapon(hand))) return;   // plusieurs ennemis : on touche l'ennemi visé après avoir choisi l'attaque (foes.js)
    actionGuard.markPlayerAction();
    player.combatPoints -= weapon.actionPoints;   // payé au choix
    logActiveAction(`${ally ? `(${ally.name}) ` : ''}utilise l'arme ${weapon.name} (cout ${weapon.actionPoints} PA)`);
    const effect = () => {
        strikeWithWeapon(weapon, { ally });
        tutorialCallbacks.onWeaponUsed?.();
        endAction();
    };
    if(chooseAction(effect, { info: { name: weapon.name, damage: weapon.damage, area: isAreaWeapon(weapon) } })) return;   // classe consommée ; l'effet part tout de suite ou entre dans la file commune
    effect();
}

// -------------------------------------
// Garde : au lieu d'un coup de plateau, le héros lève sa garde ; le prochain coup reçu est paré en totalité (guardCombo.js, resolveStrike). Le tour passe à l'ennemi.
/** La garde peut-elle être levée maintenant ? Tour de plateau du joueur, plateau au repos, combat non scripté, garde pas déjà levée. */
export function canRaiseGuard(){
    return gameState.combatState === 'active' && !enemy?.isTutorialEnemy && !enemy?.duel && currentTurn === 'player' && !turnFlags.foxPlaying
        && !isBoardResolving() && actionGuard.blockReason() === null && !isGuarding(player) && !partyWiped();
}
export function raisePlayerGuard(){
    if(!canRaiseGuard()) return false;
    closeActionMenu();
    raiseGuard(player);
    actionGuard.markPlayerAction();
    playSfx('parryQi');
    log(`${player.name || 'Hou Yi'} lève sa garde : le prochain coup sera paré en totalité.`);
    finishPlayerTurn();   // pas de coup de plateau : le tour passe à l'ennemi
    return true;
}

// -------------------------------------
// Coup combiné : deux personnages à barre pleine frappent ensemble (150 % des dégâts habituels de leur arme) et vident leur barre.
const memberWeapon = id => (id === 'assassin' ? player.equippedWeapon : allyEquippedWeapon(player, id)) || null;
/** Personnages armés, vivants, à barre pleine : [{ id, damage }]. */
export function comboReadyMembers(){
    if(gameState.combatState !== 'active' || !decoupled() || (player.statusEffects?.sealed || 0) > 0) return [];
    return usableNow().filter(id => isClassReady(gameState.charge, id)).map(id => ({ id, damage: memberWeapon(id)?.damage || 0 }));
}
export const comboAvailable = () => comboPair(comboReadyMembers()).length > 0;
export function useComboAttack(){
    if(gameState.combatState !== 'active' || !decoupled()) return false;
    if(rejectRushedAction()) return false;
    const pair = comboPair(comboReadyMembers());
    if(!pair.length){ log("Coup combiné : il faut deux personnages armés dont la barre d'action est pleine."); return false; }
    if(partyWiped()){ handlePlayerDeath(); return false; }
    if(targetGate(false, () => useComboAttack())) return false;
    actionGuard.markPlayerAction();
    const members = pair.map(m => ({ id: m.id, weapon: memberWeapon(m.id), ally: m.id === 'assassin' ? null : gameState.allies?.[m.id] }));
    const names = members.map(m => m.ally?.name || player.name || 'Hou Yi');
    logActiveAction(`lance un coup combiné avec ${names[1]} (${COMBO_PCT} % des dégâts, barres vidées)`);
    chooseComboAction(members.map(m => m.id), () => {
        playSfx('spellCast', { isPlayer: true });
        log(`Coup combiné de ${names.join(' et ')} !`);
        // Les deux coups sont résolus ensemble puis montrés dans UNE scène : les deux personnages côte à côte frappent l'ennemi.
        const hits = members.map(m => (gameState.combatState === 'active' && enemy.hp > 0 ? strikeWithWeapon(m.weapon, { ally: m.ally, pct: COMBO_PCT, silent: true }) : null));
        const done = hits.filter(Boolean);
        if(done.length) showComboAnimation({ ids: members.map(m => m.id), names, icons: done.map(h => h.icon), total: done.reduce((n, h) => n + h.dmg, 0), crit: done.some(h => h.crit) });
        tutorialCallbacks.onWeaponUsed?.();
        endAction();
    }, { name: 'Coup combiné', damage: comboDamage(pair), caster: names.join(' + '), casterId: pair[0].id, target: enemy?.name });
    return true;
}

// Coup d'arme du joueur sur l'ennemi (dégâts, critique, vol de vie, animation) ; ne consomme ni PA ni tour.
function strikeWithWeapon(weapon, { free = false, ally = null, pct = 100, nonLethal = false, silent = false } = {}){
    const who = ally || player;   // l'attaquant : Hou Yi ou le compagnon qui manie l'arme
    let dmg = Math.max(1, Math.round(weapon.damage * pct / 100));   // `pct` : attaque partielle (Xiūxiān de Hou Yi : 50 %)
    const biomeBonus = weaponBiomeBonus(weapon, enemy.biome);
    if(biomeBonus > 0) {
        dmg += biomeBonus;
        log(`${weapon.name} est dans son biome (${BIOME_LABELS[weapon.biome]}) : +${biomeBonus} dégâts.`);
    }

    if(!ally && (player.statusEffects?.flameblade || 0) > 0) {
        const flameBonus = Math.max(0, Math.floor(player.statusEffects.flameblade));
        dmg += flameBonus;
        delete player.statusEffects.flameblade;
        log(`Lame de Feu Pourpre ajoute ${flameBonus} dégâts au coup d'arme.`);
    }

    // Attaque = chance de critique, défense de l'ennemi = chance de blocage (voir combatStats.js)
    const selfHit = !ally && confusedSelfHit(player);   // Confus : le coup se retourne contre le héros
    if(!selfHit){   // relais entre classes (synergy.js) : +5 % si la classe qui frappe n'est pas celle du coup précédent
        const cls = ally?.classId || 'assassin';
        const alternate = alternationPct(gameState.lastStrikeClass, cls);
        dmg = applySynergy(dmg, alternate);
        gameState.lastStrikeClass = cls;
        if(alternate) log(`Relais entre classes : +${alternate} % de dégâts.`);
    }
    const strike = resolveStrike(dmg, who, selfHit ? player : enemy);
    const isCrit = strike.crit;
    const blockText = blockLabel(strike.block);
    dmg = strike.damage;
    if(nonLethal && !selfHit) dmg = Math.min(dmg, Math.max(0, enemy.hp - 1));   // jamais mortelle

    if(selfHit) log(`Vous êtes confus : ${weapon.name} se retourne contre vous !`);
    applyDamage(selfHit ? player : enemy, dmg, { damageSource: 'weapon', area: !selfHit && isAreaWeapon(weapon) });
    playSfx('weaponHit', { isPlayer: true, rarity: weapon.rarity });

    // Vol de vie
    if(!ally && player.lifesteal > 0) {
        const heal = Math.floor(dmg * player.lifesteal);
        if(healEntity(player, heal).harmed === 0){
            flyHeal(true, heal);
            log(`Vol de vie : +${heal} HP.`);
        }
    }

    const icon = getWeaponIcon(weapon.type, weapon.rarity);

    if(!silent) showStrikeAnimation({ icon, title: weapon.name, target: `→ ${enemy.name}`, projectile: weapon.type === 'bow' ? 'arrow' : 'melee' }, strike, true, dmg);   // `silent` : coup combiné, une seule animation pour les deux
    log(`${icon} ${ally ? escapeHtml(ally.name) + ' utilise' : 'Vous utilisez'} ${weapon.name}${free ? ' gratuitement' : ''} et inflig${ally ? 'e' : 'ez'} ${dmg} dégâts.${isCrit ? ' Coup critique !' : ''}${strike.unblockable ? ' Coup inblocable !' : ''}${blockText ? ` L'ennemi ${blockText === 'BLOQUÉ !' ? 'bloque le coup' : 'pare le coup'}.` : ''}`);
    return { dmg, crit: isCrit, icon };
}


/** Description d'un sort pour la file d'attente : nom, dégâts affichés et cible (l'ennemi pour un sort offensif, le lanceur sinon). */
const spellQueueInfo = spell => ({ area: isAreaSpell(spell), name: spell.name, damage: spell.type === 'damage' ? spell.dmg : 0, target: spell.type === 'damage' || !spell.type ? enemy?.name : (player.name || 'Hou Yi') });

// Sort à effet (classes) quand les actions sont indépendantes du plateau. Un sort qui ne touche pas la grille part comme les autres actions ; un sort qui la
// modifie attend la fin du tour de plateau en cours (plateau au repos, juste avant le suivant) ; si le joueur doit désigner une tuile, c'est au choix et
// SEULE la position est mémorisée : le sort est lancé plus tard sur cette position, même si la tuile n'y est plus.
async function castEffectSpellDecoupled(spell){
    const module = await import('./classSpellEffects.js');
    const pay = () => { actionGuard.markPlayerAction(); consumeSpellMana(player, spell); startSpellCooldown(spell); };
    const announce = () => { playSfx('spellCast', { isPlayer: true, spellId: spell.id }); logActiveAction(`lance le sort ${spell.name} (effet special)`); };
    if(!module.isBoardSpell(spell)){
        pay();
        chooseAction(() => withCaster('player', async () => {
            announce();
            if(spell.cinematic) await playUltimateCinematic(spell);   // invocation : scène plein écran avant l'effet
            const foeBefore = snapshotFoe(enemy), foeFocus = enemy;
            const ok = await module.applyClassSpellEffect(spell);
            spreadAreaEffects(spell, foeFocus, foeBefore);   // sort de zone : altérations et pertes de qì aussi chez les autres ennemis
            saveUpdate();
            if(ok){ tutorialCallbacks.onSpellCast?.(); endAction(); }
        }), { info: spellQueueInfo(spell) });
        return;
    }
    const run = (index, config) => () => withCaster('player', async () => {
        announce();
        if(spell.cinematic) await playUltimateCinematic(spell);   // invocation : scène plein écran avant l'effet
        if(config){ await config.onTileClick(index, board[index]); return; }   // position mémorisée : le sort part sur elle, quelle que soit la tuile qui s'y trouve
        const before = module.snapshotBoard();
        const foeBefore = snapshotFoe(enemy), foeFocus = enemy;
        const ok = await module.applyClassSpellEffect(spell);
        spreadAreaEffects(spell, foeFocus, foeBefore);   // sort de zone : altérations et pertes de qì aussi chez les autres ennemis
        saveUpdate();
        if(ok) module.endPlayerSpellTurn(before); else resumeAfterBoundary();
    });
    if(module.TARGETED_EFFECTS.has(spell.effect)){
        // La visée lance l'effet pour en capturer la configuration : sans lanceur désigné, pendant le tour de plateau de l'ennemi (actions indépendantes du plateau)
        // le sort se croyait lancé par l'ennemi (ligne tirée au hasard, qì et dégâts de son côté) et blessait le héros : le lanceur est donc imposé.
        captureBoardTarget(() => module.runAs('player', () => module.applyClassSpellEffect(spell)), (index, config) => {
            if(gameState.combatState !== 'active' || isMuted(player) || !canEntityCastSpell(player, spell) || !classCanAct()) return;
            pay();
            chooseAction(run(index, config), { turnBound: true, info: spellQueueInfo(spell) });
        });
        return;
    }
    pay();
    chooseAction(run(null, null), { turnBound: true, info: spellQueueInfo(spell) });
}

export function castSpell(spellId){
    if(gameState.combatState !== 'active'){ log("Aucun combat en cours."); return; }
    if(!decoupled() && currentTurn !== 'player'){ log("Seul le joueur actif peut lancer un sort."); return; }
    if(rejectRushedAction()) return;
    const spell=combatSpellList().find(s=>s.id===spellId);   // sorts de la classe choisie pour ce tour + commandes des compétences apprises
    if(!spell){ log("Sort indisponible !"); return; }
    if(tutorialCallbacks.allowSpell && !tutorialCallbacks.allowSpell(spell)) return;
    if(player.level<spell.minLevel){ log(`Nécessite niveau ${spell.minLevel}`); return; }
    if(!classCanAct()) return;   // la classe du tour doit être chargée (barre pleine) pour choisir une action
    
    if(isMuted(player)){ log("Vous êtes muet : impossible de lancer un sort."); return; }
    if(spellCooldownLeft(spell.id) > 0){ log(`${spell.name} se recharge encore ${spellCooldownLeft(spell.id)} tour(s).`); return; }
    if(!canEntityCastSpell(player, spell)){
        const missingColor = getMissingManaColor(player, spell);
        log(missingColor ? `Pas assez de qì ${missingColor} !` : "Pas assez de qì !");
        return;
    }
    if(spellNeedsTarget(spell) && targetGate(isAreaSpell(spell), () => castSpell(spellId))) return;   // plusieurs ennemis : on touche l'ennemi visé après avoir choisi le sort (foes.js)
    if(decoupled() && spell.effect){ castEffectSpellDecoupled(spell); return; }   // sorts à effet : soutiens tout de suite, sorts de plateau en fin de tour de plateau
    actionGuard.markPlayerAction();
    consumeSpellMana(player, spell);   // coût payé au choix
    if(!decoupled() && xiuEffect().doubleCast && !gameState.doubleCastUsed){   // Double Talisman : un second sort sans perdre le tour (tutoriel et duels ; sans objet quand les actions ne prennent pas le tour)
        gameState.doubleCastUsed = true;
        addBonusTurn(player, 1);
        log('Colère du Roi Dragon : vous pourrez lancer un second sort ce tour.');
    }
    startSpellCooldown(spell);
    // Effet du sort : joué tout de suite ou en sortant de la file (la classe est consommée dès le choix).
    const effect = () => {
        playSfx('spellCast', { isPlayer: true, spellId: spell.id });
        // Sorts qui modifient le plateau
        if(spell.effect) {
            logActiveAction(`lance le sort ${spell.name} (effet special)`);
            // Import dynamique pour éviter les dépendances circulaires
            import('./classSpellEffects.js').then(async module => {
                const boardBefore = module.snapshotBoard();
                const foeBefore = snapshotFoe(enemy), foeFocus = enemy;
                const applied = await module.applyClassSpellEffect(spell);
                spreadAreaEffects(spell, foeFocus, foeBefore);   // sort de zone : altérations et pertes de qì aussi chez les autres ennemis
                if(applied) {
                    saveUpdate();
                    tutorialCallbacks.onSpellCast?.();
                    // Plateau modifié : on attend la régénération, les combos qui suivent profitent au lanceur.
                    module.endPlayerSpellTurn(boardBefore);
                } else {
                    saveUpdate();
                }
            });
            return;
        }
        // Sorts standards (dégâts ou soins)
        logActiveAction(`lance le sort ${spell.name}`);
        const foeBefore = snapshotFoe(enemy), foeFocus = enemy;
        applyStandardSpellEffects(player, enemy, spell, true);
        spreadAreaEffects(spell, foeFocus, foeBefore);   // sort de zone : altérations et pertes de qì aussi chez les autres ennemis
        updateStats();
        saveUpdate();
        // Notifier le tutoriel qu'un sort a été lancé
        tutorialCallbacks.onSpellCast?.();
        endAction();
    };
    if(chooseAction(effect, { turnBound: !!spell.effect, info: spellQueueInfo(spell) })) return;   // classe consommée ; un sort qui modifie le plateau attend son tour de plateau
    effect();
}

// Lance un ultime : jauge de rage pleine + qì requis ; la jauge retombe à 0. La cinématique plein écran éventuelle
// (voir `playUltimateCinematic`) se joue avant l'effet.
/** L'ultime consomme la Xiūxiān de Longwang (sa jauge repart à zéro). */
function spendUltimateXiu(){
    const a = gameState.allies?.sorcerer;
    if(a){ endTranse(a); a.rage = 0; }
}

export async function castUltimate(spellId){
    if(gameState.combatState !== 'active'){ log("Aucun combat en cours."); return; }
    if(!decoupled() && currentTurn !== 'player'){ log("Seul le joueur actif peut lancer un sort."); return; }
    if(rejectRushedAction()) return;
    const spell = getUltimateById(spellId);
    if(!spell || getEquippedUltimate(player)?.id !== spell.id){ log("Ultime indisponible !"); return; }
    if(player.level < spell.minLevel && player.cheatAllUltimates !== true){ log(`Nécessite niveau ${spell.minLevel}`); return; }
    if(isMuted(player)){ log("Vous êtes muet : impossible de lancer un ultime."); return; }
    if(!classAllowsUltimate(getTurnClass())){ log("L'ultime n'est lançable qu'en choisissant Longwang pour ce tour."); return; }
    if(player.cheatMaxRage !== true && !allyInXiuxian('sorcerer')){ log("L'ultime demande la Xiūxiān de Longwang : remplissez sa jauge (il doit encaisser des coups), puis déclenchez-la."); return; }
    if(player.cheatFreeSpells !== true && !canCastUltimateMana(player, spell)){
        const missing = ultimateCostEntries(spell).find(([color, need]) => collectedUltimateMana(player, color) < need);
        log(missing ? `Pas assez de qì ${missing[0]} collecté !` : "Pas assez de qì !");
        return;
    }
    if(decoupled()){
        // Ultime : choisi et payé tout de suite ; il part à la fin du tour de plateau en cours, plateau au repos, juste avant le suivant.
        if(!classCanAct()) return;
        actionGuard.markPlayerAction();
        if(player.cheatFreeSpells !== true) spendUltimateMana(player, spell);
        spendUltimateXiu();
        chooseAction(() => withCaster('player', async () => {
            playSfx('spellCast', { isPlayer: true, spellId: spell.id });
            logActiveAction(`invoque ${spell.name}`);
            updateStats();
            await playUltimateCinematic(spell);
            const module = await import('./classSpellEffects.js');
            const boardBefore = module.snapshotBoard();
            const foeBefore = snapshotFoe(enemy), foeFocus = enemy;
            const ok = await module.applyClassSpellEffect(spell);
            spreadAreaEffects(spell, foeFocus, foeBefore);
            saveUpdate();
            if(ok) module.endPlayerSpellTurn(boardBefore); else resumeAfterBoundary();
        }), { turnBound: true, info: { name: spell.name, damage: spell.dmg, target: enemy?.name } });
        return;
    }
    actionGuard.markPlayerAction();
    if(player.cheatFreeSpells !== true) spendUltimateMana(player, spell);
    spendUltimateXiu();
    playSfx('spellCast', { isPlayer: true, spellId: spell.id });
    logActiveAction(`invoque ${spell.name}`);
    updateStats();
    await playUltimateCinematic(spell);
    const module = await import('./classSpellEffects.js');
    const boardBefore = module.snapshotBoard();
    if(await module.applyClassSpellEffect(spell)) {
        saveUpdate();
        module.endPlayerSpellTurn(boardBefore);
    } else {
        saveUpdate();
    }
}

// API de test: permet de simuler n'importe quel sort sans contraintes de niveau/mana.
export async function castSpellForCheat(spellId, options = {}){
    const consumeTurn = options.consumeTurn === true;
    if(gameState.combatState !== 'active'){
        log("Cheat: aucun combat en cours.");
        return false;
    }

    let spell = player.activeSpells.find(s => s.id === spellId)
        || player.availableSpells.find(s => s.id === spellId)
        || spellsCatalog.find(s => s.id === spellId);

    if(!spell){
        try {
            const classesModule = await import('./classes.js');
            spell = classesModule.allClassSpells.find(s => s.id === spellId) || getUltimateById(spellId);
        } catch {
            spell = null;
        }
    }

    if(!spell){
        log("Cheat: sort introuvable.");
        return false;
    }

    playSfx('spellCast', { isPlayer: true, spellId: spell.id });
    logActiveAction(`simule le sort ${spell.name} (cheat)`);

    if(spell.effect){
        try {
            const module = await import('./classSpellEffects.js');
            const boardBefore = module.snapshotBoard();
            const applied = await module.applyClassSpellEffect(spell);
            if(!applied){
                saveUpdate();
                return false;
            }
            saveUpdate();
            if(consumeTurn){
                module.endPlayerSpellTurn(boardBefore);
            } else {
                updateStats();
            }
            return true;
        } catch {
            log("Cheat: impossible d'appliquer ce sort de classe.");
            return false;
        }
    }

    applyStandardSpellEffects(player, enemy, spell, true);
    updateStats();
    saveUpdate();
    if(consumeTurn){
        finishPlayerTurn();
    }
    return true;
}

export function forcePlayerTurnForCheat(){
    if(currentTurn !== 'player') {
        currentTurn = 'player';
        updateStats();
        saveUpdate();
    }
}


// Menu secret : tant qu'actif, tout dégât infligé à l'ennemi le tue d'un coup.
let cheatOneShot = false;
export function setCheatOneShot(on){ cheatOneShot = !!on; }
export function isCheatOneShot(){ return cheatOneShot; }
// -------------------------------------
// Applique les aptitudes de début de combat pour le joueur et l'ennemi
export function applyStartingAbilities(){
    // Réinitialiser le qì à 0
    player.mana = { ...EMPTY_MANA_POOL };
    enemy.mana = { ...EMPTY_MANA_POOL };

    // Bonus de départ liés aux aptitudes (une couleur par aptitude).
    Object.keys(player.mana).forEach(color => {
        const initialBonus = getAttributeManaBonus(player, color, "initial") + teamStartMana(player);   // + compétences « Qì de réserve » de l'équipe (plafonnées, qì commun)
        if(initialBonus > 0) {
            addManaForColor(player, color, initialBonus, { applyGainBonus: false });
        }
    });

    Object.keys(enemy.mana).forEach(color => {
        const initialBonus = getAttributeManaBonus(enemy, color, "initial");
        if(initialBonus > 0) {
            addManaForColor(enemy, color, initialBonus, { applyGainBonus: false });
        }
    });
    
    // Appliquer les aptitudes du joueur
    if(player.abilities && player.abilities.length > 0){
        player.abilities.forEach(abilityId => {
            const ability = allAbilities.find(a => a.id === abilityId);
            if(ability && ability.startMana){
                Object.keys(ability.startMana).forEach(color => {
                    addManaForColor(player, color, ability.startMana[color], { applyGainBonus: false });
                });
                log(`Aptitude: ${ability.name} activée`);
            }
        });
    }
    
    // Appliquer les aptitudes de l'ennemi
    if(enemy.abilities && enemy.abilities.length > 0){
        enemy.abilities.forEach(abilityId => {
            const ability = allAbilities.find(a => a.id === abilityId);
            if(ability && ability.startMana){
                Object.keys(ability.startMana).forEach(color => {
                    addManaForColor(enemy, color, ability.startMana[color], { applyGainBonus: false });
                });
            }
        });
    }

    clampManaToCaps(player);

    // Appliquer les points d'action de départ (ex: Bottes de Célérité)
    if(player.startActionPoints > 0) {
        player.combatPoints = (player.combatPoints || 0) + player.startActionPoints;
        log(`Sandales du Vent Léger : +${player.startActionPoints} point(s) d'action au début du combat.`);
    }
}

// ennemis
// Scène musicale du combat en cours (musique générée par music.js) : 'boss' contre un boss, sinon 'combat' ; null hors combat.
export function getCombatMusicScene() {
    if(gameState.combatState !== 'active') return null;
    return enemy?.isBoss ? 'boss' : 'combat';
}

// Options de la scène musicale : thème propre à chaque boss (son nom), style de rythme variable selon l'ennemi ordinaire.
let combatBiomeId = null;   // biome du combat en cours (musique propre aux Hautes-Eaux)
export function getCombatMusicOptions() {
    if(!enemy) return {};
    return enemy.isBoss ? { boss: enemy.name } : { variant: enemy.name, biome: combatBiomeId };
}

// Fond de la page de combat : teinte et motif du biome (CSS `body[data-combat-biome]` de retro.css).
export function setCombatBackdrop(biome){
    if(typeof document === 'undefined') return;
    combatBiomeId = biome || null;
    if(biome && BIOME_LABELS[biome]) document.body.dataset.combatBiome = biome;
    else delete document.body.dataset.combatBiome;
    delete document.body.dataset.combatGround;   // eau / lave d'une embuscade : reposé par applyTerrainPrep
}

// Embuscade sous l'eau ou dans la lave : le fond du combat prend la couleur du milieu (CSS `body[data-combat-ground]` de retro.css).
function setCombatGround(prep){
    if(typeof document === 'undefined' || !document.body) return;
    const ground = prep?.playerStatus === 'drowning' ? 'water' : prep?.playerStatus === 'ablaze' ? 'lava' : null;
    if(ground) document.body.dataset.combatGround = ground;
    else delete document.body.dataset.combatGround;
}

const ENEMY_HP_FLOOR_ABOVE_HERO = false;   // ancien plancher de PV (enemyGrowth.js), abandonné au profit du calibrage de durée

function calibrateEnemyForCombat(target){
    const template = enemyCatalogList().find(t => t.id === target.templateId);
    const category = enemyCategory({ boss: Boolean(target.isBoss), easy: Boolean(target.isEasyChoice), hpMult: template?.statsModifiers?.hpMult ?? 1 });
    const result = calibrateEnemy({ category, heroMaxHp: player.maxHp, heroLevel: player.level, enemyLevel: target.level || player.level, records: loadCombatRecords(), difficulty: getOption('aiDifficulty') || 'auto', adjust: target.isBoss ? BOSS_ADJUST[target.mapEnemyId] || null : null });
    target.maxHp = result.hp;
    target.hp = result.hp;
    target.gearScale = result.gearScale;   // mode plus doux : bonus du stuff divisés comme l'attaque
    target.modeDivisor = result.modeDivisor;
    target.hitShareCap = result.hitShareCap;           // plafond d'un coup (progressif en début de partie, relevé en Expert)
    target.hitShareStrict = result.hitShareStrict;     // début de partie : le plafond vaut aussi pour les chiffres bruts
    target.spellCostFactor = result.spellCostFactor;   // Expert : sorts moins chers en qì
    if(isExpertMode(getOption('aiDifficulty'))){
        // Rattrapage : face à un héros nettement plus fort en Att / Déf (critique / blocage), l'ennemi gagne des points (base de l'ennemi, avant levelEdge).
        target.attack = (target.attack || 0) + expertCatchUpPoints(rawAttack(player), rawAttack(target));
        target.defense = (target.defense || 0) + expertCatchUpPoints(rawDefense(player), rawDefense(target));
    }
    bakeEnemyDamage(target, result.damageMult);
    target.balanceCategory = category;
    target.behavior = createBehavior(target, template);   // comportement distinctif (Dragon de feu, Reine de glace, Chevalier noir)
    target.bossScript = createBossScript(target, getOption('aiDifficulty') || 'auto', target.behavior?.id || null);   // boss semi-scripté : attaque dévastatrice annoncée
    annotateCombatRecord({ category, difficulty: getOption('aiDifficulty') || 'auto', enemyId: target.mapEnemyId || target.templateId || null, damageMult: result.damageMult, measuredWeight: result.measuredWeight });
}

// Intègre le réglage de dégâts à l'ennemi : chiffres de l'arme (avec sa puissance `weaponPower`, autrefois ajoutée sans être affichée)
// et dégâts par crâne, affichés sur sa fiche ; pour les sorts, un talisman visible et non récupérable les amplifie.
export const SPELL_AMPLIFIER_NAME = 'Talisman de Résonance';
/** Multiplicateur des sorts d'un ennemi (son talisman), 1 sinon. */
export const spellAmplifierOf = entity => (entity && entity === enemy && entity.spellAmplifier?.mult > 0 ? entity.spellAmplifier.mult : 1);
function bakeEnemyDamage(target, mult){
    const m = Math.max(0.1, Number(mult) || 1);
    target.bakedDamageMult = m;
    target.damageScale = 1;   // plus de multiplicateur caché
    if(target.weapon) {
        target.weapon = { ...target.weapon, damage: cappedEnemyHit(target.weapon.damage + (target.weaponPower || 0), m, player.maxHp, target.hitShareCap, target.hitShareStrict) };   // jamais un coup fatal par le seul multiplicateur
        target.weaponPower = 0;
    }
    // Sorts : leurs chiffres restent ceux du grimoire ; l'ennemi porte un objet magique (non récupérable) qui amplifie en continu
    // tous ses sorts (dégâts directs, dégâts par case, poison). Il est affiché à côté de son arme (gameHud.js).
    target.spellAmplifier = { name: SPELL_AMPLIFIER_NAME, mult: m };
    target.skullMult = m;
}

/** Change l'ennemi ciblé (foes.js) : `enemy` est un binding exporté, il ne peut être réassigné que d'ici. */
export function setActiveEnemy(next){ if(next) enemy = next; }

/**
 * Prépare un ennemi supplémentaire du groupe (renfort ou créature invoquée) comme newEnemy le fait pour le meneur, sans annonce :
 * copie propre, limites de sorts, calibrage, tempérament, qì de départ. Les PV d'un renfort sont réduits (enemyGroup.js).
 */
export function prepareFoe(raw, { hpMult = 1, biome = null } = {}){
    const foe = { ...raw };
    foe.statusEffects = { ...(foe.statusEffects || {}) };
    foe.spells = (Array.isArray(foe.spells) ? foe.spells : []).slice(0, MAX_ACTIVE_SPELLS);
    if(Array.isArray(foe.weapon)) foe.weapon = foe.weapon.slice(0, MAX_WEAPONS)[0] || null;
    if(biome) foe.biome = biome;
    calibrateEnemyForCombat(foe);
    if(hpMult !== 1){ foe.maxHp = Math.max(1, Math.round(foe.maxHp * hpMult)); foe.hp = foe.maxHp; }
    foe.levelEdge = Math.max(0, (foe.level || 0) - (player.level || 0));
    if(!enemyPersonalities[foe.personality]) foe.personality = assignPersonality(foe.templateId || foe.name);
    foe.mana = { ...EMPTY_MANA_POOL };
    Object.keys(foe.mana).forEach(color => {
        const bonus = getAttributeManaBonus(foe, color, "initial");
        if(bonus > 0) addManaForColor(foe, color, bonus, { applyGainBonus: false });
    });
    (foe.abilities || []).forEach(abilityId => {
        const ability = allAbilities.find(a => a.id === abilityId);
        Object.keys(ability?.startMana || {}).forEach(color => addManaForColor(foe, color, ability.startMana[color], { applyGainBonus: false }));
    });
    foe.combatPoints = 0;
    foe.bonusTurn = 0;
    foe.summonsMade = 0;
    return foe;
}

const FRIENDLY_FOE_HP_SCALE = 0.4;   // part des PV calibrés qu'a l'ennemi du combat de découverte d'une recrue

export function newEnemy(selectedEnemy = null){
    enemy = selectedEnemy ? { ...selectedEnemy } : generateRandomEnemy(player.level, spellsCatalog, allWeapons);
    // Copie propre des statuts (étourdi, affaibli, poison…) : les ennemis générés n'en ont pas, et les sorts écrivent dedans sans vérifier.
    enemy.statusEffects = { ...(enemy.statusEffects || {}) };
    // Mêmes limites que le joueur : au plus MAX_ACTIVE_SPELLS sorts et une arme par main (MAX_WEAPONS), quelle que soit l'origine de l'ennemi.
    enemy.spells = (Array.isArray(enemy.spells) ? enemy.spells : []).slice(0, MAX_ACTIVE_SPELLS);
    if(Array.isArray(enemy.weapon)) enemy.weapon = enemy.weapon.slice(0, MAX_WEAPONS)[0] || null;

    // Un ennemi généré a plus de PV max que le héros n'en aurait au niveau supérieur au sien (hors ennemi facile et duel-tutoriel).
    // Calibrage de la durée du combat (3 à 8 min selon la catégorie, combatBalance.js) ; remplace l'ancien plancher « plus de PV que le héros ».
    if(!enemy.isTutorialEnemy && !enemy.arena && !enemy.duel) calibrateEnemyForCombat(enemy);
    else if(!enemy.isTutorialEnemy && ENEMY_HP_FLOOR_ABOVE_HERO) raiseEnemyHpAboveHero(enemy, player);

    // Combat de découverte d'une recrue (exploration.js : registerFriendlyFoe) : un petit ennemi, vaincu en quelques tours.
    if(enemy.friendly){ enemy.maxHp = Math.max(12, Math.round(enemy.maxHp * FRIENDLY_FOE_HP_SCALE)); enemy.hp = enemy.maxHp; }

    // Avantage du plus haut niveau : bonus d'attaque et de défense (critiques et blocages), borné et annoncé plus bas, voir combatStats.js
    enemy.levelEdge = Math.max(0, (enemy.level || 0) - (player.level || 0));
    player.levelEdge = Math.max(0, (player.level || 0) - (enemy.level || 0));

    // Ajuster automatiquement la difficulté de l'IA selon le niveau et le profil de l'ennemi
    setAIDifficultyByLevel(enemy.level, player.level, enemy);
    // Style de l'ennemi : celui du gabarit s'il en a un, sinon stable par espèce (le joueur peut le reconnaître d'un combat à l'autre)
    if(!enemyPersonalities[enemy.personality]) enemy.personality = assignPersonality(enemy.templateId || enemy.name);
    
    // Afficher le niveau de l'ennemi dans les logs
    if (enemy.level > player.level) {
        log(`${enemy.name} (Niveau ${enemy.level}) apparaît ! Il est plus fort que vous !`);
    } else {
        log(`${enemy.name} (Niveau ${enemy.level}) apparaît !`);
    }
    log(`${enemy.name} a un tempérament ${enemyPersonalities[enemy.personality].name.toLowerCase()}.`);
    // Avantage lié à l'écart de niveau : jamais caché, annoncé à celui qui le détient
    const edgeNote = describeLevelEdge(enemy) ? `${enemy.name} : ${describeLevelEdge(enemy)}.` : (describeLevelEdge(player) ? `Vous : ${describeLevelEdge(player)}.` : '');
    if(edgeNote) log(edgeNote);
    // Réinitialiser le qì de l'ennemi à 0 puis appliquer ses aptitudes
    enemy.mana = { red:0, blue:0, green:0, yellow:0, purple:0 };
    applyStartingAbilities();
    log(`Un nouvel ennemi: ${enemy.name}`);
    if(enemy.weapon){
        log(`L'ennemi est équipé de : ${enemy.weapon.name}`);
    } else {
        log(`L'ennemi n'a pas d'arme (utilise uniquement la magie)`);
    }
    if(enemy.inventoryItem){
        log(`${enemy.name} porte : ${enemy.inventoryItem.name}`);
    }
    applyDuelRulesAtCombatStart();
    const biomeKey = ruleForBiome(enemy.biome);
    setBiomeRule(biomeKey, protectsFromBiome(player, biomeKey));
    setCombatBackdrop(enemy.biome);
    applyTerrainPrep();
    if(enemy.spells.length > 0){
        log(`L'ennemi dispose de sorts : ${enemy.spells.map(s => s.name).join(", ")}`);
    }
    updateEnemySpells();
    setupFoeGroup(enemy);   // parfois 2 ou 3 ennemis (foes.js)
    // déterminer au hasard qui commence
    decideFirstTurn();
}

// Préparation du terrain (terrain.js) : bonus d'embuscade, ennemi altéré, faiblesse repérée, plateau de départ.
function applyTerrainPrep(){
    const prep = enemy?.prep;
    if(!prep) return;
    if(prep.playerBonusPA) player.combatPoints += prep.playerBonusPA;
    if(prep.enemyBonusPA) enemy.combatPoints += prep.enemyBonusPA;
    if(prep.enemyStatus){
        if(!enemy.statusEffects) enemy.statusEffects = {};
        Object.assign(enemy.statusEffects, prep.enemyStatus);
        if(prep.enemyStatus.poisoned) enemy.statusEffects.poisonDamage = Math.max(2, Math.ceil(enemy.maxHp / 20));
    }
    setCombatGround(prep);
    if(prep.playerStatus){   // noyade / enflammé : tout le combat, sans remède ; le collier du biome en préserve en silence
        const info = ENVIRONMENT_STATUSES[prep.playerStatus];
        if(info && !protectsFromBiome(player, info.collar)){
            if(!player.statusEffects) player.statusEffects = {};
            player.statusEffects[prep.playerStatus] = environmentDamage(player.maxHp);
        } else if(info){   // le collier du biome protège : annoncé dans le bandeau et le journal
            prep.lines.push(`Votre ${collarForBiome(info.collar)?.name?.toLowerCase() || 'collier'} vous protège ${info.protect}.`);
        }
    }
    prep.lines.forEach(line => log(line));
    if(prep.boardBoost) pendingBoardBoost = { color: enemy.weakColor, count: prep.boardBoost.count };
}

// Tuiles de départ d'un belvédère : appliquées par main.js une fois le plateau généré.
let pendingBoardBoost = null;
export function consumeBoardBoost(){
    const boost = pendingBoardBoost;
    pendingBoardBoost = null;
    if(boost?.color) boostBoardColor(boost.color, boost.count);
}

// Écran de début de combat (« Vous commencez ! », « Préparation du terrain »…), fusionné avec l'annonce de l'avantage du
// terrain (embuscade, faiblesse repérée, piège, hautes herbes…) : un seul écran, plein cadre, sans bandeau séparé.
// Il reste au moins 2 s (combatFlow.MIN_ANNOUNCE_MS) puis un clic / toucher / touche n'importe où le ferme ; ni le joueur
// ni l'ennemi n'agit avant sa fin (currentTurn vaut 'intro', tous les boutons du joueur sont verrouillés).
let combatIntro = null;
function dismissCombatIntro(){
    combatIntro?.cancel();
    combatIntro = null;
    document.getElementById('combat-intro')?.remove();
}
function showCombatIntro({ anim, banner, lines = [], startLine }, done){
    dismissCombatIntro();
    if(typeof document === 'undefined' || !document.body){ done(); return; }
    const el = document.createElement('div');
    el.id = 'combat-intro';
    el.className = 'combat-intro';
    el.setAttribute('role', 'button');
    el.setAttribute('aria-label', 'Début du combat');
    el.tabIndex = 0;
    const head = banner
        ? { icon: banner.icon, title: banner.title }
        : { icon: anim.icon, title: anim.title };
    el.innerHTML = `<div class="combat-intro-card">` +
        `<div class="combat-intro-head"><span class="combat-intro-icon">${svgIcon(head.icon) || ''}</span>` +
        `<span class="combat-intro-title">${String(head.title).toUpperCase()}</span></div>` +
        (!banner && anim.source ? `<div class="combat-intro-source">${anim.source}</div>` : '') +
        lines.map(l => `<div class="prep-banner-line">${l}</div>`).join('') +
        `<div class="prep-banner-start">${startLine}</div>` +
        `<div class="combat-intro-hint" aria-hidden="true">Touchez pour continuer</div></div>`;
    document.body.appendChild(el);

    const ann = createAnnouncement({
        autoMs: announceDurationMs(lines.length, animationFactor()),
        onDone: () => {
            if(combatIntro === ann) combatIntro = null;
            el.classList.add('fade-out');
            setTimeout(() => el.remove(), 300);
            done();
        }
    });
    combatIntro = ann;
    const hintTimer = setTimeout(() => el.classList.add('skippable'), 2000);
    const trySkip = () => { if(ann.skip()) clearTimeout(hintTimer); };
    el.addEventListener('click', trySkip);
    el.addEventListener('keydown', event => {
        if(event.key === 'Enter' || event.key === ' ' || event.key === 'Escape'){ event.preventDefault(); trySkip(); }
    });
}

// détermine le premier tour selon l'agilité (plus d'agilité = joueur plus rapide)
export function decideFirstTurn(){
    const prep = enemy?.prep;
    const banner = prepBanner(prep, enemy?.name);
    const strikes = openingStrikeCount(prep);   // seule l'embuscade offre un coup d'ouverture (plus la faiblesse repérée)
    let starter, anim, extraLine = null;
    if(prep?.playerFirst || prep?.enemyFirst){
        starter = prep.playerFirst ? 'player' : 'enemy';
        anim = { icon: 'bolt', title: 'Préparation du terrain', source: '', target: starter === 'player' ? '→ À vous de jouer !' : '→ Ennemi joue en premier' };
        log(`Premier tour : ${starter === 'player' ? 'Joueur' : 'Ennemi'} (préparation du terrain)`);
    } else {
        const playerAgility = agilityScore(player);
        const enemyAgility = agilityScore(enemy);
        if(playerAgility > enemyAgility){
            starter = 'player';
            log(`Vous êtes plus agile ! Vous commencez en premier.`);
            anim = { icon: 'bolt', title: 'Vous commencez !', source: `Agilité : ${playerAgility} > ${enemyAgility}`, target: '→ À vous de jouer !' };
            extraLine = 'Plus agile : vous commencez.';
        } else if(enemyAgility > playerAgility){
            starter = 'enemy';
            log(`${enemy.name} est plus agile ! Il commence en premier.`);
            anim = { icon: 'bolt', title: `${enemy.name} commence !`, source: `Agilité : ${enemyAgility} > ${playerAgility}`, target: '→ Ennemi joue en premier' };
            extraLine = `${enemy.name} est plus agile : il commence.`;
        } else {
            // En cas d'égalité, le joueur commence
            starter = 'player';
            log(`Égalité d'agilité, vous commencez !`);
            anim = { icon: 'scales', title: 'Égalité !', source: `Agilité : ${playerAgility} = ${enemyAgility}`, target: '→ À vous de jouer !' };
            extraLine = "Égalité d'agilité : vous commencez.";
        }
        log(`Premier tour : ${starter === 'player' ? 'Joueur' : 'Ennemi'}`);
    }

    // Classes entravées par le biome (BIOME_CLASS_LIMITS) : elles portent l'altération « Entravé » tout le combat, annoncée dès l'écran de début.
    const limitLines = Object.entries(hinderedClasses(player, enemy?.biome)).map(([id, reason]) => {
        applyBiomeHindrance(id === START_CLASS ? player : gameState.allies?.[id], reason);
        return `${ALLIES[id]?.name || CLASS_SHORT[id] || id} est entravé : ${reason}.`;
    });
    limitLines.forEach(l => log(l));

    // Personne n'agit pendant l'écran de début : tour « intro », boutons du joueur verrouillés.
    currentTurn = 'intro';
    updateStats();
    const token = ++introToken;
    showCombatIntro({
        anim,
        banner,
        lines: [...(banner ? (extraLine ? [...banner.lines, extraLine] : banner.lines) : []), ...limitLines],
        startLine: anim.target
    }, () => {
        if(token !== introToken || gameState.combatState !== 'active') return;
        currentTurn = starter;
        updateStats();
        if(starter === 'enemy'){
            if(strikes) runOpeningStrikes(strikes, OPENING_LEAD_MS, () => enemyTurn());
            else setTimeout(() => enemyTurn(), OPENING_LEAD_MS);
        } else if(strikes){
            runOpeningStrikes(strikes, OPENING_LEAD_MS, () => {});
        }
    });
}
let introToken = 0;

// Coups gratuits et automatiques de l'arme courante au début du combat (le plateau reste bloqué le temps des animations).
// Seule l'embuscade en offre un : l'annonce a déjà eu lieu dans l'écran de début de combat.
const OPENING_LEAD_MS = 300;       // courte pause après la fin de l'écran de début
const OPENING_STRIKE_MS = 1300;    // durée de l'animation du coup avant l'enchaînement
function runOpeningStrikes(count, delayMs, done){
    const weapon = player.equippedWeapon;
    if(!weapon){ log("Aucune arme équipée : pas de coup d'ouverture."); setTimeout(done, delayMs); return; }
    const wasPlayerTurn = currentTurn === 'player';
    if(wasPlayerTurn){ currentTurn = 'enemy'; syncPlayerControlsLock(); }
    const step = i => {
        if(gameState.combatState !== 'active') return;
        if(i >= count){
            if(wasPlayerTurn) currentTurn = 'player';
            updateStats();
            done();
            return;
        }
        log('Embuscade : attaque par derrière !');
        strikeWithWeapon(weapon, { free: true });
        updateStats();
        setTimeout(() => step(i + 1), OPENING_STRIKE_MS * animationFactor());
    };
    setTimeout(() => step(0), delayMs);
}


// Exports pour les fonctions accessibles globalement
window.equipSpell = equipSpell;
window.unequipSpell = unequipSpell;
window.archiveSpell = archiveSpell;
setAlterationHooks({ damage: (t, d) => applyDamage(t, d), log });
// Équipement : après un blocage ou une parade du héros, chance de récupérer du qì (gearEffects.js, `parryQi`).
setStrikeHooks({ onBlock: (target) => {
    if(target !== player) return;
    const gain = parryQiGain(player);
    if(gain.amount <= 0) return;
    const colors = ['red', 'blue', 'green', 'yellow', 'purple'];
    const color = colors[Math.floor(Math.random() * colors.length)];
    playSfx('parryQi');
    addManaForColor(player, color, gain.amount, { applyGainBonus: false });
    log(`Équipement : la parade vous rend ${gain.amount} qì ${color}.`);
} });
window.unarchiveSpell = unarchiveSpell;
window.equipUltimate = equipUltimate;
window.equipWeapon = equipWeapon;
window.unequipWeapon = unequipWeapon;
window.equipGear = equipGear;
window.unequipGear = unequipGear;
window.useInventoryItem = useInventoryItem;
window.discardInventoryItem = discardInventoryItem;
window.toggleSellSurplus = toggleSellSurplus;
window.setActiveInventoryItem = setActiveInventoryItem;
window.unsetSecondItem = unsetSecondItem;
