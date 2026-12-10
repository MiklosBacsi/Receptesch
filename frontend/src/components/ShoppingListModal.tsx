import { Check, Copy, X } from 'lucide-react';
import { useMemo, useState } from 'react';
import type { ScaledIngredient } from '../utils/portionCalculator';
import {
  buildShoppingListText,
  formatIngredientLine,
  type ShoppingListFormat,
} from '../utils/shoppingList';

interface ShoppingListModalProps {
  recipeTitle: string;
  targetServings: number;
  ingredients: ScaledIngredient[];
  onClose: () => void;
}

export function ShoppingListModal({
  recipeTitle,
  targetServings,
  ingredients,
  onClose,
}: ShoppingListModalProps) {
  const [excludedIds, setExcludedIds] = useState<Set<number>>(() => new Set());
  const [format, setFormat] = useState<ShoppingListFormat>('markdown');
  const [copied, setCopied] = useState(false);

  const toggleItem = (id: number) => {
    setExcludedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  };

  const exportedText = useMemo(
    () => buildShoppingListText(recipeTitle, targetServings, ingredients, excludedIds, format),
    [recipeTitle, targetServings, ingredients, excludedIds, format],
  );

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(exportedText);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard fallback ignored if blocked by browser permissions
    }
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Bevásárlólista">
      <div className="modal-card">
        <div className="card-header-row">
          <div>
            <h2 className="section-title">Bevásárlólista ({targetServings} adag)</h2>
            <p className="muted-sm">Pipáld ki, ami már megvan otthon, hogy kimaradjon a listából.</p>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Bezárás">
            <X size={16} />
          </button>
        </div>

        <div className="shopping-checks">
          {ingredients.map((item) => {
            const alreadyOwned = excludedIds.has(item.id);
            return (
              <label key={item.id} className={`shopping-check-row ${alreadyOwned ? 'owned' : ''}`}>
                <input
                  type="checkbox"
                  checked={!alreadyOwned}
                  onChange={() => toggleItem(item.id)}
                />
                <span>{formatIngredientLine(item)}</span>
              </label>
            );
          })}
        </div>

        <div className="modal-format-row">
          <div className="segmented-control">
            <button
              type="button"
              className={format === 'markdown' ? 'seg-active' : ''}
              onClick={() => setFormat('markdown')}
            >
              Markdown
            </button>
            <button
              type="button"
              className={format === 'plain' ? 'seg-active' : ''}
              onClick={() => setFormat('plain')}
            >
              Egyszerű szöveg
            </button>
          </div>

          <button type="button" className="btn btn-primary btn-sm" onClick={handleCopy}>
            {copied ? (
              <>
                <Check size={14} /> Másolva!
              </>
            ) : (
              <>
                <Copy size={14} /> Másolás vágólapra
              </>
            )}
          </button>
        </div>

        <pre className="shopping-preview">{exportedText}</pre>
      </div>
    </div>
  );
}
