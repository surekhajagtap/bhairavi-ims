import Constants, { ExecutionEnvironment } from 'expo-constants';
import * as Location from 'expo-location';
import * as TaskManager from 'expo-task-manager';

import { tracker } from './tracker';

/** Name of the Android background task that receives location fixes (ADR-005). */
export const LOCATION_TASK = 'bhairavi-location';

type TaskData = { locations?: Location.LocationObject[] };

let intervalMin = 15;

// Must run when the JS bundle loads (also when Android wakes the app in the background), so it lives at module level
// and this file is imported from the root layout.
if (!TaskManager.isTaskDefined(LOCATION_TASK)) {
  TaskManager.defineTask<TaskData>(LOCATION_TASK, async ({ data, error }) => {
    if (error || !data?.locations?.length) return;
    await tracker.background(
      data.locations.map((l) => ({
        at: new Date(l.timestamp),
        reading: { lat: l.coords.latitude, lng: l.coords.longitude, accuracyM: l.coords.accuracy ?? undefined, mocked: !!l.mocked },
      })),
      intervalMin,
    );
  });
}

export type BackgroundResult = 'on' | 'expo-go' | 'no-permission' | 'failed';

/**
 * Starts location sharing that keeps working with the app closed. Android shows a fixed notification while it runs
 * (required by Android, and it tells the person openly that location is shared). Needs "Allow all the time".
 */
export async function startBackground(minutes: number): Promise<BackgroundResult> {
  intervalMin = minutes;
  // Expo Go cannot run background tasks – the timer in tracker.start() is used there.
  if (Constants.executionEnvironment === ExecutionEnvironment.StoreClient) return 'expo-go';
  try {
    const fg = await Location.requestForegroundPermissionsAsync();
    if (fg.status !== 'granted') return 'no-permission';
    const bg = await Location.requestBackgroundPermissionsAsync();
    if (bg.status !== 'granted') return 'no-permission';
    if (await Location.hasStartedLocationUpdatesAsync(LOCATION_TASK)) {
      await Location.stopLocationUpdatesAsync(LOCATION_TASK); // restart with the current interval
    }
    await Location.startLocationUpdatesAsync(LOCATION_TASK, {
      accuracy: Location.Accuracy.Balanced,
      timeInterval: minutes * 60_000,
      deferredUpdatesInterval: minutes * 60_000,
      distanceInterval: 0,
      pausesUpdatesAutomatically: false,
      foregroundService: {
        notificationTitle: 'Bhairavi: location sharing on',
        notificationBody: 'Only in working time. Only the Admin and the owner can see it.',
        notificationColor: '#7b1f2b',
        killServiceOnDestroy: false,
      },
    });
    return 'on';
  } catch {
    return 'failed';
  }
}

/** Stops background sharing (logout, tracking turned off, or consent not given). */
export async function stopBackground() {
  try {
    if (await Location.hasStartedLocationUpdatesAsync(LOCATION_TASK)) {
      await Location.stopLocationUpdatesAsync(LOCATION_TASK);
    }
  } catch {
    // not running
  }
}
