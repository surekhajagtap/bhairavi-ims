import { useQueryClient } from '@tanstack/react-query';
import Constants from 'expo-constants';
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';

import { api, refreshAccessToken, unwrap, type Schemas } from '../../api/client';
import { session } from '../../api/session';
import { deviceId, tokenStore } from '../../api/tokenStore';
import { stopBackground } from '../tracking/background';
import { tracker } from '../tracking/tracker';

export type Me = Schemas['MeView'];
/** `offline`: a saved session exists but the server could not be reached; the user can retry. */
export type AuthStatus = 'loading' | 'offline' | 'anonymous' | 'authenticated';
export type LoginStep = { kind: 'done' } | { kind: 'otp'; challengeId: string; sentTo: string };

interface AuthContextValue {
  status: AuthStatus;
  me: Me | null;
  endedReason: string | null;
  login(login: string, password: string): Promise<LoginStep>;
  verifyOtp(challengeId: string, code: string): Promise<void>;
  logout(): Promise<void>;
  retry(): Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

const deviceLabel = () => Constants.deviceName ?? 'Android phone';

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [me, setMe] = useState<Me | null>(null);
  const [endedReason, setEndedReason] = useState<string | null>(null);
  const statusRef = useRef(status);
  useEffect(() => {
    statusRef.current = status;
  }, [status]);

  const endLocal = useCallback(
    async (reason: string | null) => {
      statusRef.current = 'anonymous'; // before clearing the token, so the session listener does not re-enter
      session.setAccessToken(null);
      await tokenStore.setRefreshToken(null);
      queryClient.clear();
      setMe(null);
      setEndedReason(reason);
      setStatus('anonymous');
    },
    [queryClient],
  );

  /** App start: restore the session from the stored refresh token (90 days on mobile, AUTH-04). */
  const restore = useCallback(async () => {
    setStatus('loading');
    const result = await refreshAccessToken();
    if (result === 'invalid') {
      setStatus('anonymous');
      return;
    }
    if (result === 'network') {
      setStatus((await tokenStore.getRefreshToken()) ? 'offline' : 'anonymous');
      return;
    }
    try {
      setMe(await unwrap(api.GET('/api/v1/me')));
      setStatus('authenticated');
    } catch {
      setStatus('offline');
    }
  }, []);

  useEffect(() => {
    void restore();
  }, [restore]);

  // A refresh that fails mid-session (revoked, expired, user deactivated) sends the user back to login.
  useEffect(
    () =>
      session.onChange(() => {
        if (!session.getAccessToken() && statusRef.current === 'authenticated') {
          void endLocal('Your session has ended. Please log in again.');
        }
      }),
    [endLocal],
  );

  const startSession = useCallback(async (res: Schemas['LoginResponse']) => {
    await tokenStore.setRefreshToken(res.refreshToken);
    session.setAccessToken(res.accessToken ?? null);
    setEndedReason(null);
    setMe(res.user ?? (await unwrap(api.GET('/api/v1/me'))));
    setStatus('authenticated');
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      me,
      endedReason,
      async login(login, password) {
        const res = await unwrap(
          api.POST('/api/v1/auth/login', {
            body: { login, password, deviceId: await deviceId(), deviceLabel: deviceLabel(), clientType: 'MOBILE' },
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
            body: { challengeId, code, deviceId: await deviceId(), deviceLabel: deviceLabel(), clientType: 'MOBILE' },
          }),
        );
        await startSession(res);
      },
      async logout() {
        await stopBackground(); // location sharing stops on logout (ADR-005)
        await tracker.stop(true);
        const refreshToken = await tokenStore.getRefreshToken();
        try {
          await api.POST('/api/v1/auth/logout', { body: { refreshToken: refreshToken ?? undefined } });
        } catch {
          // Offline: the local session still ends; the server token expires on its own.
        }
        await endLocal(null);
      },
      retry: restore,
    }),
    [status, me, endedReason, startSession, endLocal, restore],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>');
  return ctx;
}
