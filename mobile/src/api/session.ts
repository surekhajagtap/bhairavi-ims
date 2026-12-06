/** Access token in memory only. Listeners hear when it is cleared because the session ended. */
let accessToken: string | null = null;
const listeners = new Set<() => void>();

export const session = {
  getAccessToken: () => accessToken,
  setAccessToken(token: string | null) {
    accessToken = token;
    listeners.forEach((l) => l());
  },
  onChange(listener: () => void) {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },
};
