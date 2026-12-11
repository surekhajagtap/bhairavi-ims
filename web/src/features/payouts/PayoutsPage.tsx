import { Badge, Box, Button, Chip, Paper, Tab, Tabs, Typography, useMediaQuery, useTheme } from '@mui/material';
import { DataGrid, type GridColDef, type GridPaginationModel } from '@mui/x-data-grid';
import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { formatDate } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { PAID_MODE, usePayouts, type PaidMode, type Payout, type View } from './api';
import { MarkPaidDialog } from './MarkPaidDialog';

const TABS: { key: View; label: string }[] = [
  { key: 'TODAY', label: 'Today' },
  { key: 'WEEK', label: 'This week' },
  { key: 'MONTH', label: 'This month' },
  { key: 'OVERDUE', label: 'Overdue' },
];

export function payoutStatus(p: Payout) {
  if (p.status === 'PAID') return <Chip size="small" color="success" label={`Paid ${formatDate(p.paidOn)}`} />;
  if (p.status === 'OVERDUE') return <Chip size="small" color="error" label={`Overdue ${p.daysOverdue} day${p.daysOverdue === 1 ? '' : 's'}`} />;
  return <Chip size="small" color="warning" label="Due" />;
}

/** PAY-03: what to pay today, this week, this month, and what is overdue. */
export function PayoutsPage() {
  const { can } = useAuth();
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const navigate = useNavigate();
  const notify = useNotify();
  const [params, setParams] = useSearchParams();
  const view = (TABS.find((t) => t.key === params.get('due'))?.key ?? 'TODAY') as View;
  const [paging, setPaging] = useState<GridPaginationModel>({ page: 0, pageSize: 50 });
  const list = usePayouts(view, {}, paging.page, paging.pageSize);
  const overdue = usePayouts('OVERDUE', {}, 0, 1);
  const today = usePayouts('TODAY', {}, 0, 100);
  const [paying, setPaying] = useState<Payout | null>(null);
  const rows = list.data?.content ?? [];
  const unpaid = rows.filter((r) => r.status !== 'PAID');
  const canPay = can('PAYOUT:MARK_PAID');
  const todayUnpaid = (today.data?.content ?? []).filter((r) => r.status !== 'PAID').length;

  const columns: GridColDef<Payout>[] = [
    { field: 'dueDate', headerName: 'Due', width: 110, valueFormatter: (v: string) => formatDate(v) },
    { field: 'investor', headerName: 'Investor', flex: 1, minWidth: 170, valueGetter: (_v, r) => `${r.investor?.nameEn ?? ''} (${r.investor?.customerNo ?? ''})` },
    { field: 'refNo', headerName: 'Ref. No.', width: 135 },
    { field: 'kind', headerName: 'For', width: 110, valueGetter: (_v, r) => (r.kind === 'MATURITY' ? 'Maturity' : `Return ${r.seqNo}`) },
    { field: 'amount', headerName: 'Amount', width: 130, align: 'right', headerAlign: 'right', valueFormatter: (v: number) => formatRupees(v) },
    { field: 'payMode', headerName: 'Pay by', width: 110, valueGetter: (_v, r) => (r.payMode ? (PAID_MODE[r.payMode as PaidMode] ?? r.payMode) : '') },
    { field: 'status', headerName: 'Status', width: 160, renderCell: ({ row }) => payoutStatus(row) },
    { field: 'paidMode', headerName: 'Paid by', width: 150, valueGetter: (_v, r) => (r.paidMode ? `${PAID_MODE[r.paidMode]}${r.paidRef ? ` · ${r.paidRef}` : ''}` : '') },
    {
      field: 'actions',
      headerName: '',
      width: 120,
      sortable: false,
      renderCell: ({ row }) =>
        canPay && row.status !== 'PAID' ? (
          <Button size="small" variant="contained" color="success" onClick={(e) => { e.stopPropagation(); setPaying(row); }}>
            Mark paid
          </Button>
        ) : null,
    },
  ];

  return (
    <>
      <PageHeader title="Payouts" subtitle="Returns and maturity amounts to pay investors. Click a row to open the investment." />
      <Tabs value={view} onChange={(_, v: View) => { setParams({ due: v }); setPaging((p) => ({ ...p, page: 0 })); }} variant="scrollable" sx={{ mb: 1 }}>
        {TABS.map((t) => {
          const count = t.key === 'OVERDUE' ? (overdue.data?.totalElements ?? 0) : t.key === 'TODAY' ? todayUnpaid : 0;
          return (
            <Tab
              key={t.key}
              value={t.key}
              label={count > 0 ? <Badge color={t.key === 'OVERDUE' ? 'error' : 'warning'} badgeContent={count} sx={{ pr: 1.5 }}>{t.label}</Badge> : t.label}
            />
          );
        })}
      </Tabs>
      {unpaid.length > 0 && (
        <Typography variant="body2" sx={{ mb: 1 }}>
          Still to pay in this list: <strong>{formatRupees(unpaid.reduce((t, r) => t + (r.amount ?? 0), 0))}</strong> ({unpaid.length} payout{unpaid.length === 1 ? '' : 's'})
        </Typography>
      )}
      <ErrorAlert error={list.error} />
      <Paper>
        <DataGrid
          rows={rows}
          columns={columns}
          getRowId={(r) => r.id!}
          loading={list.isFetching}
          rowCount={list.data?.totalElements ?? 0}
          paginationMode="server"
          paginationModel={paging}
          onPaginationModelChange={setPaging}
          pageSizeOptions={[50, 100]}
          disableColumnSorting
          disableColumnFilter
          disableRowSelectionOnClick
          autoHeight
          density="compact"
          getRowClassName={({ row }) => (row.status === 'OVERDUE' ? 'overdue' : '')}
          columnVisibilityModel={phone ? { refNo: false, kind: false, paidMode: false } : {}}
          onRowClick={({ row }) => navigate(`/investments/${row.investmentId}`)}
          slots={{
            noRowsOverlay: () => (
              <Box sx={{ height: '100%', display: 'grid', placeItems: 'center', p: 3 }}>
                <Typography color="text.secondary">
                  {view === 'OVERDUE' ? 'Nothing overdue. Well done!' : 'No payouts due in this period.'}
                </Typography>
              </Box>
            ),
          }}
          sx={{ border: 0, minHeight: 220, '& .MuiDataGrid-row': { cursor: 'pointer' }, '& .overdue': { bgcolor: 'rgba(244, 67, 54, 0.08)' } }}
        />
      </Paper>
      {paying && <MarkPaidDialog payout={paying} onClose={() => setPaying(null)} onDone={(m) => { setPaying(null); notify(m); }} />}
    </>
  );
}
