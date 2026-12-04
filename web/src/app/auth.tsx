import { useQueryClient } from '@tanstack/react-query';
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';

import { api, refreshAccessToken, unwrap } from '../api/client';
import { deviceId, deviceLabel, session, type LoginResponse, type Me } from '../api/session';

/** PRD AUTH-04: web session ends after 30 minutes without activity. */
export const IDLE_TIMEOUT_MS = 30 * 60 * 1000;
/** Refresh the access token early when the user is active and it expires within this window. */
const REFRESH_AHEAD_MS = 2 * 60 * 1000;

export type AuthStatus = 'loading' | 'anonymous' | 'authenticated';

export type LoginStep = { kind: 'done' } | { kind: 'otp'; challengeId: string; sentTo: string };

interface AuthContextValue {
  status: AuthStatus;
  me: Me | null;
  /** Why the user was sent back to the login page, if not by their own choice. */
  endedReason: string | null;
  login(login: string, password: string): Promise<LoginStep>;
  verifyOtp(challengeId: string, code: string): Promise<void>;
  logout(reason?: string): Promise<void>;
  can(permission: string): boolean;
  reloadMe(): Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [me, setMe] = useState<Me | null>(null);
  const [endedReason, setEndedReason] = useState<string | null>(null);
  const statusRef = useRef(status);
  useEffect(() => {
    statusRef.current = status;
  }, [status]);

  const fetchMe = useCallback(async () => {
    const data = await unwrap(api.GET('/api/v1/me'));
    setMe(data);
    setStatus('authenticated');
  }, []);

  const startSession = useCallback(
    async (res: LoginResponse) => {
      session.setAccessToken(res.accessToken ?? null, res.accessTokenExpiresAt);
      setEndedReason(null);
      if (res.user) {
        setMe(res.user);
        setStatus('authenticated');
      } else {
        await fetchMe();
      }
    },
    [fetchMe],
  );

  const endLocal = useCallback(
    (reason: string | null) => {
      statusRef.current = 'anonymous'; // before clearing the token, so the session listener does not re-enter
      session.setAccessToken(null);
      queryClient.clear();
      setMe(null);
      setEndedReason(reason);
      setStatus('anonymous');
    },
    [queryClient],
  );

  // On page load: there is no access token in memory, so try the refresh cookie.
  useEffect(() => {
    let cancelled = false;
    (async () => {
      const ok = await refreshAccessToken();
      if (cancelled) return;
      if (!ok) {
        setStatus('anonymous');
        return;
      }
      try {
        await fetchMe();
      } catch {
        if (!cancelled) setStatus('anonymous');
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [fetchMe]);

  // If a refresh fails mid-session (expired, revoked, reused), go back to login.
  useEffect(
    () =>
      session.onChange(() => {
        if (!session.getAccessToken() && statusRef.current === 'authenticated') {
          endLocal('Your session has ended. Please log in again.');
        }
      }),
    [endLocal],
  );

  const logout = useCallback(
    async (reason?: string) => {
      try {
        await fetch('/api/v1/auth/logout', {
          method: 'POST',
          credentials: 'include',
          headers: { 'Content-Type': 'application/json' },
          body: '{}',
        });
      } catch {
        // The local session ends anyway; the server token expires on its own.
      }
      endLocal(reason ?? null);
    },
    [endLocal],
  );

  // Idle timeout and keep-alive while the user is active.
  useEffect(() => {
    if (status !== 'authenticated') return;
    let lastActivity = Date.now();
    const onActivity = () => {
      lastActivity = Date.now();
      const expiresAt = session.getExpiresAt();
      if (expiresAt && expiresAt - Date.now() < REFRESH_AHEAD_MS) {
        void refreshAccessToken();
      }
    };
    const events: (keyof WindowEventMap)[] = ['mousedown', 'keydown', 'wheel', 'touchstart'];
    events.forEach((e) => window.addEventListener(e, onActivity, { passive: true }));
    const timer = window.setInterval(() => {
      if (Date.now() - lastActivity >= IDLE_TIMEOUT_MS) {
        void logout('You were logged out after 30 minutes without activity.');
      }
    }, 30_000);
    return () => {
      events.forEach((e) => window.removeEventListener(e, onActivity));
      window.clearInterval(timer);
    };
  }, [status, logout]);

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      me,
      endedReason,
      async login(login, password) {
        const res = await unwrap(
          api.POST('/api/v1/auth/login', {
            body: { login, password, deviceId: deviceId(), deviceLabel: deviceLabel(), clientType: 'WEB' },
          }),
        );
        if (res.status === 'OTP_REQUIRED') {
          return { kind: 'otp', challengeId: res.otpChallengeId ?? '', sentTo: res.otpSentTo ?? '' };
        }
        await startSession(res);
        return { kind: 'done' };
      },
      async verifyOtp(challengeId, code) {
        const res = await unwrap(
          api.POST('/api/v1/auth/otp/verify', {
            body: { challengeId, code, deviceId: deviceId(), deviceLabel: deviceLabel(), clientType: 'WEB' },
          }),
        );
        await startSession(res);
      },
      logout,
      can(permission) {
        return Boolean(me?.permissions?.some((p) => p.code === permission));
      },
      reloadMe: fetchMe,
    }),
    [status, me, endedReason, startSession, logout, fetchMe],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>');
  return ctx;
}

/** For tests: a fixed auth value without network calls. */
export const AuthContextForTests = AuthContext;
