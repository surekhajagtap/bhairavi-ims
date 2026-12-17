import PlaceIcon from '@mui/icons-material/Place';
import WarningIcon from '@mui/icons-material/WarningAmber';
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Link,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';
import { useQuery } from '@tanstack/react-query';
import { lazy, Suspense } from 'react';

import { api, unwrap, type Schemas } from '../../api/client';
import { ErrorAlert } from '../../components/ErrorAlert';
import { formatDate } from '../../lib/format';
import { time } from './api';

type Route = Schemas['Route'];

// The map (Leaflet, ~45 kB gzipped) loads only when a route is opened, so other pages stay light.
const RouteMap = lazy(() => import('./RouteMap'));

export const mapLink = (lat?: number, lng?: number) => `https://www.google.com/maps?q=${lat},${lng}`;

/** Up to 10 points of the day as one Google Maps route (start, stops, end). */
export function routeLink(r: Route): string | null {
  const pts = r.points ?? [];
  if (pts.length < 2) return null;
  const step = Math.max(1, Math.ceil(pts.length / 10));
  const picked = pts.filter((_, i) => i % step === 0);
  if (picked[picked.length - 1] !== pts[pts.length - 1]) picked.push(pts[pts.length - 1]);
  return `https://www.google.com/maps/dir/${picked.map((p) => `${p.lat},${p.lng}`).join('/')}`;
}

const SOURCE: Record<string, string> = { TASK_START: 'Started', TASK_REACHED: 'Reached', TASK_DONE: 'Done', BACKGROUND: '' };

function minutesText(min?: number) {
  const m = min ?? 0;
  return m >= 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : `${m} min`;
}

/** Route of the day (ADR-005): where the phone was, gaps, and proof for outside-office to-dos. */
export function RouteDialog({ userId, name, date, onClose }: { userId: string; name: string; date: string; onClose(): void }) {
  const route = useQuery({
    queryKey: ['tracking', 'route', userId, date],
    queryFn: () => unwrap(api.GET('/api/v1/tracking/route', { params: { query: { userId, date } } })),
  });
  const r = route.data;
  const pts = r?.points ?? [];
  const link = r ? routeLink(r) : null;
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>
        Route of {name} – {formatDate(date)}
      </DialogTitle>
      <DialogContent>
        {route.error && <ErrorAlert error={route.error} />}
        {r && (
          <Stack spacing={2}>
            {!r.consent && <Alert severity="info">This person has not agreed to location sharing in the app yet.</Alert>}
            {pts.length === 0 ? (
              <Typography color="text.secondary">No location received for this day.</Typography>
            ) : (
              <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', rowGap: 1, alignItems: 'center' }}>
                <Chip label={`First ${time(pts[0].at)}`} />
                <Chip label={`Last ${time(pts[pts.length - 1].at)}`} />
                <Chip label={`About ${r.distanceKm} km travelled`} />
                <Chip label={`${pts.length} points`} variant="outlined" />
                {link && (
                  <Button size="small" variant="contained" startIcon={<PlaceIcon />} href={link} target="_blank" rel="noopener noreferrer">
                    Open route in Google Maps
                  </Button>
                )}
              </Stack>
            )}
            {pts.length > 0 && (
              <Suspense fallback={<Box sx={{ height: 360, bgcolor: 'action.hover', borderRadius: 1 }} />}>
                <RouteMap points={pts} />
              </Suspense>
            )}
            {(r.gaps ?? []).map((g, i) => (
              <Alert key={i} severity="warning" icon={<WarningIcon />}>
                No location for {minutesText(g.minutes)} ({time(g.from)} – {time(g.to)}). The phone may have been off, or location blocked.
              </Alert>
            ))}
            {(r.tasks ?? []).length > 0 && (
              <Box>
                <Typography variant="subtitle1" gutterBottom>
                  Outside-office work
                </Typography>
                <Table size="small" aria-label="Outside work proof">
                  <TableBody>
                    {r.tasks!.map((t, i) => (
                      <TableRow key={i}>
                        <TableCell>{time(t.at)}</TableCell>
                        <TableCell>
                          {SOURCE[t.source!] ?? t.source}: {t.title}
                        </TableCell>
                        <TableCell>
                          {t.metresFromPlace == null
                            ? t.place ?? ''
                            : `${t.metresFromPlace < 1000 ? `${t.metresFromPlace} m` : `${(t.metresFromPlace / 1000).toFixed(1)} km`} from ${t.place ?? 'the place'}`}
                          {t.far && <Chip size="small" color="warning" label="Far from the place" sx={{ ml: 1 }} />}
                        </TableCell>
                        <TableCell>
                          <Link href={mapLink(t.lat, t.lng)} target="_blank" rel="noopener noreferrer">
                            Show on map
                          </Link>
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </Box>
            )}
            {pts.length > 0 && (
              <Box sx={{ maxHeight: 320, overflow: 'auto' }}>
                <Table size="small" stickyHeader aria-label="Points of the day">
                  <TableHead>
                    <TableRow>
                      <TableCell>Time</TableCell>
                      <TableCell>Accuracy</TableCell>
                      <TableCell />
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {pts.map((p, i) => (
                      <TableRow key={i}>
                        <TableCell>
                          {time(p.at)} {SOURCE[p.source!] ? `· ${SOURCE[p.source!]}` : ''}
                          {p.mocked && <Chip size="small" color="error" label="Fake location app" sx={{ ml: 1 }} />}
                        </TableCell>
                        <TableCell>{p.accuracyM == null ? '' : `±${Math.round(p.accuracyM)} m`}</TableCell>
                        <TableCell>
                          <Link href={mapLink(p.lat, p.lng)} target="_blank" rel="noopener noreferrer">
                            Show on map
                          </Link>
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </Box>
            )}
          </Stack>
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  );
}
