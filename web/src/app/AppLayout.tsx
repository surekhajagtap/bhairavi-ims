import LogoutIcon from '@mui/icons-material/Logout';
import MenuIcon from '@mui/icons-material/Menu';
import {
  AppBar,
  Box,
  Divider,
  Drawer,
  IconButton,
  LinearProgress,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Toolbar,
  Tooltip,
  Typography,
  useMediaQuery,
} from '@mui/material';
import { useTheme } from '@mui/material/styles';
import { Suspense, useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router';

import { AlertBell } from '../features/alerts/AlertBell';
import { ROLE_LABELS } from '../lib/format';
import { useAuth } from './auth';
import { MENU_ROUTES } from './menu';

const DRAWER_WIDTH = 240;

export function AppLayout() {
  const { me, logout } = useAuth();
  const theme = useTheme();
  const desktop = useMediaQuery(theme.breakpoints.up('md'));
  const [mobileOpen, setMobileOpen] = useState(false);
  const location = useLocation();

  const items = (me?.menu ?? []).filter((m) => m.key && MENU_ROUTES[m.key]);

  const drawer = (
    <Box component="nav" aria-label="Main menu">
      <Toolbar>
        <Typography variant="subtitle1" color="primary" sx={{ fontWeight: 700 }}>
          Bhairavi Investor&apos;s
        </Typography>
      </Toolbar>
      <Divider />
      <List dense>
        {items.map((item) => {
          const route = MENU_ROUTES[item.key!];
          const selected = route.path === '/' ? location.pathname === '/' : location.pathname.startsWith(route.path);
          return (
            <ListItemButton
              key={item.key}
              component={NavLink}
              to={route.path}
              selected={selected}
              onClick={() => setMobileOpen(false)}
            >
              <ListItemIcon sx={{ minWidth: 36 }}>{route.icon}</ListItemIcon>
              <ListItemText primary={item.label} />
            </ListItemButton>
          );
        })}
      </List>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <AppBar
        position="fixed"
        color="inherit"
        elevation={0}
        sx={{ borderBottom: 1, borderColor: 'divider', zIndex: (t) => t.zIndex.drawer + 1 }}
      >
        <Toolbar>
          {!desktop && (
            <IconButton edge="start" aria-label="Open menu" onClick={() => setMobileOpen(true)} sx={{ mr: 1 }}>
              <MenuIcon />
            </IconButton>
          )}
          <Box sx={{ flex: 1 }} />
          <AlertBell />
          <Box sx={{ textAlign: 'right', mx: 1 }}>
            <Typography variant="body2" sx={{ fontWeight: 600 }}>
              {me?.name}
            </Typography>
            <Typography variant="caption" color="text.secondary">
              {ROLE_LABELS[me?.role ?? ''] ?? me?.role}
            </Typography>
          </Box>
          <Tooltip title="Log out">
            <IconButton aria-label="Log out" onClick={() => void logout()}>
              <LogoutIcon />
            </IconButton>
          </Tooltip>
        </Toolbar>
      </AppBar>
      {desktop ? (
        <Drawer
          variant="permanent"
          sx={{ width: DRAWER_WIDTH, flexShrink: 0, '& .MuiDrawer-paper': { width: DRAWER_WIDTH } }}
        >
          {drawer}
        </Drawer>
      ) : (
        <Drawer open={mobileOpen} onClose={() => setMobileOpen(false)} sx={{ '& .MuiDrawer-paper': { width: DRAWER_WIDTH } }}>
          {drawer}
        </Drawer>
      )}
      <Box component="main" sx={{ flex: 1, p: { xs: 2, md: 3 }, minWidth: 0 }}>
        <Toolbar />
        <Suspense fallback={<LinearProgress />}>
          <Outlet />
        </Suspense>
      </Box>
    </Box>
  );
}
