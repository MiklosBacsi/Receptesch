import { Clock, GitBranch, Star, Users, UtensilsCrossed } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { RecipeSummaryDto } from '../api/types';
import { DIFFICULTY_LABELS, formatDuration } from '../utils/labels';

interface RecipeCardProps {
  recipe: RecipeSummaryDto;
  rank?: number;
  onToggleStar?: (recipe: RecipeSummaryDto) => void;
  starPending?: boolean;
}

export function RecipeCard({ recipe, rank, onToggleStar, starPending }: RecipeCardProps) {
  return (
    <article className="recipe-card">
      <Link to={`/recipes/${recipe.id}`} className="recipe-card-media">
        {recipe.imageUrl ? (
          <img src={recipe.imageUrl} alt={recipe.title} loading="lazy" />
        ) : (
          <div className="recipe-card-placeholder">
            <UtensilsCrossed size={32} />
            <span>{recipe.category.name}</span>
          </div>
        )}
        {rank !== undefined && <span className="rank-badge">#{rank}</span>}
        <span className="category-badge">{recipe.category.name}</span>
        {recipe.hasFlowchart && (
          <span className="flowchart-badge" title="Folyamatábrával és Főzés móddal">
            <GitBranch size={12} /> Folyamatábra
          </span>
        )}
      </Link>

      <div className="recipe-card-body">
        <div className="recipe-card-header">
          <Link to={`/recipes/${recipe.id}`} className="recipe-card-title">
            {recipe.title}
          </Link>
          <button
            type="button"
            className={`star-btn ${recipe.starredByMe ? 'starred' : ''}`}
            disabled={!onToggleStar || starPending}
            onClick={() => onToggleStar?.(recipe)}
            title={
              onToggleStar
                ? recipe.starredByMe
                  ? 'Csillag eltávolítása'
                  : 'Csillagozás'
                : 'Csillagozáshoz jelentkezz be'
            }
          >
            <Star size={14} fill={recipe.starredByMe ? 'currentColor' : 'none'} />
            <span>{recipe.starCount}</span>
          </button>
        </div>

        {recipe.description && <p className="recipe-card-desc">{recipe.description}</p>}

        <div className="recipe-meta-row">
          <span className="meta-item">
            <Clock size={13} /> {formatDuration(recipe.totalTimeMin)}
          </span>
          <span className="meta-item">
            <Users size={13} /> {recipe.baseServings} adag
          </span>
          <span className={`diff-pill diff-${recipe.difficulty.toLowerCase()}`}>
            {DIFFICULTY_LABELS[recipe.difficulty]}
          </span>
        </div>

        {recipe.tags.length > 0 && (
          <div className="tag-row">
            {recipe.tags.slice(0, 4).map((tag) => (
              <span key={tag.id} className="tag-chip">
                #{tag.name}
              </span>
            ))}
            {recipe.tags.length > 4 && (
              <span className="tag-chip">+{recipe.tags.length - 4}</span>
            )}
          </div>
        )}

        <div className="recipe-card-footer">
          <span className="author-label">Szerző: {recipe.author.displayName}</span>
        </div>
      </div>
    </article>
  );
}
