import { lazy, type ReactNode } from 'react';
import { createBrowserRouter, Navigate, type RouteObject } from 'react-router';

import { LoginPage } from '../features/auth/LoginPage';
import { HomePage } from '../features/home/HomePage';
import { ComingSoonPage } from '../features/placeholder/ComingSoonPage';
import { AppLayout } from './AppLayout';
import { RequireAuth, RequireMenu } from './guards';

// Feature screens load on first visit, so the login page stays small.
const UsersPage = lazy(() => import('../features/users/UsersPage').then((m) => ({ default: m.UsersPage })));
const UserDetailPage = lazy(() => import('../features/users/UserDetailPage').then((m) => ({ default: m.UserDetailPage })));
const SettingsPage = lazy(() => import('../features/settings/SettingsPage').then((m) => ({ default: m.SettingsPage })));
const AuditLogPage = lazy(() => import('../features/audit/AuditLogPage').then((m) => ({ default: m.AuditLogPage })));

const guarded = (menuKey: string, element: ReactNode) => <RequireMenu menuKey={menuKey}>{element}</RequireMenu>;

/** Screens of later R1 weeks (TRD build plan) show a placeholder until built. */
const soon = (menuKey: string, title: string, week: string): RouteObject => ({
  path: menuKey,
  element: guarded(menuKey, <ComingSoonPage title={title} week={week} />),
});

export const routes: RouteObject[] = [
  { path: '/login', element: <LoginPage /> },
  {
    path: '/',
    element: (
      <RequireAuth>
        <AppLayout />
      </RequireAuth>
    ),
    children: [
      { index: true, element: <HomePage /> },
      { path: 'users', element: guarded('users', <UsersPage />) },
      { path: 'users/:id', element: guarded('users', <UserDetailPage />) },
      { path: 'settings', element: guarded('settings', <SettingsPage />) },
      { path: 'activity-log', element: guarded('audit', <AuditLogPage />) },
      soon('investors', 'Investors', 'week 2'),
      soon('investments', 'Investments', 'week 2'),
      soon('payouts', 'Payouts', 'week 3'),
      soon('cheques', 'Cheque register', 'week 2'),
      soon('tasks', 'To-dos', 'week 3'),
      soon('attendance', 'Attendance', 'week 4'),
      soon('employees', 'Employees', 'week 3'),
      soon('reports', 'Reports', 'week 4'),
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
];

export const createRouter = () => createBrowserRouter(routes);
