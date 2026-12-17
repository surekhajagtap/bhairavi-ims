import * as Location from 'expo-location';

import { session as memorySession } from '../../api/session';
import { mockApi } from '../../test/mockApi';
import { fileStore } from './fileStore';
import { LOCATION_TASK, startBackground, stopBackground } from './background';

type Env = { __mockPush: { environment: string }; __mockLocation: { background?: string; permission: string }; __mockTasks: Record<string, (b: unknown) => Promise<void>> };
const g = globalThis as never as Env;

beforeEach(() => {
  memorySession.setAccessToken('access-1');
  g.__mockPush.environment = 'standalone';
  g.__mockLocation.background = 'granted';
  jest.clearAllMocks();
});
afterEach(() => memorySession.setAccessToken(null));

describe('background location sharing (ADR-005)', () => {
  it('starts with the Android notification and the chosen interval', async () => {
    expect(await startBackground(15)).toBe('on');
    expect(Location.startLocationUpdatesAsync).toHaveBeenCalledWith(
      LOCATION_TASK,
      expect.objectContaining({
        timeInterval: 15 * 60_000,
        foregroundService: expect.objectContaining({ notificationTitle: 'Bhairavi: location sharing on' }),
      }),
    );
  });

  it('is not used in Expo Go or without "Allow all the time"', async () => {
    g.__mockPush.environment = 'storeClient';
    expect(await startBackground(15)).toBe('expo-go');
    g.__mockPush.environment = 'standalone';
    g.__mockLocation.background = 'denied';
    expect(await startBackground(15)).toBe('no-permission');
    expect(Location.startLocationUpdatesAsync).not.toHaveBeenCalled();
  });

  it('the background task sends what Android gives it', async () => {
    const calls = mockApi({
      'GET /api/v1/tracking/config': { body: { enabled: true, intervalMin: 15, consentNeeded: false, activeNow: true } },
      'POST /api/v1/tracking/points': { body: { saved: 1, skipped: 0 } },
    });
    await g.__mockTasks[LOCATION_TASK]({
      data: { locations: [{ timestamp: Date.parse('2027-01-11T04:00:00Z'), coords: { latitude: 20.1, longitude: 74.1, accuracy: 10 }, mocked: false }] },
    });
    const post = calls.find((c) => c.path === '/api/v1/tracking/points');
    expect(post?.body).toEqual({ points: [{ recordedAt: '2027-01-11T04:00:00.000Z', lat: 20.1, lng: 74.1, accuracyM: 10, mocked: false, source: 'BACKGROUND' }] });
  });

  it('stops when it is running', async () => {
    (Location.hasStartedLocationUpdatesAsync as jest.Mock).mockResolvedValueOnce(true);
    await stopBackground();
    expect(Location.stopLocationUpdatesAsync).toHaveBeenCalledWith(LOCATION_TASK);
  });
});

describe('queue on the phone storage', () => {
  it('keeps points across restarts and treats a broken file as empty', async () => {
    const a = fileStore('q-test.json');
    await a.save([{ recordedAt: '2027-01-11T04:00:00Z', lat: 1, lng: 2, source: 'BACKGROUND' }]);
    expect(await fileStore('q-test.json').load()).toHaveLength(1); // a new store = app restarted
    (globalThis as never as { __mockFiles: Record<string, string> }).__mockFiles['file:///documents/q-test.json'] = '{broken';
    expect(await a.load()).toEqual([]);
    await a.save([]);
    expect(await a.load()).toEqual([]);
  });
});
