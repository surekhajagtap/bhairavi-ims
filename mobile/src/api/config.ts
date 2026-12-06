/** Backend address, from mobile/.env (EXPO_PUBLIC_API_URL). Without it the app cannot reach the API. */
export const API_URL = (process.env.EXPO_PUBLIC_API_URL ?? '').replace(/\/+$/, '');
