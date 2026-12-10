import { UserPlus } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { isApiError } from '../api/client';
import type { Role } from '../api/types';
import { useAuth } from '../auth/AuthProvider';

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState<Role>('USER');
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setFieldErrors({});
    setSubmitting(true);
    try {
      await register({ username, displayName, password, role });
      navigate('/', { replace: true });
    } catch (err) {
      if (isApiError(err)) {
        setError(err.detail);
        setFieldErrors(err.fieldErrors);
      } else {
        setError('Sikertelen regisztráció.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-card-wrap">
      <section className="card auth-card">
        <div className="auth-header">
          <div className="brand-icon">
            <UserPlus size={20} />
          </div>
          <div>
            <h1>Regisztráció</h1>
            <p>Hozz létre fiókot a receptek mentéséhez, megosztásához és csillagozásához.</p>
          </div>
        </div>

        {error && <div className="alert alert-error">{error}</div>}

        <form className="form-stack" onSubmit={handleSubmit}>
          <label className="field">
            <span>Felhasználónév</span>
            <input
              type="text"
              required
              minLength={3}
              maxLength={32}
              autoComplete="username"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="pl. kolesz_sef"
            />
            {fieldErrors.username && <small className="field-error">{fieldErrors.username}</small>}
          </label>

          <label className="field">
            <span>Megjelenített név</span>
            <input
              type="text"
              required
              minLength={2}
              maxLength={64}
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              placeholder="pl. Kolesz Séf"
            />
            {fieldErrors.displayName && (
              <small className="field-error">{fieldErrors.displayName}</small>
            )}
          </label>

          <label className="field">
            <span>Jelszó (min. 8 karakter)</span>
            <input
              type="password"
              required
              minLength={8}
              autoComplete="new-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
            />
            {fieldErrors.password && <small className="field-error">{fieldErrors.password}</small>}
          </label>

          <label className="field">
            <span>Szerepkör</span>
            <select value={role} onChange={(e) => setRole(e.target.value as Role)}>
              <option value="USER">Felhasználó (USER)</option>
              <option value="ADMIN">Adminisztrátor (ADMIN)</option>
            </select>
            <small className="field-hint">
              Házi feladat mód: regisztrációkor szabadon választható szerepkör.
            </small>
          </label>

          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Regisztráció...' : 'Fiók létrehozása'}
          </button>
        </form>

        <p className="auth-footer">
          Van már fiókod? <Link to="/login">Jelentkezz be itt</Link>
        </p>
      </section>
    </div>
  );
}
