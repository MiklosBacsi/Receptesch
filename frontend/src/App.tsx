import { BrowserRouter, Link, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthProvider';
import { Navbar } from './components/Navbar';
import { AdminPage } from './pages/AdminPage';
import { FavoritesPage } from './pages/FavoritesPage';
import { HomePage } from './pages/HomePage';
import { LoginPage } from './pages/LoginPage';
import { MyRecipesPage } from './pages/MyRecipesPage';
import { ProfilePage } from './pages/ProfilePage';
import { RandomPage } from './pages/RandomPage';
import { RecentPage } from './pages/RecentPage';
import { RecipeDetailPage } from './pages/RecipeDetailPage';
import { RecipeFormPage } from './pages/RecipeFormPage';
import { RegisterPage } from './pages/RegisterPage';
import { ToplistPage } from './pages/ToplistPage';

export function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <div className="app-layout">
          <Navbar />
          <main className="main-container">
            <Routes>
              <Route path="/" element={<HomePage />} />
              <Route path="/toplist" element={<ToplistPage />} />
              <Route path="/recent" element={<RecentPage />} />
              <Route path="/random" element={<RandomPage />} />
              <Route path="/recipes/new" element={<RecipeFormPage />} />
              <Route path="/recipes/:id/edit" element={<RecipeFormPage />} />
              <Route path="/recipes/:id" element={<RecipeDetailPage />} />
              <Route path="/favorites" element={<FavoritesPage />} />
              <Route path="/my-recipes" element={<MyRecipesPage />} />
              <Route path="/admin" element={<AdminPage />} />
              <Route path="/login" element={<LoginPage />} />
              <Route path="/register" element={<RegisterPage />} />
              <Route path="/profile" element={<ProfilePage />} />
              <Route
                path="*"
                element={
                  <div className="state-box">
                    <h2>Az oldal nem található (404)</h2>
                    <Link to="/" className="btn btn-primary btn-sm">
                      Vissza a főoldalra
                    </Link>
                  </div>
                }
              />
            </Routes>
          </main>
        </div>
      </AuthProvider>
    </BrowserRouter>
  );
}

export default App;
