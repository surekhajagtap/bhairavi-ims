import { Box, Dialog, DialogContent, DialogTitle, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography } from '@mui/material';
import { DataGrid, type GridColDef, type GridPaginationModel } from '@mui/x-data-grid';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useMemo, useState } from 'react';
import { useSearchParams } from 'react-router';

import { api, unwrap, type Schemas } from '../../api/client';
import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { PageHeader } from '../../components/PageHeader';
import { formatDateTime } from '../../lib/format';
import { useUsers } from '../users/api';
import { changes, show } from './diff';

type Entry = Schemas['Entry'];

const ENTITIES = ['USER', 'USER_PERMISSION', 'TRUSTED_DEVICE', 'FIRM_SETTINGS', 'HOLIDAY', 'FILE'];
const ACTIONS = ['CREATE', 'UPDATE', 'DELETE', 'LOGIN', 'LOGIN_FAILED', 'LOGOUT', 'OTP_SENT', 'EXPORT', 'APPROVE'];

/** AUD-01/02: who changed what and when, with before/after values. Filters live in the URL. */
export function AuditLogPage() {
  const { can } = useAuth();
  const [params, setParams] = useSearchParams();
  const filters = {
    from: params.get('from') ?? '',
    to: params.get('to') ?? '',
    userId: params.get('userId') ?? '',
    entity: params.get('entity') ?? '',
    action: params.get('action') ?? '',
  };
  const page = Number(params.get('page') ?? 0);
  const size = Number(params.get('size') ?? 50);
  const [open, setOpen] = useState<Entry | null>(null);

  const canSeeUsers = can('USER:VIEW');
  const users = useUsers(canSeeUsers);
  const names = useMemo(() => new Map((users.data ?? []).map((u) => [u.id, u.name])), [users.data]);

  const log = useQuery({
    queryKey: ['audit-log', filters, page, size],
    queryFn: () =>
      unwrap(
        api.GET('/api/v1/audit-log', {
          params: {
            query: {
              from: filters.from || undefined,
              to: filters.to || undefined,
              userId: filters.userId || undefined,
              entity: filters.entity || undefined,
              action: filters.action || undefined,
              page,
              size,
            },
          },
        }),
      ),
    placeholderData: keepPreviousData,
  });

  const setFilter = (key: keyof typeof filters, value: string) => {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value);
    else next.delete(key);
    next.delete('page');
    setParams(next, { replace: true });
  };

  const setPage = (m: GridPaginationModel) => {
    const next = new URLSearchParams(params);
    next.set('page', String(m.page));
    next.set('size', String(m.pageSize));
    setParams(next, { replace: true });
  };

  const name = (id: string) => names.get(id) ?? id.slice(0, 8);
  // Login, OTP and logout happen before the user is authenticated, so the server stores no actor;
  // the user is the record itself (or the device owner).
  const actor = (row: Entry) => {
    if (row.actorId) return name(row.actorId);
    const self = row.entityType === 'USER' ? row.entityId : (row.after as { userId?: string } | null)?.userId;
    return self ? name(self) : 'System';
  };

  const columns: GridColDef<Entry>[] = [
    { field: 'at', headerName: 'When (IST)', width: 170, sortable: false, valueFormatter: (v: string) => formatDateTime(v) },
    { field: 'actorId', headerName: 'By', width: 150, sortable: false, valueGetter: (_v, row) => actor(row) },
    { field: 'action', headerName: 'Action', width: 130, sortable: false },
    { field: 'entityType', headerName: 'Record', width: 150, sortable: false },
    {
      field: 'summary',
      headerName: 'Changes',
      flex: 1,
      minWidth: 220,
      sortable: false,
      valueGetter: (_v, row) =>
        changes(row.before, row.after)
          .map((c) => c.field)
          .join(', '),
    },
    { field: 'ip', headerName: 'IP', width: 130, sortable: false },
  ];

  const dateField = (key: 'from' | 'to', label: string) => (
    <TextField
      type="date"
      label={label}
      value={filters[key]}
      onChange={(e) => setFilter(key, e.target.value)}
      slotProps={{ inputLabel: { shrink: true } }}
      sx={{ maxWidth: 180 }}
    />
  );

  return (
    <>
      <PageHeader title="Activity log" subtitle="Every change, login and export. Entries cannot be edited or deleted." />
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} sx={{ mb: 2 }}>
        {dateField('from', 'From')}
        {dateField('to', 'To')}
        {canSeeUsers && (
          <TextField select label="User" value={filters.userId} onChange={(e) => setFilter('userId', e.target.value)} sx={{ maxWidth: 220 }}>
            <MenuItem value="">Anyone</MenuItem>
            {(users.data ?? []).map((u) => (
              <MenuItem key={u.id} value={u.id}>
                {u.name}
              </MenuItem>
            ))}
          </TextField>
        )}
        <TextField select label="Record" value={filters.entity} onChange={(e) => setFilter('entity', e.target.value)} sx={{ maxWidth: 200 }}>
          <MenuItem value="">Any</MenuItem>
          {ENTITIES.map((e) => (
            <MenuItem key={e} value={e}>
              {e}
            </MenuItem>
          ))}
        </TextField>
        <TextField select label="Action" value={filters.action} onChange={(e) => setFilter('action', e.target.value)} sx={{ maxWidth: 180 }}>
          <MenuItem value="">Any</MenuItem>
          {ACTIONS.map((a) => (
            <MenuItem key={a} value={a}>
              {a}
            </MenuItem>
          ))}
        </TextField>
      </Stack>
      <ErrorAlert error={log.error} />
      <Paper>
        <DataGrid
          rows={log.data?.content ?? []}
          columns={columns}
          loading={log.isFetching}
          rowCount={log.data?.totalElements ?? 0}
          paginationMode="server"
          paginationModel={{ page, pageSize: size }}
          onPaginationModelChange={setPage}
          pageSizeOptions={[25, 50, 100, 200]}
          disableColumnFilter
          density="compact"
          autoHeight
          onRowClick={({ row }) => setOpen(row)}
          sx={{ border: 0, '& .MuiDataGrid-row': { cursor: 'pointer' } }}
        />
      </Paper>
      {open && (
        <Dialog open onClose={() => setOpen(null)} fullWidth maxWidth="md">
          <DialogTitle>
            {open.action} {open.entityType}
            <Typography variant="body2" color="text.secondary">
              {formatDateTime(open.at)} by {actor(open)}
              {open.ip ? ` from ${open.ip}` : ''}
              {open.device ? ` (${open.device})` : ''}
            </Typography>
          </DialogTitle>
          <DialogContent>
            <Typography variant="caption" color="text.secondary" component="div" sx={{ mb: 1 }}>
              Record id: {open.entityId ?? '–'}
            </Typography>
            <Box sx={{ overflowX: 'auto' }}>
              <Table size="small" aria-label="Changed fields">
                <TableHead>
                  <TableRow>
                    <TableCell>Field</TableCell>
                    <TableCell>Before</TableCell>
                    <TableCell>After</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {changes(open.before, open.after).map((c) => (
                    <TableRow key={c.field}>
                      <TableCell>{c.field}</TableCell>
                      <TableCell sx={{ wordBreak: 'break-all' }}>{show(c.before)}</TableCell>
                      <TableCell sx={{ wordBreak: 'break-all' }}>{show(c.after)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </Box>
          </DialogContent>
        </Dialog>
      )}
    </>
  );
}
