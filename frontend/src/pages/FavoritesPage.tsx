import { Heart, RotateCcw, Search } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { apiClient, isApiError, unwrap } from '../api/client';
import type {
  CategoryDto,
  Difficulty,
  PageResponse,
  RecipeSummaryDto,
  StarStatusResponse,
} from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Pagination } from '../components/Pagination';
import { RecipeCard } from '../components/RecipeCard';
import { DIFFICULTY_LABELS } from '../utils/labels';

export function FavoritesPage() {
  const { user, status } = useAuth();
  const [categories, setCategories] = useState<CategoryDto[]>([]);

  const [searchInput, setSearchInput] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [difficulty, setDifficulty] = useState<Difficulty | ''>('');
  const [page, setPage] = useState(0);

  const [data, setData] = useState<PageResponse<RecipeSummaryDto> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [starBusyId, setStarBusyId] = useState<number | null>(null);

  useEffect(() => {
    const t = window.setTimeout(() => {
      setDebouncedQuery(searchInput.trim());
      setPage(0);
    }, 250);
    return () => window.clearTimeout(t);
  }, [searchInput]);

  useEffect(() => {
    apiClient
      .GET('/api/categories')
      .then((res) => setCategories(unwrap<CategoryDto[]>(res)))
      .catch((err) => console.error(err));
  }, []);

  const loadFavorites = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    setError(null);
    try {
      const result = await apiClient.GET('/api/recipes', {
        params: {
          query: {
            q: debouncedQuery || undefined,
            categoryId: categoryId ? Number(categoryId) : undefined,
            difficulty: difficulty || undefined,
            starredOnly: true,
            sort: 'NEWEST',
            page,
            size: 12,
          },
        },
      });
      setData(unwrap<PageResponse<RecipeSummaryDto>>(result));
    } catch (err) {
      setError(isApiError(err) ? err.detail : 'Nem sikerült betölteni a kedvenceket.');
    } finally {
      setLoading(false);
    }
  }, [user, debouncedQuery, categoryId, difficulty, page]);

  useEffect(() => {
    if (status === 'authenticated') {
      void loadFavorites();
    }
  }, [status, loadFavorites]);

  if (status === 'loading') {
    return <div className="state-box">Betöltés...</div>;
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: '/favorites' }} />;
  }

  const handleUnstar = async (recipe: RecipeSummaryDto) => {
    setStarBusyId(recipe.id);
    try {
      const result = await apiClient.DELETE('/api/recipes/{id}/star', {
        params: { path: { id: recipe.id } },
      });
      unwrap<StarStatusResponse>(result);
      setData((prev) =>
        prev
          ? {
              ...prev,
              totalElements: Math.max(0, prev.totalElements - 1),
              items: prev.items.filter((item) => item.id !== recipe.id),
            }
          : prev,
      );
    } finally {
      setStarBusyId(null);
    }
  };

  const hasFilters = Boolean(searchInput || categoryId || difficulty);

  return (
    <div className="page-stack">
      <section className="page-head">
        <div>
          <h1 className="icon-heading">
            <Heart size={24} className="accent-icon" /> Kedvenc receptjeim
          </h1>
          <p className="muted-sm">A csillagozott receptjeid egy helyen, kereshetően és szűrhetően.</p>
        </div>
        {data && <span className="count-pill">{data.totalElements} kedvenc</span>}
      </section>

      <section className="card filter-panel">
        <div className="favorites-filter-grid">
          <label className="search-input-wrap">
            <Search size={16} />
            <input
              type="search"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Keresés a kedvencek között..."
            />
          </label>

          <select
            value={categoryId}
            onChange={(e) => {
              setCategoryId(e.target.value);
              setPage(0);
            }}
            aria-label="Kategória"
          >
            <option value="">Minden kategória</option>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>

          <select
            value={difficulty}
            onChange={(e) => {
              setDifficulty(e.target.value as Difficulty | '');
              setPage(0);
            }}
            aria-label="Nehézség"
          >
            <option value="">Minden nehézség</option>
            {(['EASY', 'MEDIUM', 'HARD'] as Difficulty[]).map((d) => (
              <option key={d} value={d}>
                {DIFFICULTY_LABELS[d]}
              </option>
            ))}
          </select>

          {hasFilters && (
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => {
                setSearchInput('');
                setDebouncedQuery('');
                setCategoryId('');
                setDifficulty('');
                setPage(0);
              }}
            >
              <RotateCcw size={13} /> Szűrők törlése
            </button>
          )}
        </div>
      </section>

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <div className="state-box">Kedvencek betöltése...</div>
      ) : data && data.items.length > 0 ? (
        <>
          <div className="recipe-grid">
            {data.items.map((recipe) => (
              <RecipeCard
                key={recipe.id}
                recipe={recipe}
                onToggleStar={handleUnstar}
                starPending={starBusyId === recipe.id}
              />
            ))}
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      ) : (
        <div className="state-box">
          <p>
            {hasFilters
              ? 'Nincs a szűrésnek megfelelő kedvenc recepted.'
              : 'Még nem csillagoztál egyetlen receptet sem.'}
          </p>
          <Link to="/" className="btn btn-outline btn-sm">
            Receptek böngészése
          </Link>
        </div>
      )}
    </div>
  );
}
