import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from 'react';
import { authApi, employeeApi } from '../api/endpoints';
import { registerUnauthorizedHandler } from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [profile, setProfile] = useState(null);
  const [initializing, setInitializing] = useState(true);

  const clearSessionState = useCallback(() => {
    setUser(null);
    setProfile(null);
  }, []);

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } catch {
      // Clear local UI state even if backend session already expired
    } finally {
      clearSessionState();
    }
  }, [clearSessionState]);

  useEffect(() => {
    registerUnauthorizedHandler(clearSessionState);
    return () => registerUnauthorizedHandler(null);
  }, [clearSessionState]);

  const hydrateSession = useCallback(async () => {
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
      clearSessionState();
    } finally {
      setInitializing(false);
    }
  }, [clearSessionState]);

  useEffect(() => {
    hydrateSession();
  }, [hydrateSession]);

  const login = useCallback(async (employeeCode, password) => {
    const response = await authApi.login({ employeeCode, password });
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
      user,
      profile,
      initializing,
      isAuthenticated: Boolean(user),
      isAdmin: user?.role === 'ADMIN',
      login,
      logout,
      refreshProfile,
    }),
    [user, profile, initializing, login, logout, refreshProfile]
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
