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
