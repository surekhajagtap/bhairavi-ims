import AddIcon from '@mui/icons-material/Add';
import { Box, Button, Chip, Paper, Table, TableBody, TableCell, TableHead, TableRow, Typography } from '@mui/material';
import { useNavigate } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { formatDate } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { useInvestments } from './api';
import { STATUS, TYPE } from './labels';

/** INVR-06: the investor's investments on their profile, with a shortcut to add one. */
export function InvestorInvestments({ investorId }: { investorId: string }) {
  const { can } = useAuth();
  const navigate = useNavigate();
  const visible = can('INVESTMENT:VIEW');
  const list = useInvestments({ investorId }, 0, 50, visible);
  if (!visible && !can('INVESTMENT:CREATE')) return null;
  const rows = visible ? (list.data?.content ?? []) : [];
  return (
    <Paper sx={{ p: 2, mt: 2 }}>
      <Box sx={{ display: 'flex', alignItems: 'center', mb: 1 }}>
        <Typography variant="subtitle1" sx={{ flex: 1 }}>
          Investments
        </Typography>
        {can('INVESTMENT:CREATE') && (
          <Button size="small" variant="outlined" startIcon={<AddIcon />} onClick={() => navigate(`/investments/new?investorId=${investorId}`)}>
            New investment
          </Button>
        )}
      </Box>
      {visible && <ErrorAlert error={list.error} />}
      {rows.length === 0 ? (
        <Typography color="text.secondary">No investments yet.</Typography>
      ) : (
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>Ref. No.</TableCell>
              <TableCell>Type</TableCell>
              <TableCell align="right">Amount</TableCell>
              <TableCell>Date</TableCell>
              <TableCell>Security cheque</TableCell>
              <TableCell>Status</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {rows.map((r) => (
              <TableRow key={r.id} hover sx={{ cursor: 'pointer' }} onClick={() => navigate(`/investments/${r.id}`)}>
                <TableCell>{r.refNo ?? '—'}</TableCell>
                <TableCell>{TYPE[r.type ?? '']}</TableCell>
                <TableCell align="right">{formatRupees(r.amount)}</TableCell>
                <TableCell>{formatDate(r.investDate)}</TableCell>
                <TableCell>{r.securityCheque ? `${r.securityCheque.chequeNo}${r.securityCheque.status === 'ISSUED' ? '' : ' (not yet locked)'}` : '—'}</TableCell>
                <TableCell>
                  <Chip size="small" label={STATUS[r.status ?? '']?.label} color={STATUS[r.status ?? '']?.color} />
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </Paper>
  );
}
