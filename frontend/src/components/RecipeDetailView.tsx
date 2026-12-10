import {
  Clock,
  GitFork,
  Pencil,
  Star,
  Trash2,
  User as UserIcon,
  UtensilsCrossed,
} from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { apiClient, isApiError, unwrap, unwrapVoid } from '../api/client';
import type { RecipeDetailDto, StarStatusResponse } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { DIFFICULTY_LABELS, formatDateHu, formatDuration } from '../utils/labels';
import { scaleIngredients } from '../utils/portionCalculator';
import { PortionCalculator } from './PortionCalculator';
import { ShoppingListModal } from './ShoppingListModal';

interface RecipeDetailViewProps {
  recipe: RecipeDetailDto;
  onRecipeUpdated?: (updated: RecipeDetailDto) => void;
  onRecipeDeleted?: () => void;
}

export function RecipeDetailView({
  recipe,
  onRecipeUpdated,
  onRecipeDeleted,
}: RecipeDetailViewProps) {
  const { user, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [targetServings, setTargetServings] = useState(recipe.baseServings);
  const [shoppingOpen, setShoppingOpen] = useState(false);
  const [starBusy, setStarBusy] = useState(false);
  const [forkBusy, setForkBusy] = useState(false);
  const [deleteBusy, setDeleteBusy] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);

  useEffect(() => {
    setTargetServings(recipe.baseServings);
    setActionError(null);
  }, [recipe.id, recipe.baseServings]);

  const scaledIngredients = useMemo(
    () => scaleIngredients(recipe.ingredients, recipe.baseServings, targetServings),
    [recipe.ingredients, recipe.baseServings, targetServings],
  );

  const canModify = Boolean(user && (isAdmin || user.id === recipe.author.id));

  const handleToggleStar = async () => {
    if (!user) {
      navigate('/login', { state: { from: `/recipes/${recipe.id}` } });
      return;
    }
    setStarBusy(true);
    setActionError(null);
    try {
      const result = recipe.starredByMe
        ? await apiClient.DELETE('/api/recipes/{id}/star', { params: { path: { id: recipe.id } } })
        : await apiClient.POST('/api/recipes/{id}/star', { params: { path: { id: recipe.id } } });
      const data = unwrap<StarStatusResponse>(result);
      onRecipeUpdated?.({
        ...recipe,
        starredByMe: data.starred,
        starCount: data.starCount,
      });
    } catch (err) {
      setActionError(isApiError(err) ? err.detail : 'Nem sikerült módosítani a csillagozást.');
    } finally {
      setStarBusy(false);
    }
  };

  const handleFork = async () => {
    if (!user) {
      navigate('/login', { state: { from: `/recipes/${recipe.id}` } });
      return;
    }
    setForkBusy(true);
    setActionError(null);
    try {
      const result = await apiClient.POST('/api/recipes/{id}/fork', {
        params: { path: { id: recipe.id } },
      });
      const forked = unwrap<RecipeDetailDto>(result);
      navigate(`/recipes/${forked.id}`);
    } catch (err) {
      setActionError(isApiError(err) ? err.detail : 'Nem sikerült lemásolni a receptet.');
    } finally {
      setForkBusy(false);
    }
  };

  const handleDelete = async () => {
    if (!window.confirm(`Biztosan törlöd a(z) "${recipe.title}" receptet?`)) return;
    setDeleteBusy(true);
    setActionError(null);
    try {
      const result = await apiClient.DELETE('/api/recipes/{id}', {
        params: { path: { id: recipe.id } },
      });
      unwrapVoid(result);
      if (onRecipeDeleted) {
        onRecipeDeleted();
      } else {
        navigate('/');
      }
    } catch (err) {
      setActionError(isApiError(err) ? err.detail : 'Nem sikerült törölni a receptet.');
    } finally {
      setDeleteBusy(false);
    }
  };

  return (
    <div className="detail-stack">
      {actionError && <div className="alert alert-error">{actionError}</div>}

      <section className="card hero-card">
        <div className="hero-media">
          {recipe.imageUrl ? (
            <img src={recipe.imageUrl} alt={recipe.title} />
          ) : (
            <div className="recipe-card-placeholder hero-placeholder">
              <UtensilsCrossed size={44} />
              <span>{recipe.category.name}</span>
            </div>
          )}
        </div>

        <div className="hero-content">
          <div className="hero-badges">
            <span className="pill pill-accent">{recipe.category.name}</span>
            <span className={`diff-pill diff-${recipe.difficulty.toLowerCase()}`}>
              {DIFFICULTY_LABELS[recipe.difficulty]}
            </span>
          </div>

          <h1 className="hero-title">{recipe.title}</h1>

          {recipe.forkedFrom && (
            <div className="fork-banner">
              <GitFork size={14} />
              <span>
                Eredeti recept:{' '}
                <Link to={`/recipes/${recipe.forkedFrom.id}`}>{recipe.forkedFrom.title}</Link> (
                {recipe.forkedFrom.authorDisplayName})
              </span>
            </div>
          )}

          {recipe.description && <p className="hero-desc">{recipe.description}</p>}

          <div className="hero-stats">
            <div className="stat-box">
              <Clock size={16} />
              <div>
                <small>Előkészítés</small>
                <strong>{formatDuration(recipe.prepTimeMin)}</strong>
              </div>
            </div>
            <div className="stat-box">
              <Clock size={16} />
              <div>
                <small>Főzés / sütés</small>
                <strong>{formatDuration(recipe.cookTimeMin)}</strong>
              </div>
            </div>
            <div className="stat-box">
              <Clock size={16} />
              <div>
                <small>Összesen</small>
                <strong>{formatDuration(recipe.totalTimeMin)}</strong>
              </div>
            </div>
          </div>

          {recipe.tags.length > 0 && (
            <div className="tag-row">
              {recipe.tags.map((tag) => (
                <span key={tag.id} className="tag-chip">
                  #{tag.name}
                </span>
              ))}
            </div>
          )}

          <div className="hero-author">
            <UserIcon size={14} />
            <span>
              <strong>{recipe.author.displayName}</strong> (@{recipe.author.username}) ·{' '}
              {formatDateHu(recipe.createdAt)}
            </span>
          </div>

          <div className="hero-actions">
            <button
              type="button"
              className={`btn ${recipe.starredByMe ? 'btn-primary' : 'btn-outline'}`}
              disabled={starBusy}
              onClick={handleToggleStar}
            >
              <Star size={15} fill={recipe.starredByMe ? 'currentColor' : 'none'} />
              {recipe.starredByMe ? 'Csillagozva' : 'Csillagozás'} ({recipe.starCount})
            </button>

            {user && (
              <button
                type="button"
                className="btn btn-outline"
                disabled={forkBusy}
                onClick={handleFork}
              >
                <GitFork size={15} /> {forkBusy ? 'Másolás...' : 'Saját verzió készítése'}
              </button>
            )}

            {canModify && (
              <>
                <Link to={`/recipes/${recipe.id}/edit`} className="btn btn-outline">
                  <Pencil size={15} /> Szerkesztés
                </Link>
                <button
                  type="button"
                  className="btn btn-danger"
                  disabled={deleteBusy}
                  onClick={handleDelete}
                >
                  <Trash2 size={15} /> {deleteBusy ? 'Törlés...' : 'Törlés'}
                </button>
              </>
            )}
          </div>
        </div>
      </section>

      <div className="detail-grid">
        <PortionCalculator
          baseServings={recipe.baseServings}
          targetServings={targetServings}
          onChangeTarget={setTargetServings}
          ingredients={scaledIngredients}
          onOpenShoppingList={() => setShoppingOpen(true)}
        />

        <section className="card">
          <h2 className="section-title">Elkészítés lépései</h2>
          {recipe.steps.length === 0 ? (
            <p className="muted-sm">Ehhez a recepthez még nem adtak meg részletes lépéseket.</p>
          ) : (
            <ol className="step-preview-list">
              {recipe.steps.map((step) => (
                <li key={step.stepNumber} className="step-preview-item">
                  <div className="step-preview-head">
                    <strong>
                      #{step.stepNumber}. {step.title}
                    </strong>
                    {step.durationMin > 0 && (
                      <span className="duration-pill">
                        <Clock size={12} /> {step.durationMin} perc
                      </span>
                    )}
                  </div>
                  {step.description && <p className="muted-sm">{step.description}</p>}
                  {step.dependsOn.length > 0 && (
                    <small className="dep-note">
                      Előfeltétel: {step.dependsOn.map((d) => `#${d}`).join(', ')}
                    </small>
                  )}
                </li>
              ))}
            </ol>
          )}
        </section>
      </div>

      {shoppingOpen && (
        <ShoppingListModal
          recipeTitle={recipe.title}
          targetServings={targetServings}
          ingredients={scaledIngredients}
          onClose={() => setShoppingOpen(false)}
        />
      )}
    </div>
  );
}
