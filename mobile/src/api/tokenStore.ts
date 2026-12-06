import * as Crypto from 'expo-crypto';
import * as SecureStore from 'expo-secure-store';

const REFRESH_KEY = 'bh.refreshToken';
const DEVICE_KEY = 'bh.deviceId';

/**
 * TRD 7: the refresh token lives only in the Android Keystore-backed secure store (expo-secure-store).
 * The access token is kept in memory and never written to disk.
 */
export const tokenStore = {
  getRefreshToken: () => SecureStore.getItemAsync(REFRESH_KEY),
  async setRefreshToken(token: string | null | undefined) {
    if (token) {
      await SecureStore.setItemAsync(REFRESH_KEY, token);
    } else {
      await SecureStore.deleteItemAsync(REFRESH_KEY);
    }
  },
};

/** Stable random id for this phone, used by the server to remember trusted devices (skip OTP). */
export async function deviceId(): Promise<string> {
  let id = await SecureStore.getItemAsync(DEVICE_KEY);
  if (!id) {
    id = newDeviceId();
    await SecureStore.setItemAsync(DEVICE_KEY, id);
  }
  return id;
}

/** UUID v4 from secure random bytes; works even where a runtime lacks a native randomUUID. */
function newDeviceId(): string {
  if (typeof Crypto.randomUUID === 'function') {
    try {
      return Crypto.randomUUID();
    } catch {
      // fall through to random bytes
    }
  }
  const b = Crypto.getRandomBytes(16);
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  const h = Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}
