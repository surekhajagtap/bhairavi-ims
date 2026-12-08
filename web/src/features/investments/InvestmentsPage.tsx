import AddIcon from '@mui/icons-material/Add';
import { Badge, Box, Button, Chip, Paper, Tab, Tabs, Typography, useMediaQuery, useTheme } from '@mui/material';
import { DataGrid, type GridColDef, type GridPaginationModel } from '@mui/x-data-grid';
import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { PageHeader } from '../../components/PageHeader';
import { formatDate } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { useInvestments, type InvestmentRow, type Status } from './api';
import { STATUS, TYPE, frequencyText } from './labels';

const TABS: { key: string; label: string; status?: Status }[] = [
  { key: 'all', label: 'All' },
  { key: 'pending', label: 'Waiting for approval', status: 'PENDING_APPROVAL' },
  { key: 'draft', label: 'Drafts', status: 'DRAFT' },
  { key: 'active', label: 'Active', status: 'ACTIVE' },
];

const columns: GridColDef<InvestmentRow>[] = [
  { field: 'refNo', headerName: 'Ref. No.', width: 140, valueFormatter: (v: string | undefined) => v ?? '—' },
  {
    field: 'investor',
    headerName: 'Investor',
    flex: 1,
    minWidth: 180,
    valueGetter: (_v, row) => `${row.investor?.nameEn ?? ''} (${row.investor?.customerNo ?? ''})`,
  },
  { field: 'type', headerName: 'Type', width: 130, valueFormatter: (v: string) => TYPE[v] ?? v },
  { field: 'amount', headerName: 'Amount', width: 140, align: 'right', headerAlign: 'right', valueFormatter: (v: number) => formatRupees(v) },
  {
    field: 'payoutAmount',
    headerName: 'Return / maturity',
    width: 210,
    valueGetter: (_v, row) =>
      row.type === 'FIXED'
        ? `${formatRupees(row.maturityAmount)} on ${formatDate(row.maturityDate)}`
        : `${formatRupees(row.payoutAmount)} ${frequencyText(row.frequency)}`,
  },
  {
    field: 'status',
    headerName: 'Status',
    width: 190,
    renderCell: ({ value }) => <Chip size="small" label={STATUS[value]?.label ?? value} color={STATUS[value]?.color} />,
  },
  { field: 'investDate', headerName: 'Invested on', width: 120, valueFormatter: (v: string) => formatDate(v) },
];

/** Investments in my scope with tabs by status; Admins see how many wait for their approval. */
export function InvestmentsPage() {
  const { can } = useAuth();
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const tab = TABS.find((t) => t.key === params.get('tab')) ?? TABS[0];
  const [paging, setPaging] = useState<GridPaginationModel>({ page: 0, pageSize: 25 });
  const list = useInvestments({ status: tab.status }, paging.page, paging.pageSize);
  const pending = useInvestments({ status: 'PENDING_APPROVAL' }, 0, 1, can('INVESTMENT:ACTIVATE'));
  const pendingCount = pending.data?.totalElements ?? 0;
  const canApprove = can('INVESTMENT:ACTIVATE');

  return (
    <>
      <PageHeader
        title="Investments"
        subtitle={canApprove ? 'Investments sent by staff wait in "Waiting for approval" until you approve them.' : 'Your investments. Drafts need to be sent for approval.'}
        actions={
          can('INVESTMENT:CREATE') && (
            <Button variant="contained" startIcon={<AddIcon />} onClick={() => navigate('/investments/new')}>
              New investment
            </Button>
          )
        }
      />
      <Tabs
        value={tab.key}
        onChange={(_, k: string) => {
          setParams({ tab: k });
          setPaging((p) => ({ ...p, page: 0 }));
        }}
        variant="scrollable"
        sx={{ mb: 1 }}
      >
        {TABS.map((t) => (
          <Tab
            key={t.key}
            value={t.key}
            label={
              t.key === 'pending' && pendingCount > 0 ? (
                <Badge color="warning" badgeContent={pendingCount} sx={{ pr: 1.5 }}>
                  {t.label}
                </Badge>
              ) : (
                t.label
              )
            }
          />
        ))}
      </Tabs>
      <ErrorAlert error={list.error} />
      <Paper>
        <DataGrid
          rows={list.data?.content ?? []}
          columns={columns}
          getRowId={(r) => r.id!}
          loading={list.isFetching}
          rowCount={list.data?.totalElements ?? 0}
          paginationMode="server"
          paginationModel={paging}
          onPaginationModelChange={setPaging}
          pageSizeOptions={[25, 50, 100]}
          disableColumnSorting
          disableColumnFilter
          autoHeight
          density="compact"
          columnVisibilityModel={phone ? { type: false, payoutAmount: false, investDate: false } : {}}
          onRowClick={({ row }) => navigate(`/investments/${row.id}`)}
          slots={{
            noRowsOverlay: () => (
              <Box sx={{ height: '100%', display: 'grid', placeItems: 'center', p: 3 }}>
                <Typography color="text.secondary">
                  {tab.status === 'PENDING_APPROVAL' ? 'Nothing is waiting for approval.' : 'No investments here yet.'}
                </Typography>
              </Box>
            ),
          }}
          sx={{ border: 0, minHeight: 240, '& .MuiDataGrid-row': { cursor: 'pointer' } }}
        />
      </Paper>
    </>
  );
}
