import {
  Alert,
  Box,
  Chip,
  LinearProgress,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';

import { errorMessage } from '../../lib/errors';
import { formatDate } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import type { Preview } from './api';

/**
 * The live calculation (INVT-02): what the investor will receive, when, and the amount in words in English and
 * Marathi, as it will appear on the note.
 */
export function PreviewCard(props: {
  preview?: Preview;
  loading?: boolean;
  error?: unknown;
  periodText: string;
  emptyText?: string;
  title?: string;
  /** "How long the money stays" in one plain sentence. */
  tenureText?: string;
}) {
  const p = props.preview;
  const fixed = p && p.payoutPerPeriod == null;
  return (
    <Paper sx={{ p: 2, position: { md: 'sticky' }, top: { md: 80 } }} aria-label="Calculation">
      <Typography variant="subtitle1" gutterBottom>
        {props.title ?? 'What the investor gets'}
      </Typography>
      {props.loading && <LinearProgress sx={{ mb: 1 }} />}
      {props.error ? (
        <Alert severity="warning">{errorMessage(props.error)}</Alert>
      ) : !p ? (
        <Typography color="text.secondary">
          {props.emptyText ?? 'Fill in the amount, date and rate to see the returns here.'}
        </Typography>
      ) : (
        <>
          {props.tenureText && (
            <Typography variant="body2" sx={{ mb: 2, p: 1, bgcolor: 'action.hover', borderRadius: 1 }}>
              {props.tenureText}
            </Typography>
          )}
          {p.amountInWords && (
            <Box sx={{ mb: 2 }}>
              <Typography variant="body2" color="text.secondary">
                Amount in words
              </Typography>
              <Typography>{p.amountInWords.en}</Typography>
              <Typography lang="mr">{p.amountInWords.mr}</Typography>
            </Box>
          )}
          {!fixed && (
            <Box sx={{ mb: 2 }}>
              <Typography variant="body2" color="text.secondary">
                Return
              </Typography>
              <Typography variant="h5" component="p">
                {formatRupees(p.payoutPerPeriod)} <Typography component="span" color="text.secondary">{props.periodText}</Typography>
              </Typography>
              {p.payoutInWords && (
                <Typography variant="body2" lang="mr">
                  {p.payoutInWords.mr}
                </Typography>
              )}
              {p.calculatedPayout != null && p.calculatedPayout !== p.payoutPerPeriod && (
                <Chip size="small" color="warning" label={`Changed by Admin (calculated ${formatRupees(p.calculatedPayout)})`} sx={{ mt: 0.5 }} />
              )}
              <Typography variant="body2" sx={{ mt: 1 }}>
                First payout: <strong>{formatDate(p.firstPayoutDate)}</strong>
                {p.payoutDay ? ` · then on day ${p.payoutDay} of the month` : ''}
              </Typography>
            </Box>
          )}
          {p.maturityDate && (
            <Box sx={{ mb: 2 }}>
              <Typography variant="body2" color="text.secondary">
                {fixed ? 'Paid on maturity' : 'Principal returned on maturity'}
              </Typography>
              <Typography variant={fixed ? 'h5' : 'body1'} component="p">
                {formatRupees(p.maturityAmount)} on {formatDate(p.maturityDate)}
              </Typography>
              {p.maturityInWords && (
                <Typography variant="body2" lang="mr">
                  {p.maturityInWords.mr}
                </Typography>
              )}
            </Box>
          )}
          <Typography variant="body2" color="text.secondary">
            {fixed ? 'Schedule' : p.maturityDate ? 'Payout schedule' : 'Payouts in the first year'}
          </Typography>
          <Box sx={{ maxHeight: 320, overflow: 'auto' }}>
            <Table size="small" aria-label="Payout schedule">
              <TableHead>
                <TableRow>
                  <TableCell>#</TableCell>
                  <TableCell>Date</TableCell>
                  <TableCell align="right">Amount</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {(p.schedule ?? []).map((r) => (
                  <TableRow key={`${r.seq}-${r.kind}`}>
                    <TableCell>{r.seq}</TableCell>
                    <TableCell>
                      {formatDate(r.dueDate)}
                      {r.kind === 'MATURITY' && <Chip size="small" label="Maturity" sx={{ ml: 1 }} />}
                    </TableCell>
                    <TableCell align="right">{formatRupees(r.amount)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </Box>
        </>
      )}
    </Paper>
  );
}
