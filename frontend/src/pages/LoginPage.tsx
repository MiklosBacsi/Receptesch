import { LogIn } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { isApiError } from '../api/client';
import { useAuth } from '../auth/AuthProvider';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const redirectTo = (location.state as { from?: string } | null)?.from ?? '/';

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await login({ username, password });
      navigate(redirectTo, { replace: true });
    } catch (err) {
      setError(isApiError(err) ? err.detail : 'Sikertelen bejelentkezés.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-card-wrap">
      <section className="card auth-card">
        <div className="auth-header">
          <div className="brand-icon">
            <LogIn size={20} />
          </div>
          <div>
            <h1>Bejelentkezés</h1>
            <p>Lépj be a Receptesch fiókodba receptek létrehozásához és csillagozásához.</p>
          </div>
        </div>

        {error && <div className="alert alert-error">{error}</div>}

        <form className="form-stack" onSubmit={handleSubmit}>
          <label className="field">
            <span>Felhasználónév</span>
            <input
              type="text"
              required
              autoComplete="username"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="pl. chef"
            />
          </label>

          <label className="field">
            <span>Jelszó</span>
            <input
              type="password"
              required
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
            />
          </label>

          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Bejelentkezés...' : 'Bejelentkezés'}
          </button>
        </form>

        <p className="auth-footer">
          Még nincs fiókod? <Link to="/register">Regisztrálj itt</Link>
        </p>
      </section>
    </div>
  );
}
