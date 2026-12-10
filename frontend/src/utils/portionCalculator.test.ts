import { describe, expect, it } from 'vitest';
import type { RecipeIngredientDto } from '../api/types';
import { scaleIngredient, scaleIngredients } from './portionCalculator';

describe('portionCalculator', () => {
  it('converts grams to kilograms when scaled >= 1000 g', () => {
    const flour: RecipeIngredientDto = {
      id: 1,
      name: 'Liszt',
      amount: 600,
      unit: 'G',
      scalable: true,
      note: null,
    };

    const scaled = scaleIngredient(flour, 4, 10); // 1500 g -> 1.5 kg
    expect(scaled.unit).toBe('KG');
    expect(scaled.amount).toBe(1.5);
    expect(scaled.formattedAmount).toBe('1,5');
    expect(scaled.unitLabel).toBe('kg');
    expect(scaled.isScaled).toBe(true);
  });

  it('converts kilograms down to grams when scaled < 1 kg', () => {
    const meat: RecipeIngredientDto = {
      id: 2,
      name: 'Csirke',
      amount: 1.2,
      unit: 'KG',
      scalable: true,
      note: null,
    };

    const scaled = scaleIngredient(meat, 4, 2); // 0.6 kg -> 600 g
    expect(scaled.unit).toBe('G');
    expect(scaled.amount).toBe(600);
    expect(scaled.formattedAmount).toBe('600');
  });

  it('handles ml <-> dl <-> l volume conversions cleanly', () => {
    const milk: RecipeIngredientDto = {
      id: 3,
      name: 'Tej',
      amount: 500,
      unit: 'ML',
      scalable: true,
      note: null,
    };

    // 500 ml -> 5 dl (clean 0.5 dl step)
    const same = scaleIngredient(milk, 4, 4);
    expect(same.unit).toBe('DL');
    expect(same.amount).toBe(5);

    // 1000 ml -> 1 l
    const doubled = scaleIngredient(milk, 4, 8);
    expect(doubled.unit).toBe('L');
    expect(doubled.amount).toBe(1);

    // 375 ml (not clean 0.5 dl step) stays ml
    const odd = scaleIngredient(milk, 4, 3);
    expect(odd.unit).toBe('ML');
    expect(odd.amount).toBe(375);

    // 62.5 ml (< 100 ml) stays ml with 1 decimal
    const tiny = scaleIngredient({ ...milk, amount: 125 }, 4, 2);
    expect(tiny.unit).toBe('ML');
    expect(tiny.amount).toBe(62.5);
    expect(tiny.formattedAmount).toBe('62,5');
  });

  it('rounds DB / EK / TK below 10 to nearest 0.25', () => {
    const egg: RecipeIngredientDto = {
      id: 4,
      name: 'Tojás',
      amount: 3,
      unit: 'DB',
      scalable: true,
      note: null,
    };

    const scaled = scaleIngredient(egg, 4, 2); // 1.5 db
    expect(scaled.amount).toBe(1.5);
    expect(scaled.formattedAmount).toBe('1,5');

    const oneThird = scaleIngredient(egg, 4, 1); // 0.75 db
    expect(oneThird.amount).toBe(0.75);
    expect(oneThird.formattedAmount).toBe('0,75');
  });

  it('never scales non-scalable or IZLES_SZERINT ingredients', () => {
    const items: RecipeIngredientDto[] = [
      { id: 5, name: 'Só', amount: null, unit: 'IZLES_SZERINT', scalable: false, note: null },
      { id: 6, name: 'Bazsalikom', amount: 1, unit: 'CSOMAG', scalable: false, note: 'friss' },
    ];

    const scaled = scaleIngredients(items, 2, 12);
    expect(scaled[0].formattedAmount).toBe('');
    expect(scaled[0].unitLabel).toBe('ízlés szerint');
    expect(scaled[0].isScaled).toBe(false);

    expect(scaled[1].amount).toBe(1);
    expect(scaled[1].formattedAmount).toBe('1');
    expect(scaled[1].isScaled).toBe(false);
  });
});
