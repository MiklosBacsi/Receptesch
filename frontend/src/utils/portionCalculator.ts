import type { IngredientUnit, RecipeIngredientDto } from '../api/types';
import { UNIT_LABELS } from './labels';

export interface ScaledIngredient {
  id: number;
  name: string;
  amount: number | null;
  unit: IngredientUnit;
  formattedAmount: string;
  unitLabel: string;
  scalable: boolean;
  isScaled: boolean;
  note: string | null;
}

const QUARTER_ROUND_UNITS = new Set<IngredientUnit>(['DB', 'EK', 'TK']);

function roundSmart(value: number, unit: IngredientUnit): number {
  if (value >= 100) {
    return Math.round(value);
  }
  if (value >= 10) {
    return Math.round(value * 10) / 10;
  }
  if (QUARTER_ROUND_UNITS.has(unit) && value >= 0.25) {
    return Math.round(value * 4) / 4;
  }
  return Math.round(value * 100) / 100;
}

export function formatNumberHu(value: number): string {
  const fixed = Number(value.toFixed(2));
  return fixed.toString().replace('.', ',');
}

function convertMetricUnit(
  amount: number,
  unit: IngredientUnit,
): { amount: number; unit: IngredientUnit } {
  // Mass: G <-> KG
  if (unit === 'G' && amount >= 1000) {
    return { amount: amount / 1000, unit: 'KG' };
  }
  if (unit === 'KG' && amount < 1) {
    return { amount: amount * 1000, unit: 'G' };
  }

  // Volume: ML <-> DL <-> L
  if (unit === 'ML' || unit === 'DL' || unit === 'L') {
    const ml = unit === 'L' ? amount * 1000 : unit === 'DL' ? amount * 100 : amount;
    if (ml >= 1000) {
      return { amount: ml / 1000, unit: 'L' };
    }
    if (ml >= 100) {
      const dl = ml / 100;
      const isCleanHalfDl = Math.abs(dl * 2 - Math.round(dl * 2)) < 1e-6;
      if (isCleanHalfDl) {
        return { amount: dl, unit: 'DL' };
      }
      return { amount: ml, unit: 'ML' };
    }
    return { amount: ml, unit: 'ML' };
  }

  return { amount, unit };
}

export function scaleIngredient(
  ingredient: RecipeIngredientDto,
  baseServings: number,
  targetServings: number,
): ScaledIngredient {
  const safeBase = Math.max(1, baseServings);
  const safeTarget = Math.max(1, targetServings);
  const nonScalable =
    !ingredient.scalable ||
    ingredient.amount == null ||
    ingredient.unit === 'IZLES_SZERINT';

  if (nonScalable) {
    const amt = ingredient.amount ?? null;
    return {
      id: ingredient.id,
      name: ingredient.name,
      amount: amt,
      unit: ingredient.unit,
      formattedAmount: amt != null ? formatNumberHu(amt) : '',
      unitLabel: UNIT_LABELS[ingredient.unit],
      scalable: false,
      isScaled: false,
      note: ingredient.note ?? null,
    };
  }

  const ratio = safeTarget / safeBase;
  const raw = ingredient.amount! * ratio;
  const converted = convertMetricUnit(raw, ingredient.unit);
  const rounded = roundSmart(converted.amount, converted.unit);

  return {
    id: ingredient.id,
    name: ingredient.name,
    amount: rounded,
    unit: converted.unit,
    formattedAmount: formatNumberHu(rounded),
    unitLabel: UNIT_LABELS[converted.unit],
    scalable: true,
    isScaled: safeTarget !== safeBase,
    note: ingredient.note ?? null,
  };
}

export function scaleIngredients(
  ingredients: RecipeIngredientDto[],
  baseServings: number,
  targetServings: number,
): ScaledIngredient[] {
  return ingredients.map((ing) => scaleIngredient(ing, baseServings, targetServings));
}
