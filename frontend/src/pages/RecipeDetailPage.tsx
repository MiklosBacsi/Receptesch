import { ArrowLeft } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { apiClient, isApiError, unwrap } from '../api/client';
import type { RecipeDetailDto } from '../api/types';
import { RecipeDetailView } from '../components/RecipeDetailView';

export function RecipeDetailPage() {
  const { id } = useParams();
  const numericId = Number(id);

  const [recipe, setRecipe] = useState<RecipeDetailDto | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!Number.isFinite(numericId) || numericId <= 0) {
      setError('Érvénytelen recept azonosító.');
      setLoading(false);
      return;
    }

    setLoading(true);
    setError(null);
    apiClient
      .GET('/api/recipes/{id}', { params: { path: { id: numericId } } })
      .then((res) => setRecipe(unwrap<RecipeDetailDto>(res)))
      .catch((err) => setError(isApiError(err) ? err.detail : 'A recept nem tölthető be.'))
      .finally(() => setLoading(false));
  }, [numericId]);

  return (
    <div className="page-stack">
      <div>
        <Link to="/" className="back-link">
          <ArrowLeft size={15} /> Vissza a receptekhez
        </Link>
      </div>

      {loading ? (
        <div className="state-box">Recept betöltése...</div>
      ) : error ? (
        <div className="alert alert-error">{error}</div>
      ) : recipe ? (
        <RecipeDetailView recipe={recipe} onRecipeUpdated={setRecipe} />
      ) : null}
    </div>
  );
}
