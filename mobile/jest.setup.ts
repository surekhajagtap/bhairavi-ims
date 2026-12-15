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
  Accuracy: { High: 4 },
  requestForegroundPermissionsAsync: jest.fn(async () => ({ status: (globalThis as never as { __mockLocation: { permission: string } }).__mockLocation.permission })),
  hasServicesEnabledAsync: jest.fn(async () => (globalThis as never as { __mockLocation: { enabled: boolean } }).__mockLocation.enabled),
  getCurrentPositionAsync: jest.fn(async () => (globalThis as never as { __mockLocation: { position: unknown } }).__mockLocation.position),
}));
jest.mock('expo-image-picker', () => ({
  requestCameraPermissionsAsync: jest.fn(async () => ({ granted: true })),
  launchCameraAsync: jest.fn(async () => ({ canceled: false, assets: [{ uri: 'file:///photo.jpg' }] })),
}));
