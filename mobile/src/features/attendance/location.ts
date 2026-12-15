import * as Location from 'expo-location';

export type Reading = { lat: number; lng: number; accuracyM?: number; mocked: boolean };

export type LocationResult = { ok: true; reading: Reading } | { ok: false; reason: 'denied' | 'off' | 'failed' };

/** Asks for permission (once) and reads the phone's GPS position. */
export async function currentPosition(): Promise<LocationResult> {
  const permission = await Location.requestForegroundPermissionsAsync();
  if (permission.status !== 'granted') return { ok: false, reason: 'denied' };
  if (!(await Location.hasServicesEnabledAsync())) return { ok: false, reason: 'off' };
  try {
    const p = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.High });
    return {
      ok: true,
      reading: {
        lat: Number(p.coords.latitude.toFixed(6)),
        lng: Number(p.coords.longitude.toFixed(6)),
        accuracyM: p.coords.accuracy == null ? undefined : Math.round(p.coords.accuracy),
        mocked: Boolean(p.mocked),
      },
    };
  } catch {
    return { ok: false, reason: 'failed' };
  }
}

export const LOCATION_HELP: Record<'denied' | 'off' | 'failed', string> = {
  denied:
    'The app needs your location to check in. Open phone Settings → Apps → Bhairavi Staff (or Expo Go) → Permissions → Location → Allow, then try again.',
  off: 'Location (GPS) is off on this phone. Turn on Location from the top of the screen, then try again.',
  failed: 'Could not find your location. Go near a window or outside for a moment, then try again.',
};
