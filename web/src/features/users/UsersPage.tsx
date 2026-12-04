import AddIcon from '@mui/icons-material/Add';
import RuleIcon from '@mui/icons-material/Rule';
import { Button, Chip, Paper } from '@mui/material';
import { DataGrid, type GridColDef, type GridRowSelectionModel } from '@mui/x-data-grid';
import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { formatDateTime, ROLE_LABELS } from '../../lib/format';
import { useUsers, type User } from './api';
import { BulkRightsDialog } from './BulkRightsDialog';
import { CreateUserDialog } from './CreateUserDialog';
import { manageableRoles } from './schemas';

const EMPTY_SELECTION: GridRowSelectionModel = { type: 'include', ids: new Set() };

export function UsersPage() {
  const { me, can } = useAuth();
  const navigate = useNavigate();
  const notify = useNotify();
  const users = useUsers();
  const [creating, setCreating] = useState(false);
  const [bulkUsers, setBulkUsers] = useState<User[] | null>(null);
  const [selection, setSelection] = useState<GridRowSelectionModel>(EMPTY_SELECTION);

  const roles = manageableRoles(me?.role);
  const canCreate = can('USER:CREATE') && roles.length > 0;
  const canSetRights = can('USER:PERMISSIONS') && roles.length > 0;
  const rows = useMemo(() => users.data ?? [], [users.data]);
  const names = useMemo(() => new Map(rows.map((u) => [u.id, u.name])), [rows]);

  const columns: GridColDef<User>[] = [
    { field: 'name', headerName: 'Name', flex: 1, minWidth: 160 },
    { field: 'mobile', headerName: 'Mobile', width: 130 },
    { field: 'email', headerName: 'Email', flex: 1, minWidth: 180 },
    { field: 'role', headerName: 'Role', width: 120, valueFormatter: (v: string) => ROLE_LABELS[v] ?? v },
    { field: 'reportsTo', headerName: 'Reports to', width: 150, valueGetter: (v: string | undefined) => (v ? names.get(v) : '') },
    {
      field: 'active',
      headerName: 'Status',
      width: 110,
      renderCell: ({ value }) => <Chip size="small" label={value ? 'Active' : 'Inactive'} color={value ? 'success' : 'default'} />,
    },
    { field: 'lastLoginAt', headerName: 'Last login', width: 170, valueFormatter: (v: string) => formatDateTime(v) },
  ];

  const selectedUsers = rows.filter((u) => selection.ids.has(u.id!));
  const selectable = (u: User) => Boolean(u.active && u.id !== me?.id && roles.includes(u.role as never));

  return (
    <>
      <PageHeader
        title="Users and rights"
        subtitle="Logins for office staff. Each user sees only the menus and actions you tick."
        actions={
          <>
            {canSetRights && (
              <Button startIcon={<RuleIcon />} disabled={selectedUsers.length === 0} onClick={() => setBulkUsers(selectedUsers)}>
                Set rights for selected
              </Button>
            )}
            {canCreate && (
              <Button variant="contained" startIcon={<AddIcon />} onClick={() => setCreating(true)}>
                New user
              </Button>
            )}
          </>
        }
      />
      <ErrorAlert error={users.error} />
      <Paper>
        <DataGrid
          rows={rows}
          columns={columns}
          loading={users.isPending}
          autoHeight
          density="compact"
          checkboxSelection={canSetRights}
          isRowSelectable={({ row }) => selectable(row)}
          rowSelectionModel={selection}
          onRowSelectionModelChange={setSelection}
          disableRowSelectionOnClick
          onRowClick={({ row }) => navigate(`/users/${row.id}`)}
          initialState={{ sorting: { sortModel: [{ field: 'name', sort: 'asc' }] } }}
          pageSizeOptions={[25, 50, 100]}
          sx={{ border: 0, '& .MuiDataGrid-row': { cursor: 'pointer' } }}
        />
      </Paper>
      {creating && (
        <CreateUserDialog
          open
          roles={roles}
          users={rows}
          onClose={() => setCreating(false)}
          onCreated={(u) => {
            setCreating(false);
            notify(`${u.name} created with the ${ROLE_LABELS[u.role ?? '']} default rights.`);
            navigate(`/users/${u.id}`);
          }}
        />
      )}
      {bulkUsers && (
        <BulkRightsDialog
          users={bulkUsers}
          onClose={() => setBulkUsers(null)}
          onDone={(n) => {
            setBulkUsers(null);
            setSelection(EMPTY_SELECTION);
            notify(`Rights saved for ${n} user${n === 1 ? '' : 's'}.`);
          }}
        />
      )}
    </>
  );
}
