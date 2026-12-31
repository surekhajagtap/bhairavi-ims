import AddIcon from '@mui/icons-material/Add';
import SearchIcon from '@mui/icons-material/Search';
import { Box, Button, InputAdornment, Paper, TextField, Typography, useMediaQuery, useTheme } from '@mui/material';
import { DataGrid, type GridColDef, type GridPaginationModel } from '@mui/x-data-grid';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { formatDateTime } from '../../lib/format';
import { useInvestors, type InvestorRow, type SavedInvestor } from './api';
import { InvestorFormDialog } from './InvestorFormDialog';

const columns: GridColDef<InvestorRow>[] = [
  { field: 'customerNo', headerName: 'Customer no.', width: 120 },
  { field: 'nameEn', headerName: 'Name', flex: 1, minWidth: 180 },
  { field: 'nameMr', headerName: 'नाव', flex: 1, minWidth: 160 },
  { field: 'mobile', headerName: 'Mobile', width: 130 },
  { field: 'pan', headerName: 'PAN', width: 130 },
  { field: 'createdAt', headerName: 'Added', width: 170, valueFormatter: (v: string) => formatDateTime(v) },
];

/** Investors in my scope (own / team / all), newest first, with search (INVR-01, INVR-06). */
export function InvestorsPage() {
  const { can } = useAuth();
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const navigate = useNavigate();
  const notify = useNotify();
  // The search box in the top bar opens this page with ?q=…; the key changes on every search, even the same words.
  const { key: visit, search: query } = useLocation();
  const asked = new URLSearchParams(query).get('q') ?? '';
  const [lastVisit, setLastVisit] = useState(visit);
  const [search, setSearch] = useState(asked);
  const [q, setQ] = useState(asked);
  const [paging, setPaging] = useState<GridPaginationModel>({ page: 0, pageSize: 25 });
  const [creating, setCreating] = useState(false);
  if (visit !== lastVisit) {
    setLastVisit(visit);
    setSearch(asked);
    setQ(asked);
    setPaging((p) => ({ ...p, page: 0 }));
  }
  const investors = useInvestors(q, paging.page, paging.pageSize);

  // Search after typing stops for a moment.
  useEffect(() => {
    const t = setTimeout(() => {
      setQ(search.trim());
      setPaging((p) => ({ ...p, page: 0 }));
    }, 300);
    return () => clearTimeout(t);
  }, [search]);

  const saved = (s: SavedInvestor) => {
    setCreating(false);
    const dupes = s.duplicates ?? [];
    notify(
      dupes.length > 0
        ? `${s.investor?.nameEn} saved as ${s.investor?.customerNo}. Possible duplicate of ${dupes.map((d) => d.customerNo).join(', ')}.`
        : `${s.investor?.nameEn} saved as ${s.investor?.customerNo}.`,
      dupes.length > 0 ? 'warning' : 'success',
    );
    navigate(`/investors/${s.investor?.id}`);
  };

  return (
    <>
      <PageHeader
        title="Investors"
        subtitle="Click an investor to see details and documents. Search by name, customer number or mobile."
        actions={
          can('INVESTOR:CREATE') && (
            <Button variant="contained" startIcon={<AddIcon />} onClick={() => setCreating(true)}>
              New investor
            </Button>
          )
        }
      />
      <TextField
        size="small"
        placeholder="Search name, customer no. or mobile"
        value={search}
        onChange={(e) => setSearch(e.target.value)}
        sx={{ mb: 2, width: { xs: '100%', sm: 360 } }}
        slotProps={{ input: { startAdornment: <InputAdornment position="start"><SearchIcon /></InputAdornment> } }}
      />
      <ErrorAlert error={investors.error} />
      <Paper>
        <DataGrid
          rows={investors.data?.content ?? []}
          columns={columns}
          getRowId={(r) => r.id!}
          loading={investors.isFetching}
          rowCount={investors.data?.totalElements ?? 0}
          paginationMode="server"
          paginationModel={paging}
          onPaginationModelChange={setPaging}
          pageSizeOptions={[25, 50, 100]}
          disableColumnSorting
          disableColumnFilter
          autoHeight
          onRowClick={({ row }) => navigate(`/investors/${row.id}`)}
          columnVisibilityModel={phone ? { nameMr: false, pan: false, createdAt: false } : {}}
          slots={{ noRowsOverlay: () => <Empty searching={Boolean(q)} canCreate={can('INVESTOR:CREATE')} onCreate={() => setCreating(true)} /> }}
          sx={{ border: 0, minHeight: 240, '& .MuiDataGrid-row': { cursor: 'pointer' } }}
        />
      </Paper>
      {creating && <InvestorFormDialog onClose={() => setCreating(false)} onSaved={saved} />}
    </>
  );
}

function Empty(props: { searching: boolean; canCreate: boolean; onCreate(): void }) {
  return (
    <Box sx={{ height: '100%', display: 'grid', placeItems: 'center', p: 3, textAlign: 'center' }}>
      <Box>
        <Typography color="text.secondary" gutterBottom>
          {props.searching ? 'No investors match your search. Check the spelling or try the mobile number.' : 'No investors yet.'}
        </Typography>
        {!props.searching && props.canCreate && (
          <Button variant="contained" startIcon={<AddIcon />} onClick={props.onCreate}>
            Add the first investor
          </Button>
        )}
      </Box>
    </Box>
  );
}
