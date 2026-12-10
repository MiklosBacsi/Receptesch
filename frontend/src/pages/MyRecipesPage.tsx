import { BookOpen, PlusCircle } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { apiClient, isApiError, unwrap } from '../api/client';
import type { PageResponse, RecipeSummaryDto, StarStatusResponse } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Pagination } from '../components/Pagination';
import { RecipeCard } from '../components/RecipeCard';

export function MyRecipesPage() {
  const { user, status } = useAuth();
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<RecipeSummaryDto> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [starBusyId, setStarBusyId] = useState<number | null>(null);

  const load = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    setError(null);
    try {
      const result = await apiClient.GET('/api/recipes', {
        params: {
          query: {
            authorId: user.id,
            sort: 'NEWEST',
            page,
            size: 12,
          },
        },
      });
      setData(unwrap<PageResponse<RecipeSummaryDto>>(result));
    } catch (err) {
      setError(isApiError(err) ? err.detail : 'Nem sikerült betölteni a saját receptjeidet.');
    } finally {
      setLoading(false);
    }
  }, [user, page]);

  useEffect(() => {
    if (status === 'authenticated') {
      void load();
    }
  }, [status, load]);

  if (status === 'loading') {
    return <div className="state-box">Betöltés...</div>;
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: '/my-recipes' }} />;
  }

  const handleToggleStar = async (recipe: RecipeSummaryDto) => {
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
            <BookOpen size={24} className="accent-icon" /> Saját receptjeim
          </h1>
          <p className="muted-sm">Az általad létrehozott és lemásolt receptek kezelése.</p>
        </div>
        <Link to="/recipes/new" className="btn btn-primary btn-sm">
          <PlusCircle size={15} /> Új recept
        </Link>
      </section>

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <div className="state-box">Saját receptek betöltése...</div>
      ) : data && data.items.length > 0 ? (
        <>
          <div className="recipe-grid">
            {data.items.map((recipe) => (
              <RecipeCard
                key={recipe.id}
                recipe={recipe}
                onToggleStar={handleToggleStar}
                starPending={starBusyId === recipe.id}
              />
            ))}
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      ) : (
        <div className="state-box">
          <p>Még nem készítettél saját receptet.</p>
          <Link to="/recipes/new" className="btn btn-primary btn-sm">
            <PlusCircle size={15} /> Első recept létrehozása
          </Link>
        </div>
      )}
    </div>
  );
}
