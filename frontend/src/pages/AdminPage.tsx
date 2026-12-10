import {
  Check,
  FolderTree,
  Pencil,
  Plus,
  Search,
  Shield,
  Tag as TagIcon,
  Trash2,
  UserCheck,
  UserX,
  Users,
  X,
} from 'lucide-react';
import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Navigate } from 'react-router-dom';
import { apiClient, isApiError, unwrap, unwrapVoid } from '../api/client';
import type {
  AdminUserDto,
  CategoryDto,
  PageResponse,
  Role,
  TagDto,
} from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Pagination } from '../components/Pagination';
import { formatDateHu, ROLE_LABELS } from '../utils/labels';

type AdminTab = 'users' | 'categories' | 'tags';

export function AdminPage() {
  const { user, status, isAdmin } = useAuth();
  const [tab, setTab] = useState<AdminTab>('users');
  const [bannerError, setBannerError] = useState<string | null>(null);
  const [bannerSuccess, setBannerSuccess] = useState<string | null>(null);

  // Users tab state
  const [userQuery, setUserQuery] = useState('');
  const [roleFilter, setRoleFilter] = useState<Role | ''>('');
  const [enabledFilter, setEnabledFilter] = useState<'' | 'true' | 'false'>('');
  const [userPage, setUserPage] = useState(0);
  const [usersData, setUsersData] = useState<PageResponse<AdminUserDto> | null>(null);
  const [usersLoading, setUsersLoading] = useState(false);

  // Categories tab state
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [newCategoryName, setNewCategoryName] = useState('');
  const [editingCatId, setEditingCatId] = useState<number | null>(null);
  const [editingCatName, setEditingCatName] = useState('');
  const [deletingCatId, setDeletingCatId] = useState<number | null>(null);
  const [replacementCatId, setReplacementCatId] = useState<number>(0);

  // Tags tab state
  const [tags, setTags] = useState<TagDto[]>([]);
  const [newTagName, setNewTagName] = useState('');
  const [editingTagId, setEditingTagId] = useState<number | null>(null);
  const [editingTagName, setEditingTagName] = useState('');

  const flashSuccess = (msg: string) => {
    setBannerError(null);
    setBannerSuccess(msg);
  };

  const flashError = (err: unknown, fallback: string) => {
    setBannerSuccess(null);
    setBannerError(isApiError(err) ? err.detail : fallback);
  };

  const loadUsers = useCallback(async () => {
    setUsersLoading(true);
    try {
      const res = await apiClient.GET('/api/admin/users', {
        params: {
          query: {
            q: userQuery.trim() || undefined,
            role: roleFilter || undefined,
            enabled: enabledFilter === '' ? undefined : enabledFilter === 'true',
            page: userPage,
            size: 15,
          },
        },
      });
      setUsersData(unwrap<PageResponse<AdminUserDto>>(res));
    } catch (err) {
      flashError(err, 'Nem sikerült betölteni a felhasználókat.');
    } finally {
      setUsersLoading(false);
    }
  }, [userQuery, roleFilter, enabledFilter, userPage]);

  const loadCategories = useCallback(async () => {
    try {
      const res = await apiClient.GET('/api/categories');
      setCategories(unwrap<CategoryDto[]>(res));
    } catch (err) {
      flashError(err, 'Nem sikerült betölteni a kategóriákat.');
    }
  }, []);

  const loadTags = useCallback(async () => {
    try {
      const res = await apiClient.GET('/api/tags');
      setTags(unwrap<TagDto[]>(res));
    } catch (err) {
      flashError(err, 'Nem sikerült betölteni a címkéket.');
    }
  }, []);

  useEffect(() => {
    if (!isAdmin) return;
    if (tab === 'users') void loadUsers();
    if (tab === 'categories') void loadCategories();
    if (tab === 'tags') void loadTags();
  }, [isAdmin, tab, loadUsers, loadCategories, loadTags]);

  if (status === 'loading') {
    return <div className="state-box">Betöltés...</div>;
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: '/admin' }} />;
  }
  if (!isAdmin) {
    return <Navigate to="/" replace />;
  }

  // --- User actions ---
  const handleToggleRole = async (target: AdminUserDto) => {
    const nextRole: Role = target.role === 'ADMIN' ? 'USER' : 'ADMIN';
    try {
      const res = await apiClient.PATCH('/api/admin/users/{id}/role', {
        params: { path: { id: target.id } },
        body: { role: nextRole },
      });
      const updated = unwrap<AdminUserDto>(res);
      setUsersData((prev) =>
        prev
          ? { ...prev, items: prev.items.map((u) => (u.id === updated.id ? updated : u)) }
          : prev,
      );
      flashSuccess(`${updated.displayName} új szerepköre: ${ROLE_LABELS[updated.role]}.`);
    } catch (err) {
      flashError(err, 'Nem sikerült módosítani a szerepkört.');
    }
  };

  const handleToggleStatus = async (target: AdminUserDto) => {
    try {
      const res = await apiClient.PATCH('/api/admin/users/{id}/status', {
        params: { path: { id: target.id } },
        body: { enabled: !target.enabled },
      });
      const updated = unwrap<AdminUserDto>(res);
      setUsersData((prev) =>
        prev
          ? { ...prev, items: prev.items.map((u) => (u.id === updated.id ? updated : u)) }
          : prev,
      );
      flashSuccess(
        updated.enabled
          ? `${updated.displayName} fiókja újra aktív.`
          : `${updated.displayName} fiókja letiltva.`,
      );
    } catch (err) {
      flashError(err, 'Nem sikerült módosítani a fiók állapotát.');
    }
  };

  const handleDeleteUser = async (target: AdminUserDto) => {
    const hasRecipes = target.recipeCount > 0;
    const msg = hasRecipes
      ? `${target.displayName} felhasználónak ${target.recipeCount} receptje van. Biztosan törlöd a fiókot ÉS az összes receptjét is?`
      : `Biztosan törlöd ${target.displayName} (@${target.username}) fiókját?`;
    if (!window.confirm(msg)) return;

    try {
      const res = await apiClient.DELETE('/api/admin/users/{id}', {
        params: {
          path: { id: target.id },
          query: { deleteRecipes: hasRecipes },
        },
      });
      unwrapVoid(res);
      flashSuccess(`${target.displayName} fiókja törölve.`);
      void loadUsers();
    } catch (err) {
      flashError(err, 'Nem sikerült törölni a felhasználót.');
    }
  };

  // --- Category actions ---
  const handleCreateCategory = async (e: FormEvent) => {
    e.preventDefault();
    if (!newCategoryName.trim()) return;
    try {
      const res = await apiClient.POST('/api/categories', {
        body: { name: newCategoryName.trim() },
      });
      unwrap<CategoryDto>(res);
      setNewCategoryName('');
      flashSuccess('Új kategória létrehozva.');
      void loadCategories();
    } catch (err) {
      flashError(err, 'Nem sikerült létrehozni a kategóriát.');
    }
  };

  const handleRenameCategory = async (id: number) => {
    if (!editingCatName.trim()) return;
    try {
      const res = await apiClient.PUT('/api/categories/{id}', {
        params: { path: { id } },
        body: { name: editingCatName.trim() },
      });
      unwrap<CategoryDto>(res);
      setEditingCatId(null);
      flashSuccess('Kategória átnevezve.');
      void loadCategories();
    } catch (err) {
      flashError(err, 'Nem sikerült átnevezni a kategóriát.');
    }
  };

  const startDeleteCategory = (cat: CategoryDto) => {
    if (cat.recipeCount > 0) {
      const fallback = categories.find((c) => c.id !== cat.id);
      if (!fallback) {
        setBannerError('Nem törölhető az utolsó kategória, amíg receptek tartoznak hozzá.');
        return;
      }
      setDeletingCatId(cat.id);
      setReplacementCatId(fallback.id);
      return;
    }
    if (!window.confirm(`Biztosan törlöd a(z) "${cat.name}" kategóriát?`)) return;
    void confirmDeleteCategory(cat.id, undefined);
  };

  const confirmDeleteCategory = async (id: number, replacementId?: number) => {
    try {
      const res = await apiClient.DELETE('/api/categories/{id}', {
        params: {
          path: { id },
          query: replacementId ? { replacementCategoryId: replacementId } : undefined,
        },
      });
      unwrapVoid(res);
      setDeletingCatId(null);
      flashSuccess('Kategória törölve.');
      void loadCategories();
    } catch (err) {
      flashError(err, 'Nem sikerült törölni a kategóriát.');
    }
  };

  // --- Tag actions ---
  const handleCreateTag = async (e: FormEvent) => {
    e.preventDefault();
    if (!newTagName.trim()) return;
    try {
      const res = await apiClient.POST('/api/tags', { body: { name: newTagName.trim() } });
      unwrap<TagDto>(res);
      setNewTagName('');
      flashSuccess('Új címke létrehozva.');
      void loadTags();
    } catch (err) {
      flashError(err, 'Nem sikerült létrehozni a címkét.');
    }
  };

  const handleRenameTag = async (id: number) => {
    if (!editingTagName.trim()) return;
    try {
      const res = await apiClient.PUT('/api/tags/{id}', {
        params: { path: { id } },
        body: { name: editingTagName.trim() },
      });
      unwrap<TagDto>(res);
      setEditingTagId(null);
      flashSuccess('Címke átnevezve.');
      void loadTags();
    } catch (err) {
      flashError(err, 'Nem sikerült átnevezni a címkét.');
    }
  };

  const handleDeleteTag = async (tag: TagDto) => {
    if (!window.confirm(`Biztosan törlöd a(z) "#${tag.name}" címkét? (A receptek megmaradnak.)`)) {
      return;
    }
    try {
      const res = await apiClient.DELETE('/api/tags/{id}', { params: { path: { id: tag.id } } });
      unwrapVoid(res);
      flashSuccess('Címke törölve.');
      void loadTags();
    } catch (err) {
      flashError(err, 'Nem sikerült törölni a címkét.');
    }
  };

  return (
    <div className="page-stack">
      <section className="page-head">
        <div>
          <h1 className="icon-heading">
            <Shield size={24} className="accent-icon" /> Adminisztráció
          </h1>
          <p className="muted-sm">Felhasználók, receptkategóriák és címkék központi kezelése.</p>
        </div>

        <div className="segmented-control" role="tablist">
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'users'}
            className={tab === 'users' ? 'seg-active' : ''}
            onClick={() => {
              setTab('users');
              setBannerError(null);
              setBannerSuccess(null);
            }}
          >
            <Users size={14} /> Felhasználók
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'categories'}
            className={tab === 'categories' ? 'seg-active' : ''}
            onClick={() => {
              setTab('categories');
              setBannerError(null);
              setBannerSuccess(null);
            }}
          >
            <FolderTree size={14} /> Kategóriák
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'tags'}
            className={tab === 'tags' ? 'seg-active' : ''}
            onClick={() => {
              setTab('tags');
              setBannerError(null);
              setBannerSuccess(null);
            }}
          >
            <TagIcon size={14} /> Címkék
          </button>
        </div>
      </section>

      {bannerSuccess && <div className="alert alert-success">{bannerSuccess}</div>}
      {bannerError && <div className="alert alert-error">{bannerError}</div>}

      {/* USERS TAB */}
      {tab === 'users' && (
        <section className="card form-stack">
          <div className="admin-filter-row">
            <label className="search-input-wrap">
              <Search size={15} />
              <input
                type="search"
                value={userQuery}
                onChange={(e) => {
                  setUserQuery(e.target.value);
                  setUserPage(0);
                }}
                placeholder="Keresés felhasználónév vagy név alapján..."
              />
            </label>

            <select
              value={roleFilter}
              onChange={(e) => {
                setRoleFilter(e.target.value as Role | '');
                setUserPage(0);
              }}
              aria-label="Szerepkör szűrés"
            >
              <option value="">Minden szerepkör</option>
              <option value="USER">Felhasználó</option>
              <option value="ADMIN">Adminisztrátor</option>
            </select>

            <select
              value={enabledFilter}
              onChange={(e) => {
                setEnabledFilter(e.target.value as '' | 'true' | 'false');
                setUserPage(0);
              }}
              aria-label="Állapot szűrés"
            >
              <option value="">Minden állapot</option>
              <option value="true">Aktív</option>
              <option value="false">Letiltva</option>
            </select>
          </div>

          {usersLoading ? (
            <div className="muted-sm">Felhasználók betöltése...</div>
          ) : usersData && usersData.items.length > 0 ? (
            <>
              <div className="table-wrap">
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th>Felhasználó</th>
                      <th>Szerepkör</th>
                      <th>Állapot</th>
                      <th>Receptek</th>
                      <th>Regisztráció</th>
                      <th className="text-right">Műveletek</th>
                    </tr>
                  </thead>
                  <tbody>
                    {usersData.items.map((u) => {
                      const isSelf = u.id === user.id;
                      return (
                        <tr key={u.id}>
                          <td>
                            <strong>{u.displayName}</strong>{' '}
                            {isSelf && <span className="badge-subtle">Te</span>}
                            <div className="muted-sm" style={{ marginTop: 0 }}>
                              @{u.username}
                            </div>
                          </td>
                          <td>
                            <span
                              className={`pill ${u.role === 'ADMIN' ? 'pill-accent' : 'badge-subtle'}`}
                            >
                              {ROLE_LABELS[u.role]}
                            </span>
                          </td>
                          <td>
                            <span className={`diff-pill ${u.enabled ? 'diff-easy' : 'diff-hard'}`}>
                              {u.enabled ? 'Aktív' : 'Letiltva'}
                            </span>
                          </td>
                          <td>{u.recipeCount}</td>
                          <td>{formatDateHu(u.createdAt)}</td>
                          <td className="text-right">
                            <div className="table-actions">
                              <button
                                type="button"
                                className="btn btn-outline btn-sm"
                                onClick={() => void handleToggleRole(u)}
                                title={
                                  u.role === 'ADMIN'
                                    ? 'Visszaminősítés felhasználóvá'
                                    : 'Előléptetés adminisztrátorrá'
                                }
                              >
                                {u.role === 'ADMIN' ? '→ Felhasználó' : '→ Admin'}
                              </button>
                              <button
                                type="button"
                                className="btn btn-outline btn-sm"
                                disabled={isSelf}
                                onClick={() => void handleToggleStatus(u)}
                                title={u.enabled ? 'Fiók letiltása' : 'Fiók engedélyezése'}
                              >
                                {u.enabled ? <UserX size={14} /> : <UserCheck size={14} />}
                              </button>
                              <button
                                type="button"
                                className="btn btn-danger btn-sm"
                                disabled={isSelf}
                                onClick={() => void handleDeleteUser(u)}
                                title="Felhasználó törlése"
                              >
                                <Trash2 size={14} />
                              </button>
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
              <Pagination
                page={usersData.page}
                totalPages={usersData.totalPages}
                onPageChange={setUserPage}
              />
            </>
          ) : (
            <div className="muted-sm">Nincs a szűrésnek megfelelő felhasználó.</div>
          )}
        </section>
      )}

      {/* CATEGORIES TAB */}
      {tab === 'categories' && (
        <section className="card form-stack">
          <form className="inline-add-form" onSubmit={handleCreateCategory}>
            <input
              type="text"
              required
              minLength={2}
              maxLength={64}
              value={newCategoryName}
              onChange={(e) => setNewCategoryName(e.target.value)}
              placeholder="Új kategória neve (pl. Reggeli)..."
            />
            <button type="submit" className="btn btn-primary btn-sm">
              <Plus size={15} /> Hozzáadás
            </button>
          </form>

          <div className="taxonomy-list">
            {categories.map((cat) => (
              <div key={cat.id} className="taxonomy-item">
                {editingCatId === cat.id ? (
                  <div className="taxonomy-edit-row">
                    <input
                      type="text"
                      value={editingCatName}
                      onChange={(e) => setEditingCatName(e.target.value)}
                    />
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => void handleRenameCategory(cat.id)}
                    >
                      <Check size={14} /> Mentés
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => setEditingCatId(null)}
                    >
                      <X size={14} />
                    </button>
                  </div>
                ) : (
                  <div className="taxonomy-row">
                    <div>
                      <strong>{cat.name}</strong>{' '}
                      <span className="badge-subtle">{cat.slug}</span>{' '}
                      <span className="muted-sm">({cat.recipeCount} recept)</span>
                    </div>
                    <div className="table-actions">
                      <button
                        type="button"
                        className="btn btn-outline btn-sm"
                        onClick={() => {
                          setEditingCatId(cat.id);
                          setEditingCatName(cat.name);
                        }}
                      >
                        <Pencil size={13} /> Átnevezés
                      </button>
                      <button
                        type="button"
                        className="btn btn-danger btn-sm"
                        onClick={() => startDeleteCategory(cat)}
                      >
                        <Trash2 size={13} /> Törlés
                      </button>
                    </div>
                  </div>
                )}

                {deletingCatId === cat.id && (
                  <div className="reassign-box">
                    <span>
                      Ehhez a kategóriához {cat.recipeCount} recept tartozik. Helyettesítő
                      kategória:
                    </span>
                    <select
                      value={replacementCatId}
                      onChange={(e) => setReplacementCatId(Number(e.target.value))}
                    >
                      {categories
                        .filter((c) => c.id !== cat.id)
                        .map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.name}
                          </option>
                        ))}
                    </select>
                    <button
                      type="button"
                      className="btn btn-danger btn-sm"
                      onClick={() => void confirmDeleteCategory(cat.id, replacementCatId)}
                    >
                      Áthelyezés és törlés
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => setDeletingCatId(null)}
                    >
                      Mégse
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        </section>
      )}

      {/* TAGS TAB */}
      {tab === 'tags' && (
        <section className="card form-stack">
          <form className="inline-add-form" onSubmit={handleCreateTag}>
            <input
              type="text"
              required
              minLength={2}
              maxLength={64}
              value={newTagName}
              onChange={(e) => setNewTagName(e.target.value)}
              placeholder="Új címke neve (pl. Magas fehérje)..."
            />
            <button type="submit" className="btn btn-primary btn-sm">
              <Plus size={15} /> Hozzáadás
            </button>
          </form>

          <div className="taxonomy-list">
            {tags.map((tag) => (
              <div key={tag.id} className="taxonomy-item">
                {editingTagId === tag.id ? (
                  <div className="taxonomy-edit-row">
                    <input
                      type="text"
                      value={editingTagName}
                      onChange={(e) => setEditingTagName(e.target.value)}
                    />
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => void handleRenameTag(tag.id)}
                    >
                      <Check size={14} /> Mentés
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => setEditingTagId(null)}
                    >
                      <X size={14} />
                    </button>
                  </div>
                ) : (
                  <div className="taxonomy-row">
                    <div>
                      <strong>#{tag.name}</strong>{' '}
                      <span className="badge-subtle">{tag.slug}</span>{' '}
                      <span className="muted-sm">({tag.recipeCount} recept)</span>
                    </div>
                    <div className="table-actions">
                      <button
                        type="button"
                        className="btn btn-outline btn-sm"
                        onClick={() => {
                          setEditingTagId(tag.id);
                          setEditingTagName(tag.name);
                        }}
                      >
                        <Pencil size={13} /> Átnevezés
                      </button>
                      <button
                        type="button"
                        className="btn btn-danger btn-sm"
                        onClick={() => void handleDeleteTag(tag)}
                      >
                        <Trash2 size={13} /> Törlés
                      </button>
                    </div>
                  </div>
                )}
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
