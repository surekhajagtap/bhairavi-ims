import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterEach } from 'vitest';

// Screens are lazy-loaded per route; on a busy machine running all test files in parallel the first render can take
// longer than Testing Library's default 1 s wait, which made the users/investors flows flaky.
configure({ asyncUtilTimeout: 10000 });

// jsdom has no matchMedia; behave like a desktop screen so the permanent side menu renders.
Object.defineProperty(window, 'matchMedia', {
  writable: true,
  value: (query: string) => ({
    matches: query.includes('min-width'),
    media: query,
    onchange: null,
    addEventListener: () => {},
    removeEventListener: () => {},
    addListener: () => {},
    removeListener: () => {},
    dispatchEvent: () => false,
  }),
});

afterEach(() => {
  cleanup();
  localStorage.clear();
});
