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

export interface MenuLink {
  key: string;
  label: string;
}

export type MenuEntry = { kind: 'link'; item: MenuLink } | { kind: 'group'; label: string; items: MenuLink[] };

/** Order of the top bar. An object is a submenu; a string is a menu key shown directly in the bar. */
const TOP_BAR: (string | { label: string; keys: string[] })[] = [
  'home',
  { label: 'Investing', keys: ['investors', 'investments', 'payouts'] },
  'cheques',
  { label: 'Team', keys: ['tasks', 'attendance', 'employees'] },
  'reports',
  { label: 'Admin', keys: ['users', 'settings', 'audit'] },
];

/**
 * Arranges the menus the server gave this user into the top bar. Nothing is added that the server did not send.
 * A submenu with a single screen is shown as a direct link, and a menu without a place here goes to the end of the bar.
 */
export function buildMenu(menu: { key?: string; label?: string }[]): MenuEntry[] {
  const left = new Map<string, MenuLink>();
  for (const m of menu) {
    if (m.key && MENU_ROUTES[m.key]) left.set(m.key, { key: m.key, label: m.label ?? m.key });
  }
  const take = (key: string) => {
    const item = left.get(key);
    left.delete(key);
    return item ? [item] : [];
  };
  const entries: MenuEntry[] = TOP_BAR.flatMap((e): MenuEntry[] => {
    if (typeof e === 'string') return take(e).map((item) => ({ kind: 'link', item }));
    const items = e.keys.flatMap(take);
    if (items.length === 0) return [];
    return items.length === 1 ? [{ kind: 'link', item: items[0] }] : [{ kind: 'group', label: e.label, items }];
  });
  return [...entries, ...[...left.values()].map((item): MenuEntry => ({ kind: 'link', item }))];
}

/** Whether the current address belongs to this menu key (detail pages count, e.g. /investors/123). */
export function isCurrent(key: string, pathname: string): boolean {
  const { path } = MENU_ROUTES[key];
  return path === '/' ? pathname === '/' : pathname === path || pathname.startsWith(`${path}/`);
}
