import {
  BellRing,
  CheckCircle2,
  CheckSquare,
  Circle,
  Clock,
  GitBranch,
  RotateCcw,
  X,
} from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import type { RecipeStepDto } from '../api/types';
import {
  getStepCookStatus,
  stepsToMermaid,
  type DiagramDirection,
} from '../utils/mermaidGraph';
import { MermaidRenderer } from './MermaidRenderer';
import { StepTimer } from './StepTimer';

interface CookModePanelProps {
  recipeId: number;
  steps: RecipeStepDto[];
}

function loadSavedProgress(recipeId: number, validNumbers: Set<number>): Set<number> {
  try {
    const raw = window.localStorage.getItem(`receptesch:cook:${recipeId}`);
    if (!raw) return new Set();
    const parsed = JSON.parse(raw) as unknown;
    if (!Array.isArray(parsed)) return new Set();
    return new Set(parsed.filter((n): n is number => typeof n === 'number' && validNumbers.has(n)));
  } catch {
    return new Set();
  }
}

export function CookModePanel({ recipeId, steps }: CookModePanelProps) {
  const validNumbers = useMemo(() => new Set(steps.map((s) => s.stepNumber)), [steps]);

  const [cookMode, setCookMode] = useState(true);
  const [direction, setDirection] = useState<DiagramDirection>('TD');
  const [completedSteps, setCompletedSteps] = useState<Set<number>>(() =>
    loadSavedProgress(recipeId, validNumbers),
  );
  const [timerToast, setTimerToast] = useState<string | null>(null);

  useEffect(() => {
    setCompletedSteps(loadSavedProgress(recipeId, validNumbers));
    setTimerToast(null);
  }, [recipeId, validNumbers]);

  useEffect(() => {
    try {
      window.localStorage.setItem(
        `receptesch:cook:${recipeId}`,
        JSON.stringify(Array.from(completedSteps)),
      );
    } catch {
      // Ignore storage quota issues
    }
  }, [recipeId, completedSteps]);

  const toggleStep = useCallback((stepNumber: number) => {
    setCompletedSteps((prev) => {
      const next = new Set(prev);
      if (next.has(stepNumber)) {
        next.delete(stepNumber);
      } else {
        next.add(stepNumber);
      }
      return next;
    });
  }, []);

  const mermaidCode = useMemo(
    () =>
      stepsToMermaid(steps, {
        direction,
        completedSteps: cookMode ? completedSteps : undefined,
      }),
    [steps, direction, cookMode, completedSteps],
  );

  const doneCount = steps.filter((s) => completedSteps.has(s.stepNumber)).length;
  const readyCount = steps.filter(
    (s) => getStepCookStatus(s, completedSteps, validNumbers) === 'ready',
  ).length;
  const progressPct = steps.length > 0 ? Math.round((doneCount / steps.length) * 100) : 0;

  return (
    <section className="card cook-section">
      <div className="cook-toolbar">
        <div>
          <h2 className="section-title icon-heading">
            <GitBranch size={18} className="accent-icon" /> Elkészítés &amp; Folyamatábra
          </h2>
          <p className="muted-sm">
            {cookMode
              ? 'Kattints egy lépésre a listában vagy közvetlenül a folyamatábrán a kipipáláshoz.'
              : 'Áttekintő nézet a lépések függőségi gráfjával.'}
          </p>
        </div>

        <div className="cook-controls">
          <div className="segmented-control" role="tablist" aria-label="Nézet">
            <button
              type="button"
              role="tab"
              aria-selected={cookMode}
              className={cookMode ? 'seg-active' : ''}
              onClick={() => setCookMode(true)}
            >
              <CheckSquare size={14} /> Főzés mód
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={!cookMode}
              className={!cookMode ? 'seg-active' : ''}
              onClick={() => setCookMode(false)}
            >
              Áttekintés
            </button>
          </div>

          <div className="segmented-control" aria-label="Elrendezés">
            <button
              type="button"
              className={direction === 'TD' ? 'seg-active' : ''}
              onClick={() => setDirection('TD')}
            >
              Fentről ↓
            </button>
            <button
              type="button"
              className={direction === 'LR' ? 'seg-active' : ''}
              onClick={() => setDirection('LR')}
            >
              Balról →
            </button>
          </div>
        </div>
      </div>

      {timerToast && (
        <div className="timer-toast" role="status">
          <BellRing size={16} />
          <span>{timerToast}</span>
          <button
            type="button"
            className="icon-btn"
            onClick={() => setTimerToast(null)}
            aria-label="Értesítés bezárása"
          >
            <X size={14} />
          </button>
        </div>
      )}

      <div className="cook-split-grid">
        <div className="cook-checklist-col">
          {cookMode && (
            <div className="progress-box">
              <div className="progress-meta">
                <span>
                  <strong>
                    {doneCount}/{steps.length}
                  </strong>{' '}
                  lépés kész
                </span>
                <div className="progress-meta-right">
                  <span>
                    {doneCount === steps.length
                      ? 'Minden kész — jó étvágyat!'
                      : `${readyCount} lépés végezhető most`}
                  </span>
                  {doneCount > 0 && (
                    <button
                      type="button"
                      className="btn-xs"
                      onClick={() => setCompletedSteps(new Set())}
                      title="Haladás törlése"
                    >
                      <RotateCcw size={12} /> Alaphelyzet
                    </button>
                  )}
                </div>
              </div>
              <div className="progress-track">
                <div className="progress-fill" style={{ width: `${progressPct}%` }} />
              </div>
            </div>
          )}

          <div className="cook-list">
            {steps.map((step) => {
              const status = cookMode
                ? getStepCookStatus(step, completedSteps, validNumbers)
                : 'ready';
              const pendingDeps = step.dependsOn.filter(
                (d) => validNumbers.has(d) && !completedSteps.has(d),
              );

              return (
                <div
                  key={step.stepNumber}
                  role={cookMode ? 'button' : undefined}
                  tabIndex={cookMode ? 0 : undefined}
                  className={`cook-item ${cookMode ? `cook-item-${status}` : ''}`}
                  onClick={cookMode ? () => toggleStep(step.stepNumber) : undefined}
                  onKeyDown={
                    cookMode
                      ? (e) => {
                          if (e.key === 'Enter' || e.key === ' ') {
                            e.preventDefault();
                            toggleStep(step.stepNumber);
                          }
                        }
                      : undefined
                  }
                >
                  {cookMode && (
                    <div className="cook-item-icon">
                      {status === 'done' ? (
                        <CheckCircle2 size={19} color="#16a34a" />
                      ) : (
                        <Circle size={19} color={status === 'ready' ? '#ca8a04' : '#94a3b8'} />
                      )}
                    </div>
                  )}

                  <div className="cook-item-body">
                    <div className="cook-item-head">
                      <strong className="cook-item-title">
                        #{step.stepNumber}. {step.title}
                      </strong>
                      <div className="cook-item-badges">
                        {step.durationMin > 0 && cookMode ? (
                          <StepTimer
                            stepNumber={step.stepNumber}
                            stepTitle={step.title}
                            durationMin={step.durationMin}
                            onFinished={setTimerToast}
                          />
                        ) : step.durationMin > 0 ? (
                          <span className="duration-pill">
                            <Clock size={11} /> {step.durationMin} perc
                          </span>
                        ) : null}

                        {cookMode && (
                          <span className={`cook-badge cook-badge-${status}`}>
                            {status === 'done'
                              ? 'Kész'
                              : status === 'ready'
                                ? 'Végezhető'
                                : `Előfeltétel: ${pendingDeps.map((d) => `#${d}`).join(', ')}`}
                          </span>
                        )}
                      </div>
                    </div>

                    {step.description && <p className="cook-item-desc">{step.description}</p>}

                    {!cookMode && step.dependsOn.length > 0 && (
                      <small className="dep-note">
                        Előfeltétel: {step.dependsOn.map((d) => `#${d}`).join(', ')}
                      </small>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="cook-diagram-col">
          <MermaidRenderer
            code={mermaidCode}
            title={
              cookMode
                ? 'Interaktív folyamatábra (kattints a csomópontokra)'
                : 'Automatikusan generált folyamatábra'
            }
            onStepNodeClick={cookMode ? toggleStep : undefined}
          />

          {cookMode && (
            <div className="legend-bar">
              <span>
                <i className="swatch swatch-done" /> Kész (kattints a visszavonáshoz)
              </span>
              <span>
                <i className="swatch swatch-ready" /> Most végezhető (párhuzamosítható)
              </span>
              <span>
                <i className="swatch swatch-locked" /> Korábbi lépésre vár
              </span>
            </div>
          )}
        </div>
      </div>
    </section>
  );
}
