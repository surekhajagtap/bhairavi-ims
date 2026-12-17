// In-memory stand-ins for native modules that do not exist under Jest.
const mockStore = new Map<string, string>();

jest.mock('expo-secure-store', () => ({
  getItemAsync: jest.fn(async (k: string) => mockStore.get(k) ?? null),
  setItemAsync: jest.fn(async (k: string, v: string) => {
    mockStore.set(k, v);
  }),
  deleteItemAsync: jest.fn(async (k: string) => {
    mockStore.delete(k);
  }),
}));

jest.mock('expo-crypto', () => ({ randomUUID: () => '0b7c6d1e-0000-4000-8000-000000000001', getRandomBytes: (n: number) => new Uint8Array(n) }));

(globalThis as { __secureStore?: Map<string, string> }).__secureStore = mockStore;

afterEach(() => {
  mockStore.clear();
});

// SafeAreaProvider waits for native insets, which Jest never sends; use the library's own mock.
jest.mock('react-native-safe-area-context', () => require('react-native-safe-area-context/jest/mock').default);

// GPS and camera: tests set the answers on these objects.
const mockLocation = {
  permission: 'granted' as 'granted' | 'denied',
  enabled: true,
  position: { coords: { latitude: 20.548, longitude: 74.228, accuracy: 8 }, mocked: false } as unknown,
};
(globalThis as { __mockLocation?: typeof mockLocation }).__mockLocation = mockLocation;
jest.mock('expo-location', () => ({
  requestForegroundPermissionsAsync: jest.fn(async () => ({ status: (globalThis as never as { __mockLocation: { permission: string } }).__mockLocation.permission })),
  hasServicesEnabledAsync: jest.fn(async () => (globalThis as never as { __mockLocation: { enabled: boolean } }).__mockLocation.enabled),
  getCurrentPositionAsync: jest.fn(async () => (globalThis as never as { __mockLocation: { position: unknown } }).__mockLocation.position),
  Accuracy: { High: 4, Balanced: 3 },
  requestBackgroundPermissionsAsync: jest.fn(async () => ({ status: (globalThis as never as { __mockLocation: { background?: string } }).__mockLocation.background ?? 'granted' })),
  hasStartedLocationUpdatesAsync: jest.fn(async () => false),
  startLocationUpdatesAsync: jest.fn(async () => undefined),
  stopLocationUpdatesAsync: jest.fn(async () => undefined),
}));

// Background tasks: the defined task is kept so tests can call it like Android would.
jest.mock('expo-task-manager', () => {
  const tasks: Record<string, (body: unknown) => Promise<void>> = {};
  (globalThis as { __mockTasks?: typeof tasks }).__mockTasks = tasks;
  return {
    defineTask: jest.fn((name: string, fn: (body: unknown) => Promise<void>) => {
      tasks[name] = fn;
    }),
    isTaskDefined: jest.fn((name: string) => name in tasks),
  };
});

// Phone storage: files kept in memory.
jest.mock('expo-file-system', () => {
  const files: Record<string, string> = {};
  (globalThis as { __mockFiles?: typeof files }).__mockFiles = files;
  class File {
    uri: string;
    constructor(...parts: (string | { uri: string })[]) {
      this.uri = parts.map((p) => (typeof p === 'string' ? p : p.uri)).join('/');
    }
    get exists() {
      return this.uri in files;
    }
    create() {
      files[this.uri] = '';
    }
    delete() {
      delete files[this.uri];
    }
    async text() {
      return files[this.uri] ?? '';
    }
    async write(content: string) {
      files[this.uri] = content;
    }
  }
  return { File, Paths: { document: { uri: 'file:///documents' } } };
});
jest.mock('expo-image-picker', () => ({
  requestCameraPermissionsAsync: jest.fn(async () => ({ granted: true })),
  launchCameraAsync: jest.fn(async () => ({ canceled: false, assets: [{ uri: 'file:///photo.jpg' }] })),
}));

// Push: tests run as the installed app (not Expo Go) unless they change this.
const mockPush = { environment: 'standalone', permission: 'granted', token: 'fcm-token-1' };
(globalThis as { __mockPush?: typeof mockPush }).__mockPush = mockPush;
jest.mock('expo-constants', () => {
  const push = () => (globalThis as never as { __mockPush: { environment: string } }).__mockPush;
  return {
    __esModule: true,
    ExecutionEnvironment: { StoreClient: 'storeClient', Standalone: 'standalone', Bare: 'bare' },
    default: { get executionEnvironment() { return push().environment; }, expoConfig: {} },
  };
});
jest.mock('expo-notifications', () => {
  const push = () => (globalThis as never as { __mockPush: { permission: string; token: string } }).__mockPush;
  return {
    AndroidImportance: { HIGH: 4 },
    setNotificationHandler: jest.fn(),
    setNotificationChannelAsync: jest.fn(async () => null),
    getPermissionsAsync: jest.fn(async () => ({ granted: push().permission === 'granted', status: push().permission })),
    requestPermissionsAsync: jest.fn(async () => ({ status: push().permission })),
    getDevicePushTokenAsync: jest.fn(async () => ({ type: 'android', data: push().token })),
  };
});
