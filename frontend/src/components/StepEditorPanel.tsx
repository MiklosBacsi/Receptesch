import { Plus, Trash2 } from 'lucide-react';
import { wouldCreateCycle, type DagStepLike } from '../utils/mermaidGraph';

interface StepEditorPanelProps {
  steps: DagStepLike[];
  onStepsChange: (steps: DagStepLike[]) => void;
}

export function StepEditorPanel({ steps, onStepsChange }: StepEditorPanelProps) {
  const toggleDependency = (stepNumber: number, depNumber: number) => {
    onStepsChange(
      steps.map((s) => {
        if (s.stepNumber !== stepNumber) return s;
        const exists = s.dependsOn.includes(depNumber);
        if (exists) {
          return { ...s, dependsOn: s.dependsOn.filter((d) => d !== depNumber) };
        }
        if (wouldCreateCycle(steps, depNumber, stepNumber)) {
          return s;
        }
        return { ...s, dependsOn: [...s.dependsOn, depNumber].sort((a, b) => a - b) };
      }),
    );
  };

  const updateStep = (stepNumber: number, patch: Partial<DagStepLike>) => {
    onStepsChange(steps.map((s) => (s.stepNumber === stepNumber ? { ...s, ...patch } : s)));
  };

  const addStep = () => {
    const nextNumber = steps.reduce((max, s) => Math.max(max, s.stepNumber), 0) + 1;
    const prevNumber = steps[steps.length - 1]?.stepNumber;
    onStepsChange([
      ...steps,
      {
        stepNumber: nextNumber,
        title: `${nextNumber}. lépés`,
        description: '',
        durationMin: 5,
        dependsOn: prevNumber ? [prevNumber] : [],
      },
    ]);
  };

  const removeStep = (stepNumber: number) => {
    onStepsChange(
      steps
        .filter((s) => s.stepNumber !== stepNumber)
        .map((s) => ({
          ...s,
          dependsOn: s.dependsOn.filter((d) => d !== stepNumber),
        })),
    );
  };

  return (
    <div className="step-editor-wrap">
      <div className="card-header-row">
        <div>
          <h3 className="section-subtitle">Lépések &amp; Függőségek (opcionális)</h3>
          <p className="muted-sm">
            Jelöld be, melyik lépéseknek kell előbb elkészülniük. A kört okozó választások
            automatikusan le vannak tiltva.
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={addStep}>
          <Plus size={14} /> Lépés hozzáadása
        </button>
      </div>

      {steps.length === 0 ? (
        <div className="empty-inline">
          Még nincs lépés megadva. Kattints a <strong>Lépés hozzáadása</strong> gombra
          folyamatábra készítéséhez!
        </div>
      ) : (
        <div className="dep-step-list">
          {steps.map((step) => (
            <div key={step.stepNumber} className="dep-step-card">
              <div className="dep-step-top">
                <span className="step-num">#{step.stepNumber}</span>
                <input
                  type="text"
                  required
                  maxLength={80}
                  className="dep-title-input"
                  value={step.title}
                  onChange={(e) => updateStep(step.stepNumber, { title: e.target.value })}
                  placeholder="Lépés rövid címe"
                />
                <input
                  type="number"
                  min={0}
                  max={1440}
                  className="dep-dur-input"
                  value={step.durationMin}
                  onChange={(e) =>
                    updateStep(step.stepNumber, {
                      durationMin: Math.max(0, Number(e.target.value) || 0),
                    })
                  }
                  title="Időtartam percben"
                />
                <span className="unit-lbl">perc</span>
                <button
                  type="button"
                  className="icon-btn"
                  onClick={() => removeStep(step.stepNumber)}
                  title="Lépés törlése"
                  aria-label="Lépés törlése"
                >
                  <Trash2 size={14} />
                </button>
              </div>

              <input
                type="text"
                maxLength={1000}
                className="dep-desc-input"
                value={step.description}
                onChange={(e) => updateStep(step.stepNumber, { description: e.target.value })}
                placeholder="Részletes leírás (Főzés módban jelenik meg)..."
              />

              <div className="dep-picker-row">
                <span className="dep-label">Előfeltételek:</span>
                <div className="dep-chips">
                  {steps
                    .filter((other) => other.stepNumber !== step.stepNumber)
                    .map((other) => {
                      const selected = step.dependsOn.includes(other.stepNumber);
                      const blockedByCycle =
                        !selected && wouldCreateCycle(steps, other.stepNumber, step.stepNumber);
                      return (
                        <button
                          key={other.stepNumber}
                          type="button"
                          disabled={blockedByCycle}
                          className={`dep-chip ${selected ? 'dep-chip-selected' : ''}`}
                          onClick={() => toggleDependency(step.stepNumber, other.stepNumber)}
                          title={
                            blockedByCycle
                              ? `Nem függhet a #${other.stepNumber} lépéstől: kört eredményezne`
                              : `#${other.stepNumber}: ${other.title}`
                          }
                        >
                          #{other.stepNumber}
                        </button>
                      );
                    })}
                  {step.dependsOn.length === 0 && (
                    <span className="dep-start-tag">Azonnal kezdhető</span>
                  )}
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
