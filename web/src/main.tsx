// Fonts are served by our own site: the security policy (infra/Caddyfile) blocks other font hosts.
import '@fontsource/poppins/300.css';
import '@fontsource/poppins/400.css';
import '@fontsource/poppins/500.css';
import '@fontsource/poppins/600.css';
import './styles/global.css';

import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';

import { App } from './app/App';
import { tokenValue } from './styles/token';

document.querySelector('meta[name="theme-color"]')?.setAttribute('content', tokenValue('--bh-brand'));

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
