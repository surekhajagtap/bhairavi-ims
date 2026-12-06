import type { Schemas } from '@bhairavi/api-client';

import { randomUuid } from '../lib/uuid';

export type LoginResponse = Schemas['LoginResponse'];
export type Me = Schemas['MeView'];

/**
 * Access token lives only in memory (TRD 7). The refresh token is the httpOnly `bh_rt` cookie, which
 * JavaScript never sees. A page reload therefore starts with no access token and calls /auth/refresh.
 */
let accessToken: string | null = null;
let expiresAt = 0;
const listeners = new Set<() => void>();

export const session = {
  getAccessToken: () => accessToken,
  /** Epoch millis when the access token expires (0 when there is none). */
  getExpiresAt: () => expiresAt,
  setAccessToken(token: string | null, expires?: string) {
    accessToken = token;
    expiresAt = token && expires ? Date.parse(expires) : 0;
    listeners.forEach((l) => l());
  },
  /** Called when the server says the session is over (refresh failed). */
  onChange(listener: () => void) {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },
};

const DEVICE_KEY = 'bh.deviceId';

/** Stable random id for this browser, used for trusted-device OTP skipping. Not a secret. */
export function deviceId(): string {
  let id = localStorage.getItem(DEVICE_KEY);
  if (!id) {
    id = randomUuid();
    localStorage.setItem(DEVICE_KEY, id);
  }
  return id;
}

export function deviceLabel(): string {
  const ua = navigator.userAgent;
  const browser = /Edg\//.test(ua) ? 'Edge' : /Chrome\//.test(ua) ? 'Chrome' : /Firefox\//.test(ua) ? 'Firefox' : /Safari\//.test(ua) ? 'Safari' : 'Browser';
  const os = /Windows/.test(ua) ? 'Windows' : /Mac OS/.test(ua) ? 'macOS' : /Android/.test(ua) ? 'Android' : /Linux/.test(ua) ? 'Linux' : '';
  return `${browser}${os ? ` on ${os}` : ''}`;
}
