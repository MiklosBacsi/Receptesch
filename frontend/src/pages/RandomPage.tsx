import { Dices, RefreshCw } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { apiClient, isApiError, unwrap } from '../api/client';
import type { CategoryDto, Difficulty, RecipeDetailDto } from '../api/types';
import { RecipeDetailView } from '../components/RecipeDetailView';
import { DIFFICULTY_LABELS } from '../utils/labels';

export function RandomPage() {
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [categoryId, setCategoryId] = useState('');
  const [difficulty, setDifficulty] = useState<Difficulty | ''>('');
  const [maxTotalTime, setMaxTotalTime] = useState('');

  const [recipe, setRecipe] = useState<RecipeDetailDto | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiClient
      .GET('/api/categories')
      .then((res) => setCategories(unwrap<CategoryDto[]>(res)))
      .catch((err) => console.error(err));
  }, []);

  const rollRandom = useCallback(
    async (excludeId?: number) => {
      setLoading(true);
      setError(null);
      try {
        const result = await apiClient.GET('/api/recipes/random', {
          params: {
            query: {
              categoryId: categoryId ? Number(categoryId) : undefined,
              difficulty: difficulty || undefined,
              maxTotalTimeMin: maxTotalTime ? Number(maxTotalTime) : undefined,
              excludeId,
            },
          },
        });
        setRecipe(unwrap<RecipeDetailDto>(result));
      } catch (err) {
        setRecipe(null);
        setError(
          isApiError(err) && err.status === 404
            ? 'Nincs a szűrésnek megfelelő recept. Próbáld meg lazítani a szűrőket!'
            : isApiError(err)
              ? err.detail
              : 'Nem sikerült véletlen receptet választani.',
        );
      } finally {
        setLoading(false);
      }
    },
    [categoryId, difficulty, maxTotalTime],
  );

  useEffect(() => {
    void rollRandom();
  }, [rollRandom]);

  return (
    <div className="page-stack">
      <section className="page-head">
        <div>
          <h1 className="icon-heading">
            <Dices size={24} className="accent-icon" /> Véletlen recept
          </h1>
          <p className="muted-sm">
            Nem tudod, mit főzz ma? Szűkítsd opcionálisan, és dobj egy újat!
          </p>
        </div>

        <button
          type="button"
          className="btn btn-primary"
          disabled={loading}
          onClick={() => void rollRandom(recipe?.id)}
        >
          <RefreshCw size={15} /> Új véletlen recept
        </button>
      </section>

      <section className="card filter-panel">
        <div className="random-filter-grid">
          <select
            value={categoryId}
            onChange={(e) => setCategoryId(e.target.value)}
            aria-label="Kategória"
          >
            <option value="">Minden kategória</option>
            {categories.map((cat) => (
              <option key={cat.id} value={cat.id}>
                {cat.name}
              </option>
            ))}
          </select>

          <select
            value={difficulty}
            onChange={(e) => setDifficulty(e.target.value as Difficulty | '')}
            aria-label="Nehézség"
          >
            <option value="">Minden nehézség</option>
            {(['EASY', 'MEDIUM', 'HARD'] as Difficulty[]).map((diff) => (
              <option key={diff} value={diff}>
                {DIFFICULTY_LABELS[diff]}
              </option>
            ))}
          </select>

          <input
            type="number"
            min={5}
            max={1440}
            value={maxTotalTime}
            onChange={(e) => setMaxTotalTime(e.target.value)}
            placeholder="Max. idő (perc)"
            aria-label="Maximum idő percben"
          />
        </div>
      </section>

      {loading ? (
        <div className="state-box">Véletlen recept sorsolása...</div>
      ) : error ? (
        <div className="state-box">
          <p>{error}</p>
        </div>
      ) : recipe ? (
        <RecipeDetailView
          recipe={recipe}
          onRecipeUpdated={setRecipe}
          onRecipeDeleted={() => void rollRandom()}
        />
      ) : null}
    </div>
  );
}
