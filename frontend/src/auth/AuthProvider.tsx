import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { apiClient, isApiError, unwrap, unwrapVoid } from '../api/client';
import type { LoginRequest, RegisterRequest, UserDto } from '../api/types';

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated';

interface AuthContextValue {
  user: UserDto | null;
  status: AuthStatus;
  isAdmin: boolean;
  refresh: () => Promise<void>;
  login: (payload: LoginRequest) => Promise<UserDto>;
  register: (payload: RegisterRequest) => Promise<UserDto>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserDto | null>(null);
  const [status, setStatus] = useState<AuthStatus>('loading');

  const refresh = useCallback(async () => {
    try {
      const result = await apiClient.GET('/api/users/me');
      const me = unwrap<UserDto>(result);
      setUser(me);
      setStatus('authenticated');
    } catch (error) {
      setUser(null);
      setStatus('unauthenticated');
      if (!isApiError(error) || error.status !== 401) {
        console.error('Failed to fetch current user', error);
      }
    }
  }, []);

  const login = useCallback(async (payload: LoginRequest) => {
    const result = await apiClient.POST('/api/auth/login', { body: payload });
    const me = unwrap<UserDto>(result);
    setUser(me);
    setStatus('authenticated');
    return me;
  }, []);

  const register = useCallback(async (payload: RegisterRequest) => {
    const result = await apiClient.POST('/api/auth/register', { body: payload });
    const me = unwrap<UserDto>(result);
    setUser(me);
    setStatus('authenticated');
    return me;
  }, []);

  const logout = useCallback(async () => {
    try {
      const result = await apiClient.POST('/api/auth/logout');
      unwrapVoid(result);
    } catch (error) {
      if (!isApiError(error) || error.status !== 401) {
        console.error('Logout error', error);
      }
    } finally {
      setUser(null);
      setStatus('unauthenticated');
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      status,
      isAdmin: user?.role === 'ADMIN',
      refresh,
      login,
      register,
      logout,
    }),
    [user, status, refresh, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
