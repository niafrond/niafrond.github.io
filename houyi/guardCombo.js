// Garde et coups combinés. Module pur (aucun accès au DOM ni à game.js) ; le câblage vit dans game.js, gameSpellList.js et gameHud.js.
//  - GARDE : au lieu d'un coup de plateau, le joueur lève sa garde (`entity.guardUp`). Le PROCHAIN coup que reçoit le héros (arme, crânes, compétence :
//    tout ce qui passe par `resolveStrike`, combatStats.js) est paré en totalité, même un coup critique, très puissant ou inblocable ; la garde retombe alors.
//    Les sorts qui n'infligent pas de coup (altérations, soins, sorts de plateau) ne sont pas parés et la garde reste levée.
//  - COUP COMBINÉ : deux personnages dont la barre d'action est pleine frappent ensemble avec leur arme à 150 % des dégâts habituels ; leurs deux barres se vident.
export const COMBO_PCT = 150;     // % des dégâts habituels de l'arme de chaque participant
export const COMBO_MEMBERS = 2;   // nombre de personnages d'un coup combiné

export const isGuarding = entity => !!entity?.guardUp;
export const raiseGuard = entity => { if (entity) entity.guardUp = true; };
export const dropGuard = entity => { if (entity) delete entity.guardUp; };

/**
 * Participants d'un coup combiné parmi les personnages dont la barre est pleine : `ready` = [{ id, damage }] (damage = dégâts de l'arme équipée, 0 / absent = sans arme,
 * exclu). Les deux armes les plus fortes sont retenues. Renvoie [] s'il y en a moins de deux.
 */
export function comboPair(ready) {
    const armed = (ready || []).filter(m => m && Number(m.damage) > 0).sort((a, b) => b.damage - a.damage);
    return armed.length >= COMBO_MEMBERS ? armed.slice(0, COMBO_MEMBERS) : [];
}

/** Dégâts annoncés d'un coup combiné (somme des armes, × 150 %). */
export const comboDamage = pair => Math.round((pair || []).reduce((sum, m) => sum + (Number(m?.damage) || 0), 0) * COMBO_PCT / 100);
