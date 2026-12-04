import { Box, CircularProgress } from '@mui/material';
import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router';

import { NoAccess } from '../components/NoAccess';
import { useAuth } from './auth';

export function FullPageSpinner() {
  return (
    <Box sx={{ display: 'grid', placeItems: 'center', height: '100vh' }}>
      <CircularProgress aria-label="Loading" />
    </Box>
  );
}

/** Sends anonymous users to /login, remembering where they wanted to go. */
export function RequireAuth({ children }: { children: ReactNode }) {
  const { status } = useAuth();
  const location = useLocation();
  if (status === 'loading') return <FullPageSpinner />;
  if (status === 'anonymous') {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  return children;
}

/** Shows a "no access" page when the user lacks the menu's permission (the API also refuses with 403). */
export function RequireMenu({ menuKey, children }: { menuKey: string; children: ReactNode }) {
  const { me } = useAuth();
  const allowed = me?.menu?.some((m) => m.key === menuKey);
  return allowed ? children : <NoAccess />;
}
