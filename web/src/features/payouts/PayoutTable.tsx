import { Box, Button, Paper, Table, TableBody, TableCell, TableHead, TableRow, Typography } from '@mui/material';
import { useState } from 'react';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { formatDate } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { PAID_MODE, usePayouts, type PaidMode, type Payout } from './api';
import { MarkPaidDialog } from './MarkPaidDialog';
import { payoutStatus } from './PayoutsPage';

/** Payouts of one investment or one investor (investment page, investor profile INVR-06). */
export function PayoutTable(props: { investmentId?: string; investorId?: string; title?: string; showInvestment?: boolean }) {
  const { can } = useAuth();
  const notify = useNotify();
  const visible = can('PAYOUT:VIEW');
  const list = usePayouts('ALL', { investmentId: props.investmentId, investorId: props.investorId }, 0, 100, visible);
  const [paying, setPaying] = useState<Payout | null>(null);
  if (!visible) return null;
  const rows = list.data?.content ?? [];
  const paid = rows.filter((r) => r.status === 'PAID').reduce((t, r) => t + (r.amount ?? 0), 0);
  return (
    <Paper sx={{ p: 2, mt: 2 }}>
      <Box sx={{ display: 'flex', alignItems: 'baseline', gap: 2, mb: 1, flexWrap: 'wrap' }}>
        <Typography variant="subtitle1" sx={{ flex: 1 }}>
          {props.title ?? 'Payouts'}
        </Typography>
        {rows.length > 0 && (
          <Typography variant="body2" color="text.secondary">
            Paid so far: <strong>{formatRupees(paid)}</strong>
          </Typography>
        )}
      </Box>
      <ErrorAlert error={list.error} />
      {rows.length === 0 ? (
        <Typography color="text.secondary">No payouts yet. They appear when the investment is activated.</Typography>
      ) : (
        <Box sx={{ maxHeight: 420, overflow: 'auto' }}>
          <Table size="small" stickyHeader>
            <TableHead>
              <TableRow>
                <TableCell>Due</TableCell>
                {props.showInvestment && <TableCell>Ref. No.</TableCell>}
                <TableCell>For</TableCell>
                <TableCell align="right">Amount</TableCell>
                <TableCell>Pay by</TableCell>
                <TableCell>Status</TableCell>
                <TableCell>Paid by</TableCell>
                <TableCell />
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((r) => (
                <TableRow key={r.id}>
                  <TableCell>{formatDate(r.dueDate)}</TableCell>
                  {props.showInvestment && <TableCell>{r.refNo}</TableCell>}
                  <TableCell>{r.kind === 'MATURITY' ? 'Maturity' : `Return ${r.seqNo}`}</TableCell>
                  <TableCell align="right">{formatRupees(r.amount)}</TableCell>
                  <TableCell>{r.payMode ? (PAID_MODE[r.payMode as PaidMode] ?? r.payMode) : ''}</TableCell>
                  <TableCell>{payoutStatus(r)}</TableCell>
                  <TableCell>{r.paidMode ? `${PAID_MODE[r.paidMode]}${r.paidRef ? ` · ${r.paidRef}` : ''}` : ''}</TableCell>
                  <TableCell padding="checkbox">
                    {can('PAYOUT:MARK_PAID') && r.status !== 'PAID' && (
                      <Button size="small" color="success" onClick={() => setPaying(r)}>
                        Mark paid
                      </Button>
                    )}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Box>
      )}
      {paying && <MarkPaidDialog payout={paying} onClose={() => setPaying(null)} onDone={(m) => { setPaying(null); notify(m); }} />}
    </Paper>
  );
}
