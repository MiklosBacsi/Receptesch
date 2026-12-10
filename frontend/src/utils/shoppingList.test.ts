import { describe, expect, it } from 'vitest';
import type { RecipeIngredientDto } from '../api/types';
import { scaleIngredients } from './portionCalculator';
import { buildShoppingListText } from './shoppingList';

describe('shoppingList', () => {
  const raw: RecipeIngredientDto[] = [
    { id: 1, name: 'Liszt', amount: 500, unit: 'G', scalable: true, note: 'átszitálva' },
    { id: 2, name: 'Só', amount: null, unit: 'IZLES_SZERINT', scalable: false, note: null },
  ];

  it('formats markdown checklist excluding checked-off pantry items', () => {
    const scaled = scaleIngredients(raw, 4, 8);
    const md = buildShoppingListText('Palacsinta', 8, scaled, new Set([2]), 'markdown');

    expect(md).toContain('## Bevásárlólista — Palacsinta (8 adag)');
    expect(md).toContain('- [ ] 1 kg Liszt (átszitálva)');
    expect(md).not.toContain('Só');
  });

  it('formats plain text checklist and handles empty list gracefully', () => {
    const scaled = scaleIngredients(raw, 4, 4);
    const plain = buildShoppingListText('Palacsinta', 4, scaled, new Set(), 'plain');
    expect(plain).toContain('• 500 g Liszt (átszitálva)');
    expect(plain).toContain('• ízlés szerint Só');

    const empty = buildShoppingListText('Palacsinta', 4, scaled, new Set([1, 2]), 'plain');
    expect(empty).toContain('Minden hozzávaló megvan otthon!');
  });
});
