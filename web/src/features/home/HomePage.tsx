import { Card, CardActionArea, CardContent, Grid, Typography } from '@mui/material';
import { Link } from 'react-router';

import { useAuth } from '../../app/auth';
import { MENU_ROUTES } from '../../app/menu';
import { PageHeader } from '../../components/PageHeader';

export function HomePage() {
  const { me } = useAuth();
  const shortcuts = (me?.menu ?? []).filter((m) => m.key !== 'home' && m.key && MENU_ROUTES[m.key]);
  return (
    <>
      <PageHeader title={`Welcome, ${me?.name ?? ''}`} subtitle="The dashboard arrives in release 2. Your screens:" />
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
