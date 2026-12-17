import { Box, Button, Checkbox, Chip, FormControlLabel, Grid, Paper, Stack, Typography } from '@mui/material';
import { useState } from 'react';
import { Link as RouterLink, useParams } from 'react-router';

import { uploadFile } from '../../api/client';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { errorMessage } from '../../lib/errors';
import { formatDateTime } from '../../lib/format';
import { ActionDialog } from './ActionDialog';
import { dueText, hoursText, PRIORITY_LABEL, slaColor, STATUS_LABEL, useTask, useTaskAction, useTick, type Action } from './api';

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <Box sx={{ display: 'flex', gap: 2, py: 0.75, borderBottom: '1px solid', borderColor: 'divider' }}>
      <Typography color="text.secondary" sx={{ width: 140, flexShrink: 0 }}>
        {label}
      </Typography>
      <Box sx={{ flex: 1 }}>{children}</Box>
    </Box>
  );
}

/** One to-do: what, by when, the checklist, photos, and the next step. */
export function TaskDetailPage() {
  const { id = '' } = useParams();
  const task = useTask(id);
  const tick = useTick();
  const run = useTaskAction();
  const notify = useNotify();
  const [acting, setActing] = useState<Action | null>(null);
  const t = task.data;
  if (task.error) return <ErrorAlert error={task.error} />;
  if (!t) return null;
  const color = slaColor(t);

  const act = (a: Action) =>
    a === 'start'
      ? run.mutate({ id, action: a }, { onSuccess: () => notify('Started.'), onError: (e) => notify(errorMessage(e), 'error') })
      : setActing(a);

  const addPhoto = async (file?: File) => {
    if (!file) return;
    try {
      await uploadFile(file, { path: `/api/v1/tasks/${id}/files`, fields: { kind: 'PHOTO' } });
      notify('Photo added.');
      await task.refetch();
    } catch (e) {
      notify(errorMessage(e), 'error');
    }
  };

  return (
    <>
      <PageHeader title={t.title ?? ''} subtitle={STATUS_LABEL[t.status!]} actions={<Button component={RouterLink} to="/tasks">Back to to-dos</Button>} />
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 7 }}>
          <Paper sx={{ p: 2 }}>
            <Row label="Finish by">
              <strong>{dueText(t.dueAt)}</strong>{' '}
              {color !== 'default' && (
                <Chip size="small" color={color} label={color === 'error' ? 'Late' : color === 'warning' ? 'Time almost over' : 'On time'} sx={{ ml: 1 }} />
              )}
            </Row>
            <Row label="Time given">{t.tatMin ? `${hoursText(t.tatMin)} of office time` : '—'}</Row>
            <Row label="For">{t.assignee?.name}</Row>
            <Row label="From">{t.assigner?.name ?? 'Made by the app'}</Row>
            <Row label="Type">{t.type?.name ?? '—'}</Row>
            <Row label="How urgent">{PRIORITY_LABEL[t.priority!]}</Row>
            {t.outsideOffice && (
              <Row label="Where">
                {t.placeText ?? 'Outside the office'}
                {t.placeLat != null && (
                  <Button size="small" href={`https://www.google.com/maps?q=${t.placeLat},${t.placeLng}`} target="_blank" rel="noopener noreferrer" sx={{ ml: 1 }}>
                    Show on map
                  </Button>
                )}
              </Row>
            )}
            {t.details && (
              <Row label="Details">
                <Typography sx={{ whiteSpace: 'pre-line' }}>{t.details}</Typography>
              </Row>
            )}
            {t.link && (
              <Row label="Open">
                <Button component={RouterLink} to={t.link} size="small">
                  {t.link.startsWith('/payouts') ? 'Payouts' : 'Investor'}
                </Button>
              </Row>
            )}
            {t.doneAt && <Row label="Done on">{formatDateTime(t.doneAt)}{t.doneRemark ? ` – ${t.doneRemark}` : ''}</Row>}
            {t.cantDoReason && <Row label="Could not do">{t.cantDoReason}</Row>}
          </Paper>
        </Grid>
        <Grid size={{ xs: 12, md: 5 }}>
          <Stack spacing={2}>
            {(t.canWork || t.canCheck) && (
              <Paper sx={{ p: 2 }}>
                <Typography variant="subtitle1" gutterBottom>
                  Next step
                </Typography>
                <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', rowGap: 1 }}>
                  {t.canWork && t.status === 'TODO' && <Button variant="outlined" onClick={() => act('start')}>Start</Button>}
                  {t.canWork && <Button variant="contained" color="success" onClick={() => act('done')}>Done</Button>}
                  {t.canWork && <Button color="inherit" onClick={() => act('cant-do')}>Can't do</Button>}
                  {t.canCheck && t.status !== 'CLOSED' && <Button variant="contained" color="success" onClick={() => act('accept')}>Accept</Button>}
                  {t.canCheck && <Button variant="outlined" color="warning" onClick={() => act('reopen')}>Send back</Button>}
                </Stack>
              </Paper>
            )}
            {(t.checklist ?? []).length > 0 && (
              <Paper sx={{ p: 2 }}>
                <Typography variant="subtitle1">Checklist</Typography>
                {t.checklist!.map((c) => (
                  <FormControlLabel
                    key={c.id}
                    sx={{ display: 'flex' }}
                    control={<Checkbox checked={!!c.done} onChange={(e) => tick.mutate({ id, itemId: c.id!, done: e.target.checked })} />}
                    label={c.text}
                  />
                ))}
              </Paper>
            )}
            <Paper sx={{ p: 2 }}>
              <Typography variant="subtitle1" gutterBottom>
                Photos and files
              </Typography>
              {(t.files ?? []).length === 0 && <Typography color="text.secondary">None yet.</Typography>}
              {(t.files ?? []).map((f) => (
                <Typography key={f.id} variant="body2">
                  {f.fileName}
                </Typography>
              ))}
              <Button component="label" variant="outlined" size="small" sx={{ mt: 1 }}>
                Add a photo
                <input hidden type="file" accept="image/jpeg,image/png,application/pdf" onChange={(e) => addPhoto(e.target.files?.[0])} />
              </Button>
            </Paper>
          </Stack>
        </Grid>
      </Grid>
      {acting && <ActionDialog task={t} action={acting} onClose={() => { setActing(null); void task.refetch(); }} />}
    </>
  );
}
