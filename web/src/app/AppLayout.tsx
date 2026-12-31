import MenuIcon from '@mui/icons-material/Menu';
import { AppBar, Box, Container, Drawer, IconButton, LinearProgress, Toolbar, Typography, useMediaQuery } from '@mui/material';
import { useTheme } from '@mui/material/styles';
import { Suspense, useMemo, useState } from 'react';
import { Link, Outlet } from 'react-router';

import { AlertBell } from '../features/alerts/AlertBell';
import { useAuth } from './auth';
import { InvestorSearch } from './InvestorSearch';
import { buildMenu } from './menu';
import { DrawerMenu, TopMenu } from './TopMenu';
import { UserMenu } from './UserMenu';

/** Burgundy top bar with the menu, search, alerts and account, and the page below it. */
export function AppLayout() {
  const { me } = useAuth();
  const theme = useTheme();
  const desktop = useMediaQuery(theme.breakpoints.up('lg'));
  const [drawerOpen, setDrawerOpen] = useState(false);
  const entries = useMemo(() => buildMenu(me?.menu ?? []), [me]);

  return (
    <Box sx={{ minHeight: '100vh' }}>
      <AppBar
        position="sticky"
        elevation={0}
        sx={{
          border: 0,
          borderRadius: 0,
          bgcolor: 'var(--bh-brand)',
          color: 'var(--bh-on-brand)',
          '& :focus-visible': { outlineColor: 'var(--bh-action)' },
        }}
      >
        <Container maxWidth={false} sx={{ maxWidth: 1360 }}>
          <Toolbar disableGutters sx={{ gap: 1, minHeight: { xs: 60 } }}>
            {!desktop && (
              <IconButton edge="start" color="inherit" aria-label="Open menu" onClick={() => setDrawerOpen(true)}>
                <MenuIcon />
              </IconButton>
            )}
            <Typography
              component={Link}
              to="/"
              sx={{ fontSize: 20, fontWeight: 500, whiteSpace: 'nowrap', color: 'inherit', textDecoration: 'none' }}
            >
              Bhairavi Investor’s
            </Typography>
            {desktop && <TopMenu entries={entries} />}
            <Box sx={{ flex: 1 }} />
            {desktop && <InvestorSearch />}
            <AlertBell />
            <UserMenu />
          </Toolbar>
        </Container>
      </AppBar>
      {!desktop && (
        <Drawer open={drawerOpen} onClose={() => setDrawerOpen(false)} slotProps={{ paper: { sx: { width: 280, borderRadius: 0 } } }}>
          <Box sx={{ p: 2, bgcolor: 'var(--bh-brand)', color: 'var(--bh-on-brand)', display: 'flex' }}>
            <InvestorSearch onSearch={() => setDrawerOpen(false)} />
          </Box>
          <DrawerMenu entries={entries} onNavigate={() => setDrawerOpen(false)} />
        </Drawer>
      )}
      <Container component="main" maxWidth={false} sx={{ maxWidth: 1360, pt: { xs: 2, md: 3 }, pb: 5 }}>
        <Suspense fallback={<LinearProgress />}>
          <Outlet />
        </Suspense>
      </Container>
    </Box>
  );
}
