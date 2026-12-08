import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from 'react';
import { authApi, employeeApi } from '../api/endpoints';
import {
  getStoredToken,
  registerUnauthorizedHandler,
  setStoredToken,
} from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getStoredToken());
  const [user, setUser] = useState(null);
  const [profile, setProfile] = useState(null);
  const [initializing, setInitializing] = useState(Boolean(getStoredToken()));

  const logout = useCallback(() => {
    setStoredToken(null);
    setToken(null);
    setUser(null);
    setProfile(null);
  }, []);

  useEffect(() => {
    registerUnauthorizedHandler(logout);
    return () => registerUnauthorizedHandler(null);
  }, [logout]);

  const hydrateSession = useCallback(async () => {
    const activeToken = getStoredToken();
    if (!activeToken) {
      setInitializing(false);
      return;
    }

    setInitializing(true);
    try {
      const me = await authApi.getCurrentUser();
      setUser(me);
      try {
        const emp = await employeeApi.getMe();
        setProfile(emp);
      } catch {
        setProfile(null);
      }
    } catch {
      logout();
    } finally {
      setInitializing(false);
    }
  }, [logout]);

  useEffect(() => {
    if (token && !user) {
      hydrateSession();
    } else if (!token) {
      setInitializing(false);
    }
  }, [token, user, hydrateSession]);

  const login = useCallback(async (employeeCode, password) => {
    const response = await authApi.login({ employeeCode, password });
    setStoredToken(response.accessToken);
    setToken(response.accessToken);
    setUser({
      employeeCode: response.employeeCode,
      fullName: response.fullName,
      role: response.role,
    });
    try {
      const emp = await employeeApi.getMe();
      setProfile(emp);
    } catch {
      setProfile(null);
    }
    return response;
  }, []);

  const refreshProfile = useCallback(async () => {
    const emp = await employeeApi.getMe();
    setProfile(emp);
    return emp;
  }, []);

  const value = useMemo(
    () => ({
      token,
      user,
      profile,
      initializing,
      isAuthenticated: Boolean(token && user),
      isAdmin: user?.role === 'ADMIN',
      login,
      logout,
      refreshProfile,
    }),
    [token, user, profile, initializing, login, logout, refreshProfile]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
