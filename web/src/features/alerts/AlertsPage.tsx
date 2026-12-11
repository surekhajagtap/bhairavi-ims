import {
  Alert as MuiAlert,
  Box,
  Button,
  Chip,
  Grid,
  List,
  ListItemButton,
  ListItemText,
  Paper,
  Switch,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';
import { useState } from 'react';
import { useNavigate } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { errorMessage } from '../../lib/errors';
import { formatDateTime } from '../../lib/format';
import { AlertContent } from './AlertContent';
import {
  CHANNEL,
  desktopPopupsSupported,
  turnOnDesktopPopups,
  useAlerts,
  useEmailEvents,
  useMarkRead,
  usePrefs,
  useSetEmailEvent,
  useSetPref,
  type Channel,
} from './api';

/** All my alerts, my channel choices (NTF-03) and, for the owner, which alerts go by email. */
export function AlertsPage() {
  const { can } = useAuth();
  return (
    <>
      <PageHeader title="Alerts" subtitle="Everything the app has told you, and how you want to be told. Alerts are only for office staff, never for investors." />
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 6 }}>
          <AlertList />
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <DesktopPopups />
          <MyChannels />
          {can('SETTINGS:EDIT') && <EmailEvents />}
        </Grid>
      </Grid>
    </>
  );
}

function AlertList() {
  const list = useAlerts(true, 100);
  const markRead = useMarkRead();
  const navigate = useNavigate();
  const items = list.data?.items ?? [];
  return (
    <Paper sx={{ p: 2 }}>
      <Box sx={{ display: 'flex', alignItems: 'center', mb: 1 }}>
        <Typography variant="subtitle1" sx={{ flex: 1 }}>
          My alerts
        </Typography>
        {(list.data?.unread ?? 0) > 0 && <Button size="small" onClick={() => markRead.mutate([])}>Mark all read</Button>}
      </Box>
      <ErrorAlert error={list.error} />
      {items.length === 0 ? (
        <Typography color="text.secondary">No alerts yet.</Typography>
      ) : (
        <List dense disablePadding>
          {items.map((a) => (
            <ListItemButton
              key={a.id}
              onClick={() => {
                if (!a.readAt) markRead.mutate([a.id!]);
                if (a.deepLink) navigate(a.deepLink);
              }}
              sx={{ bgcolor: a.readAt ? undefined : 'action.hover', borderRadius: 1, mb: 0.5 }}
            >
              <ListItemText
                primary={<Typography variant="body2" sx={{ fontWeight: a.readAt ? 400 : 600 }}>{a.title}</Typography>}
                secondary={
                  <>
                    <AlertContent
                      alert={a}
                      onLine={(link) => {
                        if (!a.readAt) markRead.mutate([a.id!]);
                        navigate(link);
                      }}
                    />
                    <Typography component="span" variant="caption" color="text.secondary">
                      {formatDateTime(a.createdAt)}
                    </Typography>
                  </>
                }
              />
              {a.critical && <Chip size="small" color="error" label="Important" sx={{ ml: 1 }} />}
            </ListItemButton>
          ))}
        </List>
      )}
    </Paper>
  );
}

function DesktopPopups() {
  const notify = useNotify();
  const [busy, setBusy] = useState(false);
  const supported = desktopPopupsSupported();
  const on = supported && Notification.permission === 'granted';
  const turnOn = async () => {
    setBusy(true);
    try {
      await turnOnDesktopPopups();
      notify('Desktop pop-ups are on for this computer.');
    } catch (e) {
      notify(errorMessage(e), 'error');
    } finally {
      setBusy(false);
    }
  };
  return (
    <Paper sx={{ p: 2, mb: 2 }}>
      <Typography variant="subtitle1" gutterBottom>
        Desktop pop-ups on this computer
      </Typography>
      {!supported ? (
        <MuiAlert severity="info">
          Pop-ups work in Chrome or Edge on the office computer when the app is opened by its secure (https) address. Here they are not
          available; you still see every alert in the bell.
        </MuiAlert>
      ) : (
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap' }}>
          <Typography variant="body2" sx={{ flex: 1 }}>
            {on ? 'Pop-ups are allowed in this browser. Click again if you reinstalled the browser.' : 'Get a pop-up on the screen even when the app is in another tab.'}
          </Typography>
          <Button variant={on ? 'outlined' : 'contained'} disabled={busy} onClick={() => void turnOn()}>
            {on ? 'Turn on again' : 'Turn on pop-ups'}
          </Button>
        </Box>
      )}
    </Paper>
  );
}

function MyChannels() {
  const prefs = usePrefs();
  const set = useSetPref();
  const notify = useNotify();
  const channels: Channel[] = ['EMAIL', 'WEB', 'PUSH'];
  return (
    <Paper sx={{ p: 2, mb: 2 }}>
      <Typography variant="subtitle1">How I get each alert</Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        Every alert always appears in the bell. Important ones are always sent and cannot be switched off.
      </Typography>
      <ErrorAlert error={prefs.error} />
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell>Alert</TableCell>
            {channels.map((c) => (
              <TableCell key={c} align="center">
                {CHANNEL[c]}
              </TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {(prefs.data ?? []).map((p) => (
            <TableRow key={p.event}>
              <TableCell>
                {p.label} {p.critical && <Chip size="small" color="error" label="Important" sx={{ ml: 0.5 }} />}
              </TableCell>
              {channels.map((c) => (
                <TableCell key={c} align="center" padding="checkbox">
                  <Switch
                    size="small"
                    checked={p.channels?.[c] ?? true}
                    disabled={p.critical || set.isPending}
                    slotProps={{ input: { 'aria-label': `${p.label} by ${CHANNEL[c]}` } }}
                    onChange={(e) =>
                      set.mutate({ event: p.event!, channels: { [c]: e.target.checked } }, { onError: (err) => notify(errorMessage(err), 'error') })
                    }
                  />
                </TableCell>
              ))}
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Paper>
  );
}

/** NTF-03: the owner decides which alerts also go by email to everyone. */
function EmailEvents() {
  const events = useEmailEvents(true);
  const set = useSetEmailEvent();
  return (
    <Paper sx={{ p: 2 }}>
      <Typography variant="subtitle1">Email for the whole office</Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        Switch off an alert here and nobody gets it by email (it still shows in the bell).
      </Typography>
      <ErrorAlert error={events.error} />
      {(events.data ?? []).map((e) => (
        <Box key={e.event} sx={{ display: 'flex', alignItems: 'center' }}>
          <Typography variant="body2" sx={{ flex: 1 }}>
            {e.label}
          </Typography>
          <Switch
            size="small"
            checked={e.enabled ?? true}
            disabled={set.isPending}
            slotProps={{ input: { 'aria-label': `Email: ${e.label}` } }}
            onChange={(ev) => set.mutate({ [e.event!]: ev.target.checked })}
          />
        </Box>
      ))}
    </Paper>
  );
}
