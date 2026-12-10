import { Clock } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { apiClient, isApiError, unwrap } from '../api/client';
import type { PageResponse, RecipeSummaryDto, StarStatusResponse } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Pagination } from '../components/Pagination';
import { RecipeCard } from '../components/RecipeCard';

export function RecentPage() {
  const { user } = useAuth();
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<RecipeSummaryDto> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [starBusyId, setStarBusyId] = useState<number | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const result = await apiClient.GET('/api/recipes/recent', {
        params: { query: { page, size: 12 } },
      });
      setData(unwrap<PageResponse<RecipeSummaryDto>>(result));
    } catch (err) {
      setError(isApiError(err) ? err.detail : 'Nem sikerült betölteni a legfrissebb recepteket.');
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    void load();
  }, [load]);

  const handleToggleStar = async (recipe: RecipeSummaryDto) => {
    if (!user) return;
    setStarBusyId(recipe.id);
    try {
      const result = recipe.starredByMe
        ? await apiClient.DELETE('/api/recipes/{id}/star', { params: { path: { id: recipe.id } } })
        : await apiClient.POST('/api/recipes/{id}/star', { params: { path: { id: recipe.id } } });
      const updated = unwrap<StarStatusResponse>(result);
      setData((prev) =>
        prev
          ? {
              ...prev,
              items: prev.items.map((item) =>
                item.id === recipe.id
                  ? { ...item, starredByMe: updated.starred, starCount: updated.starCount }
                  : item,
              ),
            }
          : prev,
      );
    } finally {
      setStarBusyId(null);
    }
  };

  return (
    <div className="page-stack">
      <section className="page-head">
        <div>
          <h1 className="icon-heading">
            <Clock size={24} className="accent-icon" /> Legfrissebbek
          </h1>
          <p className="muted-sm">A legutóbb hozzáadott receptek időrendben.</p>
        </div>
      </section>

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <div className="state-box">Legfrissebb receptek betöltése...</div>
      ) : data && data.items.length > 0 ? (
        <>
          <div className="recipe-grid">
            {data.items.map((recipe) => (
              <RecipeCard
                key={recipe.id}
                recipe={recipe}
                onToggleStar={user ? handleToggleStar : undefined}
                starPending={starBusyId === recipe.id}
              />
            ))}
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      ) : (
        <div className="state-box">Még nem töltöttek fel receptet.</div>
      )}
    </div>
  );
}
