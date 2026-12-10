import { Filter, RotateCcw, Search } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { apiClient, isApiError, unwrap } from '../api/client';
import type {
  CategoryDto,
  Difficulty,
  PageResponse,
  RecipeSort,
  RecipeSummaryDto,
  StarStatusResponse,
  TagDto,
  TagMatchMode,
} from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Pagination } from '../components/Pagination';
import { RecipeCard } from '../components/RecipeCard';
import { DIFFICULTY_LABELS, SORT_LABELS } from '../utils/labels';

export function HomePage() {
  const { user } = useAuth();

  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [tags, setTags] = useState<TagDto[]>([]);

  const [searchInput, setSearchInput] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [categoryId, setCategoryId] = useState<string>('');
  const [selectedTagIds, setSelectedTagIds] = useState<number[]>([]);
  const [tagMode, setTagMode] = useState<TagMatchMode>('AND');
  const [difficulty, setDifficulty] = useState<Difficulty | ''>('');
  const [maxTotalTime, setMaxTotalTime] = useState<string>('');
  const [sort, setSort] = useState<RecipeSort>('NEWEST');
  const [page, setPage] = useState(0);

  const [data, setData] = useState<PageResponse<RecipeSummaryDto> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [starBusyId, setStarBusyId] = useState<number | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQuery(searchInput.trim());
      setPage(0);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => {
    Promise.all([apiClient.GET('/api/categories'), apiClient.GET('/api/tags')])
      .then(([catRes, tagRes]) => {
        setCategories(unwrap<CategoryDto[]>(catRes));
        setTags(unwrap<TagDto[]>(tagRes));
      })
      .catch((err) => console.error('Failed to load taxonomy', err));
  }, []);

  const fetchRecipes = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const result = await apiClient.GET('/api/recipes', {
        params: {
          query: {
            q: debouncedQuery || undefined,
            categoryId: categoryId ? Number(categoryId) : undefined,
            tagIds: selectedTagIds.length > 0 ? selectedTagIds : undefined,
            tagMode,
            difficulty: difficulty || undefined,
            maxTotalTimeMin: maxTotalTime ? Number(maxTotalTime) : undefined,
            sort,
            page,
            size: 12,
          },
        },
      });
      setData(unwrap<PageResponse<RecipeSummaryDto>>(result));
    } catch (err) {
      setError(isApiError(err) ? err.detail : 'Nem sikerült betölteni a recepteket.');
    } finally {
      setLoading(false);
    }
  }, [debouncedQuery, categoryId, selectedTagIds, tagMode, difficulty, maxTotalTime, sort, page]);

  useEffect(() => {
    void fetchRecipes();
  }, [fetchRecipes]);

  const toggleTag = (id: number) => {
    setPage(0);
    setSelectedTagIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    );
  };

  const resetFilters = () => {
    setSearchInput('');
    setDebouncedQuery('');
    setCategoryId('');
    setSelectedTagIds([]);
    setTagMode('AND');
    setDifficulty('');
    setMaxTotalTime('');
    setSort('NEWEST');
    setPage(0);
  };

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
    } catch (err) {
      console.error(err);
    } finally {
      setStarBusyId(null);
    }
  };

  const hasActiveFilters = Boolean(
    searchInput || categoryId || selectedTagIds.length > 0 || difficulty || maxTotalTime,
  );

  return (
    <div className="page-stack">
      <section className="page-head">
        <div>
          <h1>Receptek felfedezése</h1>
          <p className="muted-sm">
            Keress név vagy hozzávaló alapján, szűrj kategóriára, címkékre és elkészítési időre.
          </p>
        </div>
        {data && <span className="count-pill">{data.totalElements} találat</span>}
      </section>

      <section className="card filter-panel">
        <div className="filter-grid">
          <label className="search-input-wrap">
            <Search size={16} />
            <input
              type="search"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Keresés receptnév vagy hozzávaló alapján..."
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
            {categories.map((cat) => (
              <option key={cat.id} value={cat.id}>
                {cat.name} ({cat.recipeCount})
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
            onChange={(e) => {
              setMaxTotalTime(e.target.value);
              setPage(0);
            }}
            placeholder="Max. idő (perc)"
            aria-label="Maximum elkészítési idő percben"
          />

          <select
            value={sort}
            onChange={(e) => {
              setSort(e.target.value as RecipeSort);
              setPage(0);
            }}
            aria-label="Rendezés"
          >
            {(['NEWEST', 'MOST_STARRED', 'FASTEST', 'TITLE_ASC'] as RecipeSort[]).map((s) => (
              <option key={s} value={s}>
                {SORT_LABELS[s]}
              </option>
            ))}
          </select>
        </div>

        {tags.length > 0 && (
          <div className="tag-filter-row">
            <span className="filter-label">
              <Filter size={13} /> Címkék:
            </span>
            <div className="tag-chip-list">
              {tags.map((tag) => {
                const selected = selectedTagIds.includes(tag.id);
                return (
                  <button
                    key={tag.id}
                    type="button"
                    className={`filter-chip ${selected ? 'selected' : ''}`}
                    onClick={() => toggleTag(tag.id)}
                  >
                    #{tag.name}
                  </button>
                );
              })}
            </div>

            {selectedTagIds.length > 1 && (
              <div className="segmented-control seg-sm">
                <button
                  type="button"
                  className={tagMode === 'AND' ? 'seg-active' : ''}
                  onClick={() => {
                    setTagMode('AND');
                    setPage(0);
                  }}
                >
                  Mind (ÉS)
                </button>
                <button
                  type="button"
                  className={tagMode === 'OR' ? 'seg-active' : ''}
                  onClick={() => {
                    setTagMode('OR');
                    setPage(0);
                  }}
                >
                  Bármelyik (VAGY)
                </button>
              </div>
            )}

            {hasActiveFilters && (
              <button type="button" className="btn btn-ghost btn-sm" onClick={resetFilters}>
                <RotateCcw size={13} /> Szűrők törlése
              </button>
            )}
          </div>
        )}
      </section>

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <div className="state-box">Receptek betöltése...</div>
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
        <div className="state-box">
          <p>Nincs a keresési feltételeknek megfelelő recept.</p>
          {hasActiveFilters && (
            <button type="button" className="btn btn-outline btn-sm" onClick={resetFilters}>
              Szűrők törlése
            </button>
          )}
        </div>
      )}
    </div>
  );
}
