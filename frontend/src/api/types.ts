import type { components } from './schema';

type Schemas = components['schemas'];

/** Helper that keeps schema keys and enums linked to OpenAPI while treating non-nullable response fields as present. */
type StrictDto<T> = {
  [K in keyof T]-?: T[K];
};

export type Role = NonNullable<Schemas['UserDto']['role']>;
export type Difficulty = NonNullable<Schemas['RecipeSummaryDto']['difficulty']>;
export type IngredientUnit = NonNullable<Schemas['RecipeIngredientDto']['unit']>;
export type RecipeSort = 'NEWEST' | 'MOST_STARRED' | 'FASTEST' | 'TITLE_ASC';
export type TagMatchMode = 'AND' | 'OR';

export type UserDto = StrictDto<Schemas['UserDto']>;
export type PublicUserDto = StrictDto<Schemas['PublicUserDto']>;
export type AdminUserDto = StrictDto<Schemas['AdminUserDto']>;

export type CategoryDto = StrictDto<Schemas['CategoryDto']>;
export type TagDto = StrictDto<Schemas['TagDto']>;

export type RecipeCategoryRef = StrictDto<Schemas['RecipeCategoryRef']>;
export type RecipeTagRef = StrictDto<Schemas['RecipeTagRef']>;
export type RecipeAuthorRef = StrictDto<Schemas['RecipeAuthorRef']>;
export type ForkedFromRef = StrictDto<Schemas['ForkedFromRef']>;
export type RecipeIngredientDto = StrictDto<Schemas['RecipeIngredientDto']>;
export type RecipeStepDto = StrictDto<Schemas['RecipeStepDto']>;

export type RecipeSummaryDto = Omit<
  StrictDto<Schemas['RecipeSummaryDto']>,
  'category' | 'tags' | 'author'
> & {
  category: RecipeCategoryRef;
  tags: RecipeTagRef[];
  author: RecipeAuthorRef;
};

export type RecipeDetailDto = Omit<
  StrictDto<Schemas['RecipeDetailDto']>,
  'category' | 'tags' | 'author' | 'forkedFrom' | 'ingredients' | 'steps'
> & {
  category: RecipeCategoryRef;
  tags: RecipeTagRef[];
  author: RecipeAuthorRef;
  forkedFrom: ForkedFromRef | null;
  ingredients: RecipeIngredientDto[];
  steps: RecipeStepDto[];
};

export type PageResponse<T> = {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type StarStatusResponse = StrictDto<Schemas['StarStatusResponse']>;
export type RecipeImageResponse = StrictDto<Schemas['RecipeImageResponse']>;

export type RegisterRequest = Schemas['RegisterRequest'];
export type LoginRequest = Schemas['LoginRequest'];
export type UpdateProfileRequest = Schemas['UpdateProfileRequest'];
export type RecipeCreateUpdateRequest = Schemas['RecipeCreateUpdateRequest'];
export type RecipeIngredientRequest = Schemas['RecipeIngredientRequest'];
export type RecipeStepRequest = Schemas['RecipeStepRequest'];

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  fieldErrors?: Record<string, string>;
}
