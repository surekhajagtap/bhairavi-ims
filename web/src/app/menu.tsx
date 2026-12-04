import AccountBalanceIcon from '@mui/icons-material/AccountBalance';
import AdminPanelSettingsIcon from '@mui/icons-material/AdminPanelSettings';
import AssessmentIcon from '@mui/icons-material/Assessment';
import BadgeIcon from '@mui/icons-material/Badge';
import ChecklistIcon from '@mui/icons-material/Checklist';
import EventAvailableIcon from '@mui/icons-material/EventAvailable';
import HistoryIcon from '@mui/icons-material/History';
import HomeIcon from '@mui/icons-material/Home';
import PaymentsIcon from '@mui/icons-material/Payments';
import PeopleIcon from '@mui/icons-material/People';
import ReceiptLongIcon from '@mui/icons-material/ReceiptLong';
import SettingsIcon from '@mui/icons-material/Settings';
import type { ReactElement } from 'react';

/**
 * Route and icon for each menu key returned by GET /me. The server decides which keys a user gets
 * (from their rights); the web app only maps them to screens.
 */
export const MENU_ROUTES: Record<string, { path: string; icon: ReactElement }> = {
  home: { path: '/', icon: <HomeIcon /> },
  investors: { path: '/investors', icon: <PeopleIcon /> },
  investments: { path: '/investments', icon: <AccountBalanceIcon /> },
  payouts: { path: '/payouts', icon: <PaymentsIcon /> },
  cheques: { path: '/cheques', icon: <ReceiptLongIcon /> },
  tasks: { path: '/tasks', icon: <ChecklistIcon /> },
  attendance: { path: '/attendance', icon: <EventAvailableIcon /> },
  employees: { path: '/employees', icon: <BadgeIcon /> },
  users: { path: '/users', icon: <AdminPanelSettingsIcon /> },
  reports: { path: '/reports', icon: <AssessmentIcon /> },
  settings: { path: '/settings', icon: <SettingsIcon /> },
  audit: { path: '/activity-log', icon: <HistoryIcon /> },
};
