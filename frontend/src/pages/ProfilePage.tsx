import { Save, User as UserIcon } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Navigate } from 'react-router-dom';
import { apiClient, isApiError, unwrap } from '../api/client';
import type { UserDto } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { formatDateHu, ROLE_LABELS } from '../utils/labels';

export function ProfilePage() {
  const { user, status, refresh } = useAuth();
  const [displayName, setDisplayName] = useState(user?.displayName ?? '');
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  if (status === 'loading') {
    return <div className="state-box">Betöltés...</div>;
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: '/profile' }} />;
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setMessage(null);
    setError(null);
    setSaving(true);
    try {
      const result = await apiClient.PATCH('/api/users/me', {
        body: {
          displayName: displayName.trim() || undefined,
          currentPassword: newPassword ? currentPassword : undefined,
          newPassword: newPassword || undefined,
        },
      });
      unwrap<UserDto>(result);
      await refresh();
      setCurrentPassword('');
      setNewPassword('');
      setMessage('A profil adatai sikeresen frissítve.');
    } catch (err) {
      setError(isApiError(err) ? err.detail : 'Hiba történt a mentés során.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="narrow-container">
      <section className="card">
        <div className="auth-header">
          <div className="brand-icon">
            <UserIcon size={20} />
          </div>
          <div>
            <h1>Profilom</h1>
            <p>
              @{user.username} · {ROLE_LABELS[user.role]} · Regisztrált:{' '}
              {formatDateHu(user.createdAt)}
            </p>
          </div>
        </div>

        {message && <div className="alert alert-success">{message}</div>}
        {error && <div className="alert alert-error">{error}</div>}

        <form className="form-stack" onSubmit={handleSubmit}>
          <label className="field">
            <span>Megjelenített név</span>
            <input
              type="text"
              required
              minLength={2}
              maxLength={64}
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
            />
          </label>

          <hr className="divider" />
          <h3 className="section-subtitle">Jelszó módosítása (opcionális)</h3>

          <label className="field">
            <span>Jelenlegi jelszó</span>
            <input
              type="password"
              autoComplete="current-password"
              value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)}
              placeholder="Csak jelszóváltásnál kötelező"
            />
          </label>

          <label className="field">
            <span>Új jelszó (min. 8 karakter)</span>
            <input
              type="password"
              minLength={8}
              autoComplete="new-password"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder="Hagyd üresen, ha nem változtatod"
            />
          </label>

          <button type="submit" className="btn btn-primary" disabled={saving}>
            <Save size={15} /> {saving ? 'Mentés...' : 'Változtatások mentése'}
          </button>
        </form>
      </section>
    </div>
  );
}
