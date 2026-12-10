import { ArrowLeft, ImagePlus, Plus, Save, Trash2, X } from 'lucide-react';
import { useEffect, useMemo, useState, type ChangeEvent, type FormEvent } from 'react';
import { Link, Navigate, useNavigate, useParams } from 'react-router-dom';
import { apiClient, isApiError, unwrap, unwrapVoid, uploadRecipeImage } from '../api/client';
import type {
  CategoryDto,
  Difficulty,
  IngredientUnit,
  RecipeCreateUpdateRequest,
  RecipeDetailDto,
  TagDto,
} from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { MermaidRenderer } from '../components/MermaidRenderer';
import { StepEditorPanel } from '../components/StepEditorPanel';
import { DIFFICULTY_LABELS, UNIT_LABELS } from '../utils/labels';
import { stepsToMermaid, type DagStepLike, type DiagramDirection } from '../utils/mermaidGraph';

interface IngredientDraft {
  key: number;
  name: string;
  amount: string;
  unit: IngredientUnit;
  scalable: boolean;
  note: string;
}

const ALL_UNITS: IngredientUnit[] = [
  'G',
  'KG',
  'ML',
  'DL',
  'L',
  'DB',
  'EK',
  'TK',
  'CSIPET',
  'CSOMAG',
  'IZLES_SZERINT',
];

let nextIngredientKey = 1;

function createEmptyIngredient(): IngredientDraft {
  return {
    key: nextIngredientKey++,
    name: '',
    amount: '',
    unit: 'G',
    scalable: true,
    note: '',
  };
}

export function RecipeFormPage() {
  const { id } = useParams();
  const isEdit = Boolean(id);
  const numericId = id ? Number(id) : null;

  const { user, status, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [tags, setTags] = useState<TagDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  // Form state
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [categoryId, setCategoryId] = useState<number>(0);
  const [difficulty, setDifficulty] = useState<Difficulty>('MEDIUM');
  const [baseServings, setBaseServings] = useState(4);
  const [prepTimeMin, setPrepTimeMin] = useState(10);
  const [cookTimeMin, setCookTimeMin] = useState(20);
  const [selectedTagIds, setSelectedTagIds] = useState<number[]>([]);
  const [ingredients, setIngredients] = useState<IngredientDraft[]>(() => [createEmptyIngredient()]);
  const [steps, setSteps] = useState<DagStepLike[]>([]);
  const [direction, setDirection] = useState<DiagramDirection>('TD');

  // Cover image state
  const [existingImageUrl, setExistingImageUrl] = useState<string | null>(null);
  const [removeExistingImage, setRemoveExistingImage] = useState(false);
  const [newImageFile, setNewImageFile] = useState<File | null>(null);
  const [newImagePreview, setNewImagePreview] = useState<string | null>(null);

  useEffect(() => {
    return () => {
      if (newImagePreview) URL.revokeObjectURL(newImagePreview);
    };
  }, [newImagePreview]);

  useEffect(() => {
    if (status === 'loading') return;
    if (!user) return;

    let cancelled = false;
    setLoading(true);
    setError(null);

    Promise.all([
      apiClient.GET('/api/categories'),
      apiClient.GET('/api/tags'),
      isEdit && numericId
        ? apiClient.GET('/api/recipes/{id}', { params: { path: { id: numericId } } })
        : Promise.resolve(null),
    ])
      .then(([catRes, tagRes, recipeRes]) => {
        if (cancelled) return;
        const cats = unwrap<CategoryDto[]>(catRes);
        const allTags = unwrap<TagDto[]>(tagRes);
        setCategories(cats);
        setTags(allTags);

        if (recipeRes) {
          const existing = unwrap<RecipeDetailDto>(recipeRes);
          if (!isAdmin && existing.author.id !== user.id) {
            setError('Csak a saját receptjeidet szerkesztheted.');
            return;
          }
          setTitle(existing.title);
          setDescription(existing.description);
          setCategoryId(existing.category.id);
          setDifficulty(existing.difficulty);
          setBaseServings(existing.baseServings);
          setPrepTimeMin(existing.prepTimeMin);
          setCookTimeMin(existing.cookTimeMin);
          setSelectedTagIds(existing.tags.map((t) => t.id));
          setExistingImageUrl(existing.imageUrl ?? null);
          setIngredients(
            existing.ingredients.length > 0
              ? existing.ingredients.map((ing) => ({
                  key: nextIngredientKey++,
                  name: ing.name,
                  amount: ing.amount != null ? String(ing.amount) : '',
                  unit: ing.unit,
                  scalable: ing.scalable,
                  note: ing.note ?? '',
                }))
              : [createEmptyIngredient()],
          );
          setSteps(
            existing.steps.map((s) => ({
              stepNumber: s.stepNumber,
              title: s.title,
              description: s.description,
              durationMin: s.durationMin,
              dependsOn: [...s.dependsOn],
            })),
          );
        } else if (cats.length > 0) {
          setCategoryId(cats[0].id);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setError(isApiError(err) ? err.detail : 'Nem sikerült betölteni az űrlapot.');
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [status, user, isAdmin, isEdit, numericId]);

  const mermaidCode = useMemo(() => stepsToMermaid(steps, { direction }), [steps, direction]);

  if (status === 'loading') {
    return <div className="state-box">Betöltés...</div>;
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: isEdit ? `/recipes/${id}/edit` : '/recipes/new' }} />;
  }

  const toggleTag = (tagId: number) => {
    setSelectedTagIds((prev) =>
      prev.includes(tagId) ? prev.filter((item) => item !== tagId) : [...prev, tagId],
    );
  };

  const updateIngredient = (key: number, patch: Partial<IngredientDraft>) => {
    setIngredients((prev) =>
      prev.map((item) => {
        if (item.key !== key) return item;
        const next = { ...item, ...patch };
        if (next.unit === 'IZLES_SZERINT') {
          next.scalable = false;
          next.amount = '';
        }
        return next;
      }),
    );
  };

  const handleFileChange = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      setError('A kép mérete legfeljebb 5 MB lehet.');
      return;
    }
    if (newImagePreview) URL.revokeObjectURL(newImagePreview);
    setNewImageFile(file);
    setNewImagePreview(URL.createObjectURL(file));
    setRemoveExistingImage(false);
    setError(null);
  };

  const clearImageSelection = () => {
    if (newImagePreview) URL.revokeObjectURL(newImagePreview);
    setNewImageFile(null);
    setNewImagePreview(null);
    if (existingImageUrl) {
      setRemoveExistingImage(true);
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setFieldErrors({});

    const cleanedIngredients = ingredients.filter((i) => i.name.trim().length > 0);
    if (cleanedIngredients.length === 0) {
      setError('Adj meg legalább egy hozzávalót!');
      return;
    }

    const payload: RecipeCreateUpdateRequest = {
      title: title.trim(),
      description: description.trim(),
      baseServings,
      prepTimeMin,
      cookTimeMin,
      difficulty,
      categoryId,
      tagIds: selectedTagIds,
      ingredients: cleanedIngredients.map((ing) => ({
        name: ing.name.trim(),
        amount:
          ing.unit === 'IZLES_SZERINT' || ing.amount.trim() === ''
            ? null
            : Number(ing.amount.replace(',', '.')),
        unit: ing.unit,
        scalable: ing.unit === 'IZLES_SZERINT' ? false : ing.scalable,
        note: ing.note.trim() || null,
      })),
      steps: steps.map((s) => ({
        stepNumber: s.stepNumber,
        title: s.title.trim(),
        description: s.description.trim(),
        durationMin: s.durationMin,
        dependsOn: s.dependsOn,
      })),
    };

    setSaving(true);
    try {
      let saved: RecipeDetailDto;
      if (isEdit && numericId) {
        const res = await apiClient.PUT('/api/recipes/{id}', {
          params: { path: { id: numericId } },
          body: payload,
        });
        saved = unwrap<RecipeDetailDto>(res);
      } else {
        const res = await apiClient.POST('/api/recipes', { body: payload });
        saved = unwrap<RecipeDetailDto>(res);
      }

      if (newImageFile) {
        await uploadRecipeImage(saved.id, newImageFile);
      } else if (isEdit && removeExistingImage && existingImageUrl) {
        const delRes = await apiClient.DELETE('/api/recipes/{id}/image', {
          params: { path: { id: saved.id } },
        });
        unwrapVoid(delRes);
      }

      navigate(`/recipes/${saved.id}`);
    } catch (err) {
      if (isApiError(err)) {
        setError(err.detail);
        setFieldErrors(err.fieldErrors);
      } else {
        setError('Nem sikerült elmenteni a receptet.');
      }
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return <div className="state-box">Űrlap betöltése...</div>;
  }

  const displayedPreview = newImagePreview ?? (!removeExistingImage ? existingImageUrl : null);

  return (
    <form className="page-stack" onSubmit={handleSubmit}>
      <div className="page-head">
        <div>
          <Link to={isEdit && numericId ? `/recipes/${numericId}` : '/'} className="back-link">
            <ArrowLeft size={15} /> {isEdit ? 'Vissza a recepthez' : 'Vissza a receptekhez'}
          </Link>
          <h1 style={{ marginTop: 6 }}>
            {isEdit ? 'Recept szerkesztése' : 'Új recept létrehozása'}
          </h1>
        </div>

        <button type="submit" className="btn btn-primary" disabled={saving}>
          <Save size={15} /> {saving ? 'Mentés...' : 'Recept mentése'}
        </button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {/* Basic metadata + photo */}
      <section className="card form-stack">
        <h2 className="section-title">Alapadatok</h2>

        <div className="form-grid-2">
          <label className="field">
            <span>Recept neve *</span>
            <input
              type="text"
              required
              minLength={3}
              maxLength={120}
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="pl. Carbonara spagetti"
            />
            {fieldErrors.title && <small className="field-error">{fieldErrors.title}</small>}
          </label>

          <label className="field">
            <span>Kategória *</span>
            <select
              required
              value={categoryId}
              onChange={(e) => setCategoryId(Number(e.target.value))}
            >
              {categories.map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </select>
          </label>
        </div>

        <label className="field">
          <span>Rövid leírás</span>
          <textarea
            rows={3}
            maxLength={2000}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Milyen ez az étel? Mi a titka?"
          />
        </label>

        <div className="form-grid-4">
          <label className="field">
            <span>Alap adagszám *</span>
            <input
              type="number"
              required
              min={1}
              max={99}
              value={baseServings}
              onChange={(e) => setBaseServings(Math.max(1, Number(e.target.value) || 1))}
            />
          </label>

          <label className="field">
            <span>Előkészítés (perc)</span>
            <input
              type="number"
              required
              min={0}
              max={1440}
              value={prepTimeMin}
              onChange={(e) => setPrepTimeMin(Math.max(0, Number(e.target.value) || 0))}
            />
          </label>

          <label className="field">
            <span>Főzés / sütés (perc)</span>
            <input
              type="number"
              required
              min={0}
              max={1440}
              value={cookTimeMin}
              onChange={(e) => setCookTimeMin(Math.max(0, Number(e.target.value) || 0))}
            />
          </label>

          <label className="field">
            <span>Nehézség</span>
            <select
              value={difficulty}
              onChange={(e) => setDifficulty(e.target.value as Difficulty)}
            >
              {(['EASY', 'MEDIUM', 'HARD'] as Difficulty[]).map((d) => (
                <option key={d} value={d}>
                  {DIFFICULTY_LABELS[d]}
                </option>
              ))}
            </select>
          </label>
        </div>

        <div className="field">
          <span>Címkék</span>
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
        </div>

        <div className="field">
          <span>Borítókép (JPEG, PNG vagy WebP, max. 5 MB)</span>
          <div className="image-upload-row">
            {displayedPreview ? (
              <div className="image-preview-box">
                <img src={displayedPreview} alt="Borítókép előnézet" />
                <button
                  type="button"
                  className="icon-btn image-remove-btn"
                  onClick={clearImageSelection}
                  title="Kép eltávolítása"
                  aria-label="Kép eltávolítása"
                >
                  <X size={14} />
                </button>
              </div>
            ) : null}

            <label className="btn btn-outline btn-sm upload-trigger">
              <ImagePlus size={15} /> {displayedPreview ? 'Másik kép választása' : 'Kép feltöltése'}
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp"
                hidden
                onChange={handleFileChange}
              />
            </label>
          </div>
        </div>
      </section>

      {/* Ingredients editor */}
      <section className="card form-stack">
        <div className="card-header-row" style={{ marginBottom: 0 }}>
          <div>
            <h2 className="section-title">Hozzávalók *</h2>
            <p className="muted-sm">
              A skálázható hozzávalókat az adag kalkulátor automatikusan átszámolja.
            </p>
          </div>
          <button
            type="button"
            className="btn btn-outline btn-sm"
            onClick={() => setIngredients((prev) => [...prev, createEmptyIngredient()])}
          >
            <Plus size={14} /> Hozzávaló
          </button>
        </div>

        <div className="ingredient-editor-list">
          {ingredients.map((ing) => {
            const isToTaste = ing.unit === 'IZLES_SZERINT';
            return (
              <div key={ing.key} className="ingredient-editor-row">
                <input
                  type="text"
                  required
                  maxLength={100}
                  placeholder="Hozzávaló neve (pl. Liszt)"
                  value={ing.name}
                  onChange={(e) => updateIngredient(ing.key, { name: e.target.value })}
                />
                <input
                  type="number"
                  step="any"
                  min={0.001}
                  disabled={isToTaste}
                  required={ing.scalable && !isToTaste}
                  placeholder={isToTaste ? '—' : 'Menny.'}
                  value={ing.amount}
                  onChange={(e) => updateIngredient(ing.key, { amount: e.target.value })}
                />
                <select
                  value={ing.unit}
                  onChange={(e) =>
                    updateIngredient(ing.key, { unit: e.target.value as IngredientUnit })
                  }
                >
                  {ALL_UNITS.map((u) => (
                    <option key={u} value={u}>
                      {UNIT_LABELS[u]}
                    </option>
                  ))}
                </select>
                <input
                  type="text"
                  maxLength={255}
                  placeholder="Megjegyzés (opcionális)"
                  value={ing.note}
                  onChange={(e) => updateIngredient(ing.key, { note: e.target.value })}
                />
                <label className="scale-toggle" title="Skálázódjon az adagszámmal?">
                  <input
                    type="checkbox"
                    disabled={isToTaste}
                    checked={!isToTaste && ing.scalable}
                    onChange={(e) => updateIngredient(ing.key, { scalable: e.target.checked })}
                  />
                  <span>Skálázható</span>
                </label>
                <button
                  type="button"
                  className="icon-btn"
                  disabled={ingredients.length <= 1}
                  onClick={() =>
                    setIngredients((prev) => prev.filter((item) => item.key !== ing.key))
                  }
                  title="Hozzávaló törlése"
                  aria-label="Hozzávaló törlése"
                >
                  <Trash2 size={14} />
                </button>
              </div>
            );
          })}
        </div>
      </section>

      {/* Optional DAG Flowchart Editor + Live Preview */}
      <section className="card form-stack">
        <div className="cook-toolbar">
          <div>
            <h2 className="section-title">Elkészítési lépések &amp; Folyamatábra (DAG)</h2>
            <p className="muted-sm">
              Ha lépéseket adsz meg, a recept oldalán interaktív Főzés mód és folyamatábra is
              elérhető lesz.
            </p>
          </div>
          <div className="segmented-control">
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

        <div className="cook-split-grid">
          <StepEditorPanel steps={steps} onStepsChange={setSteps} />
          <MermaidRenderer
            code={mermaidCode}
            title="Élő folyamatábra előnézet"
            emptyMessage="Adj hozzá lépéseket bal oldalon, és itt automatikusan megjelenik a folyamatábra."
          />
        </div>
      </section>

      <div className="form-footer-actions">
        <Link to={isEdit && numericId ? `/recipes/${numericId}` : '/'} className="btn btn-outline">
          Mégse
        </Link>
        <button type="submit" className="btn btn-primary" disabled={saving}>
          <Save size={15} /> {saving ? 'Mentés...' : 'Recept mentése'}
        </button>
      </div>
    </form>
  );
}
