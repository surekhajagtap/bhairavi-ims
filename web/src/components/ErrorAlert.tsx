import { Alert } from '@mui/material';

import { errorMessage } from '../lib/errors';

export function ErrorAlert({ error }: { error: unknown }) {
  if (!error) return null;
  return (
    <Alert severity="error" sx={{ mb: 2 }}>
      {errorMessage(error)}
    </Alert>
  );
}
