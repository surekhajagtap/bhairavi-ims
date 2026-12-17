import { Alert, Button, CircularProgress, FormControlLabel, Stack, Switch, TextField } from '@mui/material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';

import { api, unwrap, type Schemas } from '../../api/client';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { errorMessage } from '../../lib/errors';

type Tracking = Schemas['TrackingSettings'];

/** Location tracking of staff phones (ADR-005): on / off, when, how often, how long routes are kept. */
export function TrackingTab({ editable }: { editable: boolean }) {
  const q = useQuery({ queryKey: ['settings', 'tracking'], queryFn: () => unwrap(api.GET('/api/v1/settings/tracking')) });
  if (q.isPending) return <CircularProgress />;
  if (q.error) return <ErrorAlert error={q.error} />;
  return <TrackingForm initial={q.data} editable={editable} />;
}

function TrackingForm({ initial, editable }: { initial: Tracking; editable: boolean }) {
  const qc = useQueryClient();
  const notify = useNotify();
  const [v, setV] = useState(initial);
  const save = useMutation({
    mutationFn: () =>
      unwrap(api.PUT('/api/v1/settings/tracking', { body: { enabled: !!v.enabled, mode: 'WORK_HOURS', intervalMin: Number(v.intervalMin), retentionDays: Number(v.retentionDays) } })),
    onSuccess: (data) => {
      qc.setQueryData(['settings', 'tracking'], data);
      notify('Location settings saved.');
    },
    onError: (e) => notify(errorMessage(e), 'error'),
  });
  return (
    <Stack spacing={2} sx={{ maxWidth: 520 }}>
      <Alert severity="info">
        Staff phones send their location while tracking is on. Each person agrees once in the app. Only Admins and the Super Admin
        can see routes (Attendance → Day → Route). Every view is recorded.
      </Alert>
      <FormControlLabel
        control={<Switch checked={!!v.enabled} disabled={!editable} onChange={(e) => setV({ ...v, enabled: e.target.checked })} />}
        label="Location tracking is on"
      />
      <Alert severity="success" variant="outlined">
        <b>When:</b> only in working time – office hours on working days, and only after the person checks in (in the office or out
        on duty) or while an outside-office to-do is open. Never on holidays, weekly off or after office hours.
      </Alert>
      <TextField
        label="Send location every (minutes)"
        type="number"
        value={v.intervalMin}
        disabled={!editable}
        onChange={(e) => setV({ ...v, intervalMin: Number(e.target.value) })}
        slotProps={{ htmlInput: { min: 5, max: 120 } }}
        helperText="5 to 120. Shorter = more battery."
      />
      <TextField
        label="Keep routes for (days)"
        type="number"
        value={v.retentionDays}
        disabled={!editable}
        onChange={(e) => setV({ ...v, retentionDays: Number(e.target.value) })}
        slotProps={{ htmlInput: { min: 7, max: 400 } }}
        helperText="Older points are deleted every night."
      />
      {editable && (
        <div>
          <Button variant="contained" disabled={save.isPending} onClick={() => save.mutate()}>
            Save
          </Button>
        </div>
      )}
    </Stack>
  );
}
