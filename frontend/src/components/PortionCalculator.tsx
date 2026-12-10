import { Minus, Plus, RotateCcw, ShoppingCart } from 'lucide-react';
import type { ScaledIngredient } from '../utils/portionCalculator';

interface PortionCalculatorProps {
  baseServings: number;
  targetServings: number;
  onChangeTarget: (next: number) => void;
  ingredients: ScaledIngredient[];
  onOpenShoppingList: () => void;
}

export function PortionCalculator({
  baseServings,
  targetServings,
  onChangeTarget,
  ingredients,
  onOpenShoppingList,
}: PortionCalculatorProps) {
  const isModified = targetServings !== baseServings;

  const setClamped = (value: number) => {
    const safe = Math.max(1, Math.min(99, Math.round(value) || 1));
    onChangeTarget(safe);
  };

  return (
    <section className="card">
      <div className="card-header-row">
        <div>
          <h2 className="section-title">Hozzávalók &amp; Adag kalkulátor</h2>
          <p className="muted-sm">
            Alaprecept: <strong>{baseServings} adag</strong>
            {isModified && (
              <>
                {' '}
                → átszámolva <strong>{targetServings} adagra</strong>
              </>
            )}
          </p>
        </div>

        <button type="button" className="btn btn-outline btn-sm" onClick={onOpenShoppingList}>
          <ShoppingCart size={15} /> Bevásárlólista
        </button>
      </div>

      <div className="portion-bar">
        <span className="portion-label">Hány főre főzöl?</span>
        <div className="portion-stepper">
          <button
            type="button"
            className="icon-btn"
            disabled={targetServings <= 1}
            onClick={() => setClamped(targetServings - 1)}
            aria-label="Kevesebb adag"
          >
            <Minus size={15} />
          </button>
          <input
            type="number"
            min={1}
            max={99}
            className="portion-input"
            value={targetServings}
            onChange={(e) => setClamped(Number(e.target.value))}
            aria-label="Cél adagszám"
          />
          <button
            type="button"
            className="icon-btn"
            disabled={targetServings >= 99}
            onClick={() => setClamped(targetServings + 1)}
            aria-label="Több adag"
          >
            <Plus size={15} />
          </button>
          <span className="portion-unit">adag</span>
        </div>

        {isModified && (
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={() => onChangeTarget(baseServings)}
          >
            <RotateCcw size={13} /> Alap ({baseServings})
          </button>
        )}
      </div>

      <ul className="ingredient-list">
        {ingredients.map((item) => (
          <li key={item.id} className="ingredient-row">
            <div className="ingredient-qty">
              {item.formattedAmount ? (
                <>
                  <strong>{item.formattedAmount}</strong> {item.unitLabel}
                </>
              ) : (
                <span className="muted-sm">{item.unitLabel}</span>
              )}
            </div>
            <div className="ingredient-name">
              <span>{item.name}</span>
              {item.note && <span className="ingredient-note">({item.note})</span>}
              {!item.scalable && <span className="badge-subtle">nem skálázódik</span>}
            </div>
          </li>
        ))}
      </ul>
    </section>
  );
}
