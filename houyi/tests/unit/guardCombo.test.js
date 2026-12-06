import { COMBO_PCT, comboPair, comboDamage, raiseGuard, dropGuard, isGuarding } from '../../guardCombo.js';
import { resolveStrike } from '../../combatStats.js';

const hero = () => ({ name: 'Hou Yi', level: 5, attributes: {}, statusEffects: {} });
const foe = () => ({ name: 'Loup', level: 5, attributes: {}, statusEffects: {} });

describe('garde', () => {
    test('le prochain coup est paré en totalité, même critique ou inblocable, puis la garde retombe', () => {
        const h = hero(); raiseGuard(h);
        expect(isGuarding(h)).toBe(true);
        const hit = resolveStrike(9999, foe(), h, { rng: () => 0 });   // critique forcé, dégâts énormes
        expect(hit.damage).toBe(0);
        expect(hit.block).toBe('total');
        expect(hit.guarded).toBe(true);
        expect(isGuarding(h)).toBe(false);
        expect(resolveStrike(10, foe(), h, { rng: () => 0.99 }).guarded).toBeFalsy();   // le coup suivant n'est plus paré par la garde
    });
    test('un coup que le héros se porte lui-même (Confus) ne consomme pas la garde', () => {
        const h = hero(); raiseGuard(h);
        resolveStrike(10, h, h, { rng: () => 0.99 });
        expect(isGuarding(h)).toBe(true);
        dropGuard(h);
        expect(isGuarding(h)).toBe(false);
    });
    test('sans garde, un coup passe normalement', () => {
        expect(resolveStrike(10, foe(), hero(), { rng: () => 0.99 }).damage).toBe(10);
    });
});

describe('coup combiné', () => {
    test('150 % des dégâts habituels, deux armes les plus fortes', () => {
        expect(COMBO_PCT).toBe(150);
        const pair = comboPair([{ id: 'a', damage: 10 }, { id: 'b', damage: 30 }, { id: 'c', damage: 20 }]);
        expect(pair.map(m => m.id)).toEqual(['b', 'c']);
        expect(comboDamage(pair)).toBe(75);
    });
    test('moins de deux personnages armés : pas de coup combiné', () => {
        expect(comboPair([{ id: 'a', damage: 10 }])).toEqual([]);
        expect(comboPair([{ id: 'a', damage: 10 }, { id: 'b', damage: 0 }])).toEqual([]);
        expect(comboPair(null)).toEqual([]);
    });
});
