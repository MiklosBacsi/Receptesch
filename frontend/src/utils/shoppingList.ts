import type { ScaledIngredient } from './portionCalculator';

export type ShoppingListFormat = 'markdown' | 'plain';

export function formatIngredientLine(item: ScaledIngredient): string {
  const amountPart = item.formattedAmount
    ? `${item.formattedAmount} ${item.unitLabel}`
    : item.unitLabel;
  const notePart = item.note ? ` (${item.note})` : '';
  return `${amountPart} ${item.name}${notePart}`.trim();
}

export function buildShoppingListText(
  recipeTitle: string,
  targetServings: number,
  items: ScaledIngredient[],
  excludedIds: Set<number>,
  format: ShoppingListFormat,
): string {
  const active = items.filter((item) => !excludedIds.has(item.id));
  const header =
    format === 'markdown'
      ? `## Bevásárlólista — ${recipeTitle} (${targetServings} adag)`
      : `Bevásárlólista — ${recipeTitle} (${targetServings} adag)`;

  if (active.length === 0) {
    return `${header}\n(Minden hozzávaló megvan otthon!)`;
  }

  const lines = active.map((item) => {
    const line = formatIngredientLine(item);
    return format === 'markdown' ? `- [ ] ${line}` : `• ${line}`;
  });

  return [header, ...lines].join('\n');
}
