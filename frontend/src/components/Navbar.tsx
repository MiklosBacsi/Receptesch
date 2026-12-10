import {
  BookOpen,
  ChefHat,
  Clock,
  Dices,
  Heart,
  LogIn,
  LogOut,
  PlusCircle,
  Shield,
  Trophy,
  User as UserIcon,
  UserPlus,
  Utensils,
} from 'lucide-react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthProvider';

export function Navbar() {
  const { user, isAdmin, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate('/');
  };

  return (
    <header className="navbar">
      <div className="navbar-inner">
        <Link to="/" className="brand-link">
          <span className="brand-icon">
            <ChefHat size={20} />
          </span>
          <span className="brand-text">
            <strong>Receptesch</strong>
            <small>Receptkönyv</small>
          </span>
        </Link>

        <nav className="nav-links" aria-label="Fő navigáció">
          <NavLink to="/" end className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            <Utensils size={15} /> Receptek
          </NavLink>
          <NavLink
            to="/toplist"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            <Trophy size={15} /> Toplista
          </NavLink>
          <NavLink
            to="/recent"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            <Clock size={15} /> Legfrissebbek
          </NavLink>
          <NavLink
            to="/random"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            <Dices size={15} /> Véletlen
          </NavLink>

          {user && (
            <>
              <NavLink
                to="/favorites"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <Heart size={15} /> Kedvenceim
              </NavLink>
              <NavLink
                to="/my-recipes"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <BookOpen size={15} /> Saját receptjeim
              </NavLink>
              <NavLink
                to="/recipes/new"
                className={({ isActive }) => `nav-link nav-link-accent ${isActive ? 'active' : ''}`}
              >
                <PlusCircle size={15} /> Új recept
              </NavLink>
            </>
          )}

          {isAdmin && (
            <NavLink
              to="/admin"
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Shield size={15} /> Admin
            </NavLink>
          )}
        </nav>

        <div className="nav-actions">
          {user ? (
            <>
              <Link to="/profile" className="user-pill" title="Profilom">
                <UserIcon size={14} />
                <span>{user.displayName}</span>
                {user.role === 'ADMIN' && <span className="role-chip">Admin</span>}
              </Link>
              <button type="button" className="btn btn-ghost btn-sm" onClick={handleLogout}>
                <LogOut size={14} /> Kilépés
              </button>
            </>
          ) : (
            <>
              <Link to="/login" className="btn btn-ghost btn-sm">
                <LogIn size={14} /> Bejelentkezés
              </Link>
              <Link to="/register" className="btn btn-primary btn-sm">
                <UserPlus size={14} /> Regisztráció
              </Link>
            </>
          )}
        </div>
      </div>
    </header>
  );
}
