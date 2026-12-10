import type { Difficulty, IngredientUnit, RecipeSort, Role } from '../api/types';

export const DIFFICULTY_LABELS: Record<Difficulty, string> = {
  EASY: 'Könnyű',
  MEDIUM: 'Közepes',
  HARD: 'Nehéz',
};

export const ROLE_LABELS: Record<Role, string> = {
  USER: 'Felhasználó',
  ADMIN: 'Adminisztrátor',
};

export const UNIT_LABELS: Record<IngredientUnit, string> = {
  G: 'g',
  KG: 'kg',
  ML: 'ml',
  DL: 'dl',
  L: 'l',
  DB: 'db',
  EK: 'ek',
  TK: 'tk',
  CSIPET: 'csipet',
  CSOMAG: 'csomag',
  IZLES_SZERINT: 'ízlés szerint',
};

export const SORT_LABELS: Record<RecipeSort, string> = {
  NEWEST: 'Legfrissebbek',
  MOST_STARRED: 'Legtöbb csillag',
  FASTEST: 'Leggyorsabb',
  TITLE_ASC: 'Név szerint (A–Z)',
};

export function formatDuration(minutes: number): string {
  if (minutes <= 0) return '0 perc';
  if (minutes < 60) return `${minutes} perc`;
  const hours = Math.floor(minutes / 60);
  const rem = minutes % 60;
  return rem === 0 ? `${hours} óra` : `${hours} óra ${rem} perc`;
}

export function formatDateHu(iso: string): string {
  try {
    return new Intl.DateTimeFormat('hu-HU', {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
    }).format(new Date(iso));
  } catch {
    return iso;
  }
}
