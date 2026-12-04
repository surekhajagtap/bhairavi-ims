import { Alert } from '@mui/material';

export function NoAccess() {
  return (
    <Alert severity="warning" sx={{ m: 3 }}>
      You do not have the right to open this page. Ask the owner to give you access.
    </Alert>
  );
}
