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
const InvestorsPage = lazy(() => import('../features/investors/InvestorsPage').then((m) => ({ default: m.InvestorsPage })));
const InvestorDetailPage = lazy(() =>
  import('../features/investors/InvestorDetailPage').then((m) => ({ default: m.InvestorDetailPage })),
);
const InvestmentsPage = lazy(() =>
  import('../features/investments/InvestmentsPage').then((m) => ({ default: m.InvestmentsPage })),
);
const InvestmentFormPage = lazy(() =>
  import('../features/investments/InvestmentFormPage').then((m) => ({ default: m.InvestmentFormPage })),
);
const InvestmentDetailPage = lazy(() =>
  import('../features/investments/InvestmentDetailPage').then((m) => ({ default: m.InvestmentDetailPage })),
);
const ChequesPage = lazy(() => import('../features/cheques/ChequesPage').then((m) => ({ default: m.ChequesPage })));
const EmployeesPage = lazy(() => import('../features/employees/EmployeesPage').then((m) => ({ default: m.EmployeesPage })));
const EmployeeDetailPage = lazy(() =>
  import('../features/employees/EmployeeDetailPage').then((m) => ({ default: m.EmployeeDetailPage })),
);
const AttendancePage = lazy(() => import('../features/attendance/AttendancePage').then((m) => ({ default: m.AttendancePage })));
const TasksPage = lazy(() => import('../features/tasks/TasksPage').then((m) => ({ default: m.TasksPage })));
const TaskDetailPage = lazy(() => import('../features/tasks/TaskDetailPage').then((m) => ({ default: m.TaskDetailPage })));
const PayoutsPage = lazy(() => import('../features/payouts/PayoutsPage').then((m) => ({ default: m.PayoutsPage })));
const AlertsPage = lazy(() => import('../features/alerts/AlertsPage').then((m) => ({ default: m.AlertsPage })));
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
      { path: 'investors', element: guarded('investors', <InvestorsPage />) },
      { path: 'investors/:id', element: guarded('investors', <InvestorDetailPage />) },
      { path: 'investments', element: guarded('investments', <InvestmentsPage />) },
      { path: 'investments/new', element: guarded('investments', <InvestmentFormPage />) },
      { path: 'investments/:id', element: guarded('investments', <InvestmentDetailPage />) },
      { path: 'investments/:id/edit', element: guarded('investments', <InvestmentFormPage />) },
      { path: 'payouts', element: guarded('payouts', <PayoutsPage />) },
      { path: 'alerts', element: <AlertsPage /> },
      { path: 'cheques', element: guarded('cheques', <ChequesPage />) },
      { path: 'tasks', element: guarded('tasks', <TasksPage />) },
      { path: 'tasks/:id', element: guarded('tasks', <TaskDetailPage />) },
      { path: 'attendance', element: guarded('attendance', <AttendancePage />) },
      { path: 'employees', element: guarded('employees', <EmployeesPage />) },
      { path: 'employees/:id', element: guarded('employees', <EmployeeDetailPage />) },
      soon('reports', 'Reports', 'week 4'),
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
];

export const createRouter = () => createBrowserRouter(routes);
