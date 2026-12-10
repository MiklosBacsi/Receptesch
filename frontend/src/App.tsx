import { BrowserRouter, Link, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthProvider';
import { Navbar } from './components/Navbar';
import { HomePage } from './pages/HomePage';
import { LoginPage } from './pages/LoginPage';
import { ProfilePage } from './pages/ProfilePage';
import { RandomPage } from './pages/RandomPage';
import { RecentPage } from './pages/RecentPage';
import { RecipeDetailPage } from './pages/RecipeDetailPage';
import { RegisterPage } from './pages/RegisterPage';
import { ToplistPage } from './pages/ToplistPage';

function ComingSoonPage({ title }: { title: string }) {
  return (
    <div className="state-box">
      <h2>{title}</h2>
      <p className="muted-sm">Ez az oldal az 5. mérföldkőben készül el.</p>
      <Link to="/" className="btn btn-outline btn-sm">
        Vissza a receptekhez
      </Link>
    </div>
  );
}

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
              <Route path="/recipes/:id" element={<RecipeDetailPage />} />
              <Route path="/recipes/new" element={<ComingSoonPage title="Új recept létrehozása" />} />
              <Route path="/recipes/:id/edit" element={<ComingSoonPage title="Recept szerkesztése" />} />
              <Route path="/favorites" element={<ComingSoonPage title="Kedvenc receptjeim" />} />
              <Route path="/admin" element={<ComingSoonPage title="Adminisztráció" />} />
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
