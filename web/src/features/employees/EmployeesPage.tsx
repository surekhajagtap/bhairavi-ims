import AddIcon from '@mui/icons-material/Add';
import { Box, Button, Chip, Paper, Typography, useMediaQuery, useTheme } from '@mui/material';
import { DataGrid, type GridColDef } from '@mui/x-data-grid';
import { useState } from 'react';
import { useNavigate } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { formatDate, formatDateTime, ROLE_LABELS } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { useEmployees, type Employee } from './api';
import { EmployeeDialog } from './EmployeeDialog';

/** EMP-03: everyone on staff, with monthly salary for those allowed to see it. */
export function EmployeesPage() {
  const { me, can } = useAuth();
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const navigate = useNavigate();
  const notify = useNotify();
  const list = useEmployees();
  const [creating, setCreating] = useState(false);
  const rows = list.data ?? [];
  const showSalary = can('EMPLOYEE:SALARY_VIEW');
  const total = rows.filter((r) => r.active).reduce((t, r) => t + (r.salary ?? 0), 0);

  const columns: GridColDef<Employee>[] = [
    { field: 'name', headerName: 'Name', flex: 1, minWidth: 160 },
    { field: 'role', headerName: 'Role', width: 120, valueFormatter: (v: string) => ROLE_LABELS[v] ?? v },
    { field: 'mobile', headerName: 'Mobile', width: 130 },
    { field: 'joiningDate', headerName: 'Joined', width: 115, valueFormatter: (v: string | undefined) => formatDate(v) },
    ...(showSalary
      ? [{ field: 'salary', headerName: 'Monthly salary', width: 150, align: 'right', headerAlign: 'right', valueFormatter: (v: number | undefined) => (v == null ? '—' : formatRupees(v)) } as GridColDef<Employee>]
      : []),
    { field: 'active', headerName: 'Status', width: 110, renderCell: ({ value }) => <Chip size="small" label={value ? 'Active' : 'Inactive'} color={value ? 'success' : 'default'} /> },
    { field: 'lastLoginAt', headerName: 'Last login', width: 170, valueFormatter: (v: string | undefined) => formatDateTime(v) },
  ];

  return (
    <>
      <PageHeader
        title="Employees"
        subtitle="Office staff with their details. Click a name to see documents or make changes."
        actions={
          can('EMPLOYEE:CREATE') && (
            <Button variant="contained" startIcon={<AddIcon />} onClick={() => setCreating(true)}>
              New employee
            </Button>
          )
        }
      />
      <ErrorAlert error={list.error} />
      <Paper>
        <DataGrid
          rows={rows}
          columns={columns}
          getRowId={(r) => r.id!}
          loading={list.isPending}
          autoHeight
          density="compact"
          disableRowSelectionOnClick
          columnVisibilityModel={phone ? { role: false, joiningDate: false, lastLoginAt: false } : {}}
          onRowClick={({ row }) => navigate(`/employees/${row.id}`)}
          initialState={{ sorting: { sortModel: [{ field: 'name', sort: 'asc' }] } }}
          pageSizeOptions={[25, 50, 100]}
          slots={{
            noRowsOverlay: () => (
              <Box sx={{ height: '100%', display: 'grid', placeItems: 'center', p: 3 }}>
                <Typography color="text.secondary">No employees yet.</Typography>
              </Box>
            ),
          }}
          sx={{ border: 0, minHeight: 200, '& .MuiDataGrid-row': { cursor: 'pointer' } }}
        />
      </Paper>
      {showSalary && rows.length > 0 && (
        <Typography variant="body2" color="text.secondary" sx={{ mt: 1, textAlign: 'right' }}>
          Total monthly salary of active employees: <strong>{formatRupees(total)}</strong>
        </Typography>
      )}
      {creating && (
        <EmployeeDialog
          myRole={me?.role}
          bosses={rows.filter((r) => r.active && (r.role === 'MANAGER' || r.role === 'ADMIN'))}
          onClose={() => setCreating(false)}
          onSaved={(e) => {
            setCreating(false);
            notify(`${e.name} added. They can now log in with their mobile and the first password.`);
            navigate(`/employees/${e.id}`);
          }}
        />
      )}
    </>
  );
}
