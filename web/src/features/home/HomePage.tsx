import { Box, Card, CardActionArea, CardContent, Grid, Paper, Typography } from '@mui/material';
import { Link } from 'react-router';

import { useAuth } from '../../app/auth';
import { MENU_ROUTES } from '../../app/menu';
import { PageHeader } from '../../components/PageHeader';
import { formatDate, ROLE_LABELS } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { useMyEmployee } from '../employees/api';

export function HomePage() {
  const { me } = useAuth();
  const shortcuts = (me?.menu ?? []).filter((m) => m.key !== 'home' && m.key && MENU_ROUTES[m.key]);
  return (
    <>
      <PageHeader title={`Welcome, ${me?.name ?? ''}`} subtitle="The dashboard arrives in release 2." />
      {me?.role !== 'SUPER_ADMIN' && <MyDetails />}
      <Typography variant="subtitle1" sx={{ mb: 1 }}>
        Your screens
      </Typography>
      <Grid container spacing={2}>
        {shortcuts.map((m) => (
          <Grid key={m.key} size={{ xs: 12, sm: 6, md: 4, lg: 3 }}>
            <Card>
              <CardActionArea component={Link} to={MENU_ROUTES[m.key!].path}>
                <CardContent sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
                  {MENU_ROUTES[m.key!].icon}
                  <Typography>{m.label}</Typography>
                </CardContent>
              </CardActionArea>
            </Card>
          </Grid>
        ))}
      </Grid>
    </>
  );
}

/** EMP-02: my own details and salary. Today's work is added with the to-do list. */
function MyDetails() {
  const mine = useMyEmployee();
  const e = mine.data;
  if (!e) return null;
  const items: [string, string][] = [
    ['Role', ROLE_LABELS[e.role ?? ''] ?? e.role ?? ''],
    ['Joined', formatDate(e.joiningDate) || '—'],
    ['Monthly salary', e.salary == null ? 'Not set' : formatRupees(e.salary)],
    ['Mobile', e.mobile ?? ''],
  ];
  return (
    <Paper sx={{ p: 2, mb: 3 }}>
      <Typography variant="subtitle1" gutterBottom>
        My details
      </Typography>
      <Box sx={{ display: 'flex', gap: 4, flexWrap: 'wrap' }}>
        {items.map(([label, value]) => (
          <Box key={label}>
            <Typography variant="body2" color="text.secondary">
              {label}
            </Typography>
            <Typography>{value}</Typography>
          </Box>
        ))}
      </Box>
    </Paper>
  );
}
