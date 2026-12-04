import { Alert, Button, CircularProgress, Dialog, DialogActions, DialogContent, DialogTitle } from '@mui/material';
import { useState } from 'react';

import { ErrorAlert } from '../../components/ErrorAlert';
import { ROLE_LABELS } from '../../lib/format';
import { useBulkPermissions, useCatalog, type Role, type User } from './api';
import { PermissionGrid } from './PermissionGrid';
import { roleDefaults, toRequest, type Selection } from './rights';

/** AUTH-03 bulk apply: give the same rights to several users of one role. Replaces their current rights. */
export function BulkRightsDialog(props: { users: User[]; onClose(): void; onDone(count: number): void }) {
  const roles = [...new Set(props.users.map((u) => u.role))];
  const role = roles.length === 1 ? (roles[0] as Role) : undefined;
  const catalog = useCatalog(role);
  const bulk = useBulkPermissions();
  const [selection, setSelection] = useState<Selection | null>(null);
  const rows = catalog.data ?? [];
  const value = selection ?? roleDefaults(rows);

  const apply = async () => {
    const result = await bulk.mutateAsync({
      userIds: props.users.map((u) => u.id!),
      permissions: toRequest(rows, value),
    });
    props.onDone(result.updated ?? props.users.length);
  };

  return (
    <Dialog open onClose={props.onClose} fullWidth maxWidth="md">
      <DialogTitle>
        Set rights for {props.users.length} user{props.users.length === 1 ? '' : 's'}
      </DialogTitle>
      <DialogContent>
        {!role ? (
          <Alert severity="warning">
            The selected users have different roles. Select users of one role, because each role allows different
            rights.
          </Alert>
        ) : (
          <>
            <Alert severity="info" sx={{ mb: 2 }}>
              {props.users.map((u) => u.name).join(', ')} ({ROLE_LABELS[role]}). Their current rights will be replaced by
              the ticks below.
            </Alert>
            <ErrorAlert error={bulk.error ?? catalog.error} />
            {catalog.isPending ? <CircularProgress /> : <PermissionGrid rows={rows} value={value} onChange={setSelection} />}
          </>
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={props.onClose}>Cancel</Button>
        <Button variant="contained" disabled={!role || bulk.isPending || catalog.isPending} onClick={() => void apply().catch(() => {})}>
          Apply to all
        </Button>
      </DialogActions>
    </Dialog>
  );
}
