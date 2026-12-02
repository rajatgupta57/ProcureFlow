import { createContext, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { parseAuthUserFromJwt } from '../../lib/jwt';
import { configureApiAuth } from '../../services/apiClient';
import { authService } from '../../services/authService';
import type { AuthUser, LoginRequest } from '../../types/auth';

const TOKEN_STORAGE_KEY = 'procureflow.accessToken';

interface StoredSession {
  token: string;
  user: AuthUser;
}

function loadInitialSession(): StoredSession | null {
  try {
    const raw = sessionStorage.getItem(TOKEN_STORAGE_KEY);
    if (!raw) return null;
    const user = parseAuthUserFromJwt(raw);
    if (!user) {
      sessionStorage.removeItem(TOKEN_STORAGE_KEY);
      return null;
    }
    return { token: raw, user };
  } catch {
    return null;
  }
}

export interface AuthContextValue {
  user: AuthUser | null;
  isAuthenticated: boolean;
  sessionMessage: string | null;
  login: (credentials: LoginRequest) => Promise<AuthUser>;
  logout: (reason?: string) => void;
  clearSessionMessage: () => void;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const initial = useMemo(() => loadInitialSession(), []);
  const [token, setToken] = useState<string | null>(initial?.token ?? null);
  const [user, setUser] = useState<AuthUser | null>(initial?.user ?? null);
  const [sessionMessage, setSessionMessage] = useState<string | null>(null);

  const tokenRef = useRef<string | null>(token);
  tokenRef.current = token;

  const logout = useCallback(
    (reason?: string) => {
      tokenRef.current = null;
      setToken(null);
      setUser(null);
      setSessionMessage(reason ?? null);
      try {
        sessionStorage.removeItem(TOKEN_STORAGE_KEY);
      } catch {
        // Ignore storage errors in restricted environments
      }
      queryClient.clear();
    },
    [queryClient],
  );

  useLayoutEffect(() => {
    configureApiAuth(
      () => tokenRef.current,
      () => logout('Your session has expired or is invalid. Please sign in again.'),
    );
  }, [logout]);

  useEffect(() => {
    if (!user) return;
    const MAX_TIMEOUT_MS = 2_147_483_647;
    let timer: number | undefined;

    const scheduleExpiry = () => {
      const remainingMs = user.expiresAtEpochSeconds * 1000 - Date.now();
      if (remainingMs <= 0) {
        logout('Your session has expired. Please sign in again.');
        return;
      }
      const delay = Math.min(remainingMs, MAX_TIMEOUT_MS);
      timer = window.setTimeout(scheduleExpiry, delay);
    };

    scheduleExpiry();
    return () => {
      if (timer !== undefined) {
        window.clearTimeout(timer);
      }
    };
  }, [user, logout]);

  const login = useCallback(
    async (credentials: LoginRequest): Promise<AuthUser> => {
      const response = await authService.login({
        email: credentials.email.trim(),
        password: credentials.password,
      });
      const parsedUser = parseAuthUserFromJwt(response.accessToken);
      if (!parsedUser) {
        throw new Error('Received an invalid or expired access token from the server.');
      }
      tokenRef.current = response.accessToken;
      setToken(response.accessToken);
      setUser(parsedUser);
      setSessionMessage(null);
      try {
        sessionStorage.setItem(TOKEN_STORAGE_KEY, response.accessToken);
      } catch {
        // Ignore storage errors in restricted environments
      }
      queryClient.clear();
      return parsedUser;
    },
    [queryClient],
  );

  const clearSessionMessage = useCallback(() => setSessionMessage(null), []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: user !== null && token !== null,
      sessionMessage,
      login,
      logout,
      clearSessionMessage,
    }),
    [user, token, sessionMessage, login, logout, clearSessionMessage],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
