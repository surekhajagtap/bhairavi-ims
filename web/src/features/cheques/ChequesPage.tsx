import AddIcon from '@mui/icons-material/Add';
import DownloadIcon from '@mui/icons-material/Download';
import EditIcon from '@mui/icons-material/Edit';
import MoreIcon from '@mui/icons-material/MoreVert';
import SearchIcon from '@mui/icons-material/Search';
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  IconButton,
  InputAdornment,
  ListItemText,
  Menu,
  MenuItem,
  Paper,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  TextField,
  Tooltip,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import { DataGrid, type GridColDef, type GridPaginationModel } from '@mui/x-data-grid';
import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';

import { downloadFile } from '../../api/client';
import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { errorMessage } from '../../lib/errors';
import { formatDate } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import {
  NEXT,
  PURPOSE,
  STATUS,
  isLow,
  lowLeavesText,
  useAccounts,
  useBooks,
  useLeafAction,
  useLeaves,
  type Account,
  type Leaf,
  type LeafStatus,
} from './api';
import { AccountDialog, BookDialog, IssueDialog, StatusDialog } from './dialogs';

/** Cheque register (CHQ-01..05, 07, 08): register, books, bank accounts. */
export function ChequesPage() {
  const { can } = useAuth();
  const notify = useNotify();
  const [params, setParams] = useSearchParams();
  const tab = params.get('tab') ?? 'register';
  const books = useBooks();
  const low = (books.data ?? []).filter(isLow);
  const [exporting, setExporting] = useState(false);

  const exportExcel = async () => {
    setExporting(true);
    try {
      await downloadFile('/api/v1/cheque-leaves/export.xlsx', 'cheque-register.xlsx');
    } catch (e) {
      notify(errorMessage(e), 'error');
    } finally {
      setExporting(false);
    }
  };

  return (
    <>
      <PageHeader
        title="Cheque register"
        subtitle="Every cheque of every book. A cheque can be issued only once."
        actions={
          can('CHEQUE:EXPORT') && (
            <Button variant="outlined" startIcon={exporting ? <CircularProgress size={16} /> : <DownloadIcon />} disabled={exporting} onClick={() => void exportExcel()}>
              Download Excel
            </Button>
          )
        }
      />
      {low.length > 0 && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          <strong>Cheque books running out:</strong>{' '}
          {low.map((b) => `${b.bankLabel} ${b.range} (${lowLeavesText(b).toLowerCase()})`).join('; ')}. Order a new book and add it here.
        </Alert>
      )}
      <Tabs value={tab} onChange={(_, t: string) => setParams({ tab: t })} sx={{ mb: 2 }} variant="scrollable">
        <Tab value="register" label="Cheques" />
        <Tab value="books" label="Cheque books" />
        <Tab value="accounts" label="Bank accounts" />
      </Tabs>
      {tab === 'register' && <Register />}
      {tab === 'books' && <Books />}
      {tab === 'accounts' && <Accounts />}
    </>
  );
}

// ------------------------------------------------------------------------------------------ register

function Register() {
  const { can } = useAuth();
  const notify = useNotify();
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const accounts = useAccounts();
  const books = useBooks();
  const [filter, setFilter] = useState<{ bankAccountId?: string; bookId?: string; status?: LeafStatus }>({});
  const [search, setSearch] = useState('');
  const [q, setQ] = useState('');
  const [paging, setPaging] = useState<GridPaginationModel>({ page: 0, pageSize: 50 });
  useEffect(() => {
    const t = setTimeout(() => {
      setQ(search.trim());
      setPaging((p) => ({ ...p, page: 0 }));
    }, 300);
    return () => clearTimeout(t);
  }, [search]);
  const leaves = useLeaves({ ...filter, q }, paging.page, paging.pageSize);
  const act = useLeafAction();
  const [issuing, setIssuing] = useState<Leaf | null>(null);
  const [changing, setChanging] = useState<Leaf | null>(null);
  const [menu, setMenu] = useState<{ el: HTMLElement; leaf: Leaf } | null>(null);

  const colour = async (leaf: Leaf, c: 'GREEN' | 'RED' | undefined) => {
    setMenu(null);
    try {
      await act.mutateAsync({ id: leaf.id!, action: 'colour', body: { colour: c } });
    } catch (e) {
      notify(errorMessage(e), 'error');
    }
  };

  const columns: GridColDef<Leaf>[] = [
    { field: 'chequeNo', headerName: 'Cheque no.', width: 110 },
    { field: 'status', headerName: 'Status', width: 140, renderCell: ({ value }) => <Chip size="small" label={STATUS[value as LeafStatus]?.label} color={STATUS[value as LeafStatus]?.color} /> },
    { field: 'issuedTo', headerName: 'Issued to', flex: 1, minWidth: 160 },
    { field: 'amount', headerName: 'Amount', width: 130, align: 'right', headerAlign: 'right', valueFormatter: (v: number | undefined) => formatRupees(v) },
    { field: 'chequeDate', headerName: 'Cheque date', width: 115, valueGetter: (_v, r) => (r.status === 'AVAILABLE' ? '' : r.chequeDate ? formatDate(r.chequeDate) : 'BLANK') },
    { field: 'maturityDate', headerName: 'Maturity date', width: 120, valueGetter: (_v, r) => (r.status === 'AVAILABLE' ? '' : r.maturityDate ? formatDate(r.maturityDate) : 'BLANK') },
    { field: 'purpose', headerName: 'Purpose', width: 150, valueFormatter: (v: string | undefined) => (v ? PURPOSE[v as keyof typeof PURPOSE] : '') },
    { field: 'remark', headerName: 'Remark', flex: 1, minWidth: 140 },
    { field: 'bookRange', headerName: 'Book', width: 140, valueGetter: (_v, r) => `${r.bankLabel ?? ''} ${r.bookRange ?? ''}` },
    {
      field: 'actions',
      headerName: '',
      width: 120,
      sortable: false,
      renderCell: ({ row }) => (
        <Box sx={{ display: 'flex', gap: 0.5, alignItems: 'center', height: '100%' }}>
          {row.status === 'AVAILABLE' && can('CHEQUE:ISSUE') && (
            <Button size="small" onClick={(e) => { e.stopPropagation(); setIssuing(row); }}>
              Issue
            </Button>
          )}
          {can('CHEQUE:EDIT') && (
            <IconButton size="small" aria-label={`More for cheque ${row.chequeNo}`} onClick={(e) => { e.stopPropagation(); setMenu({ el: e.currentTarget, leaf: row }); }}>
              <MoreIcon fontSize="small" />
            </IconButton>
          )}
        </Box>
      ),
    },
  ];

  return (
    <>
      <Box sx={{ display: 'flex', gap: 1.5, mb: 2, flexWrap: 'wrap', alignItems: 'flex-end', '& > .MuiTextField-root': { flex: '1 1 0' } }}>
        <TextField size="small" select label="Bank account" value={filter.bankAccountId ?? ''} sx={{ minWidth: 200 }}
          onChange={(e) => setFilter({ ...filter, bankAccountId: e.target.value || undefined, bookId: undefined })}>
          <MenuItem value="">All accounts</MenuItem>
          {(accounts.data ?? []).map((a) => (
            <MenuItem key={a.id} value={a.id}>{a.label}</MenuItem>
          ))}
        </TextField>
        <TextField size="small" select label="Book" value={filter.bookId ?? ''} sx={{ minWidth: 160 }}
          onChange={(e) => setFilter({ ...filter, bookId: e.target.value || undefined })}>
          <MenuItem value="">All books</MenuItem>
          {(books.data ?? []).filter((b) => !filter.bankAccountId || b.bankAccountId === filter.bankAccountId).map((b) => (
            <MenuItem key={b.id} value={b.id}>{b.range}</MenuItem>
          ))}
        </TextField>
        <TextField size="small" select label="Status" value={filter.status ?? ''} sx={{ minWidth: 150 }}
          onChange={(e) => setFilter({ ...filter, status: (e.target.value || undefined) as LeafStatus | undefined })}>
          <MenuItem value="">Any status</MenuItem>
          {(Object.keys(STATUS) as LeafStatus[]).map((s) => (
            <MenuItem key={s} value={s}>{STATUS[s].label}</MenuItem>
          ))}
        </TextField>
        <TextField size="small" placeholder="Search cheque no. or name" value={search} onChange={(e) => setSearch(e.target.value)} sx={{ minWidth: 220 }}
          slotProps={{ input: { startAdornment: <InputAdornment position="start"><SearchIcon /></InputAdornment> } }} />
      </Box>
      <ErrorAlert error={leaves.error} />
      <Paper>
        <DataGrid
          rows={leaves.data?.content ?? []}
          columns={columns}
          getRowId={(r) => r.id!}
          loading={leaves.isFetching}
          rowCount={leaves.data?.totalElements ?? 0}
          paginationMode="server"
          paginationModel={paging}
          onPaginationModelChange={setPaging}
          pageSizeOptions={[50, 100]}
          disableColumnSorting
          disableColumnFilter
          disableRowSelectionOnClick
          autoHeight
          getRowClassName={({ row }) => (row.colour ? `colour-${row.colour}` : '')}
          columnVisibilityModel={phone ? { chequeDate: false, maturityDate: false, purpose: false, remark: false, bookRange: false } : {}}
          slots={{
            noRowsOverlay: () => (
              <Box sx={{ height: '100%', display: 'grid', placeItems: 'center', p: 3 }}>
                <Typography color="text.secondary">No cheques here. Add a bank account and a cheque book first.</Typography>
              </Box>
            ),
          }}
          sx={{
            border: 0,
            minHeight: 240,
            '& .colour-GREEN': { bgcolor: 'var(--bh-good-bg)' },
            '& .colour-RED': { bgcolor: 'var(--bh-bad-bg)' },
          }}
        />
      </Paper>
      <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
        Red = missing / not found (set automatically when a cheque is marked "Not in book"). Green = returned properly and the
        investment is done (set from the ⋮ menu until the return flow arrives). The Excel download uses the same colours.
      </Typography>

      <Menu open={Boolean(menu)} anchorEl={menu?.el} onClose={() => setMenu(null)}>
        {menu && (NEXT[menu.leaf.status as LeafStatus] ?? []).length > 0 && (
          <MenuItem onClick={() => { setChanging(menu.leaf); setMenu(null); }}>
            <ListItemText primary="Change status…" secondary={(NEXT[menu.leaf.status as LeafStatus] ?? []).map((s) => STATUS[s].label).join(', ')} />
          </MenuItem>
        )}
        <MenuItem onClick={() => menu && void colour(menu.leaf, 'GREEN')}>Colour green</MenuItem>
        <MenuItem onClick={() => menu && void colour(menu.leaf, 'RED')}>Colour red</MenuItem>
        <MenuItem onClick={() => menu && void colour(menu.leaf, undefined)}>No colour</MenuItem>
      </Menu>
      {issuing && <IssueDialog leaf={issuing} onClose={() => setIssuing(null)} onDone={(m) => { setIssuing(null); notify(m); }} />}
      {changing && <StatusDialog leaf={changing} onClose={() => setChanging(null)} onDone={(m) => { setChanging(null); notify(m); }} />}
    </>
  );
}

// ------------------------------------------------------------------------------------------ books

function Books() {
  const { can } = useAuth();
  const notify = useNotify();
  const books = useBooks();
  const accounts = useAccounts();
  const [adding, setAdding] = useState(false);
  const rows = books.data ?? [];
  return (
    <>
      {can('CHEQUE:MANAGE') && (
        <Button variant="contained" startIcon={<AddIcon />} sx={{ mb: 2 }} disabled={(accounts.data ?? []).every((a) => !a.active)} onClick={() => setAdding(true)}>
          Add cheque book
        </Button>
      )}
      <ErrorAlert error={books.error} />
      <Paper>
        {rows.length === 0 ? (
          <Typography color="text.secondary" sx={{ p: 3 }}>
            No cheque books yet. {can('CHEQUE:MANAGE') ? 'Add a bank account first, then its cheque book.' : ''}
          </Typography>
        ) : (
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Bank account</TableCell>
                <TableCell>Numbers</TableCell>
                <TableCell align="right">Cheques</TableCell>
                <TableCell align="right">Unused</TableCell>
                <TableCell>Status</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((b) => (
                <TableRow key={b.id}>
                  <TableCell>{b.bankLabel}</TableCell>
                  <TableCell>{b.range}</TableCell>
                  <TableCell align="right">{b.leafCount}</TableCell>
                  <TableCell align="right">{b.available}</TableCell>
                  <TableCell>
                    {isLow(b) ? <Chip size="small" color="warning" label={lowLeavesText(b)} /> : <Chip size="small" color="success" label="Enough cheques" />}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Paper>
      {adding && <BookDialog accounts={accounts.data ?? []} onClose={() => setAdding(false)} onDone={(m) => { setAdding(false); notify(m); }} />}
    </>
  );
}

// ------------------------------------------------------------------------------------------ accounts

function Accounts() {
  const { can } = useAuth();
  const notify = useNotify();
  const accounts = useAccounts();
  const [editing, setEditing] = useState<Account | 'new' | null>(null);
  const rows = accounts.data ?? [];
  return (
    <>
      {can('CHEQUE:MANAGE') && (
        <Button variant="contained" startIcon={<AddIcon />} sx={{ mb: 2 }} onClick={() => setEditing('new')}>
          Add bank account
        </Button>
      )}
      <ErrorAlert error={accounts.error} />
      <Paper>
        {rows.length === 0 ? (
          <Typography color="text.secondary" sx={{ p: 3 }}>No bank accounts yet.</Typography>
        ) : (
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Bank</TableCell>
                <TableCell>Branch</TableCell>
                <TableCell>Account no.</TableCell>
                <TableCell>IFSC</TableCell>
                <TableCell>Status</TableCell>
                <TableCell />
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((a) => (
                <TableRow key={a.id}>
                  <TableCell>{a.bank}</TableCell>
                  <TableCell>{a.branch}</TableCell>
                  <TableCell>{a.accountNo}</TableCell>
                  <TableCell>{a.ifsc}</TableCell>
                  <TableCell>
                    <Chip size="small" label={a.active ? 'Active' : 'Inactive'} color={a.active ? 'success' : 'default'} />
                  </TableCell>
                  <TableCell padding="checkbox">
                    {can('CHEQUE:MANAGE') && (
                      <Tooltip title="Edit">
                        <IconButton size="small" aria-label={`Edit ${a.label}`} onClick={() => setEditing(a)}>
                          <EditIcon fontSize="small" />
                        </IconButton>
                      </Tooltip>
                    )}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Paper>
      {editing && (
        <AccountDialog
          account={editing === 'new' ? undefined : editing}
          onClose={() => setEditing(null)}
          onDone={(m) => { setEditing(null); notify(m); }}
        />
      )}
    </>
  );
}
