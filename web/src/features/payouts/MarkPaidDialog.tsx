import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Stack,
  TextField,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import dayjs from 'dayjs';
import { useState } from 'react';

import { ErrorAlert } from '../../components/ErrorAlert';
import { formatDate } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { PAID_MODE, useMarkPaid, type PaidMode, type Payout } from './api';

/** PAY-02: the full scheduled amount, the date it was paid, how, and the UTR / cheque number. */
export function MarkPaidDialog(props: { payout: Payout; onClose(): void; onDone(message: string): void }) {
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const mark = useMarkPaid();
  const today = dayjs().format('YYYY-MM-DD');
  const [paidOn, setPaidOn] = useState(today);
  // Starts with how this investor is paid (the investment's "Pay returns by").
  const [mode, setMode] = useState<PaidMode>((props.payout.payMode as PaidMode | undefined) ?? 'PHONEPE');
  const [ref, setRef] = useState('');
  const [remark, setRemark] = useState('');
  const [touched, setTouched] = useState(false);
  const p = props.payout;
  const refLabel = mode === 'CHEQUE' ? 'Cheque number' : mode === 'CASH' ? 'Receipt / note (optional)' : 'UTR / transaction number';
  const errors = {
    paidOn: !paidOn ? 'Enter the date' : paidOn > today ? 'Cannot be in the future' : null,
    ref: mode !== 'CASH' && !ref.trim() ? (mode === 'CHEQUE' ? 'Enter the cheque number' : 'Enter the UTR / transaction number') : null,
  };
  const save = async () => {
    setTouched(true);
    if (errors.paidOn || errors.ref) return;
    await mark.mutateAsync({ id: p.id!, body: { paidOn, mode, ref: ref.trim() || undefined, remark: remark.trim() || undefined } });
    props.onDone(`${formatRupees(p.amount)} to ${p.investor?.nameEn} marked paid.`);
  };
  return (
    <Dialog open onClose={props.onClose} fullWidth maxWidth="sm" fullScreen={phone}>
      <DialogTitle>Mark paid</DialogTitle>
      <DialogContent>
        <ErrorAlert error={mark.error} />
        <Alert severity="info" icon={false} sx={{ mb: 2 }}>
          <strong>{formatRupees(p.amount)}</strong> to {p.investor?.nameEn} ({p.investor?.customerNo}) · {p.refNo} ·{' '}
          {p.kind === 'MATURITY' ? 'maturity' : `return no. ${p.seqNo}`} due {formatDate(p.dueDate)}
        </Alert>
        <Stack spacing={2}>
          <TextField
            type="date"
            label="Paid on *"
            value={paidOn}
            onChange={(e) => setPaidOn(e.target.value)}
            slotProps={{ inputLabel: { shrink: true }, htmlInput: { max: today } }}
            error={touched && !!errors.paidOn}
            helperText={(touched && errors.paidOn) || ' '}
          />
          <TextField select label="Paid by *" value={mode} onChange={(e) => setMode(e.target.value as PaidMode)}>
            {(Object.keys(PAID_MODE) as PaidMode[]).map((m) => (
              <MenuItem key={m} value={m}>
                {PAID_MODE[m]}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            label={mode === 'CASH' ? refLabel : `${refLabel} *`}
            value={ref}
            onChange={(e) => setRef(e.target.value)}
            error={touched && !!errors.ref}
            helperText={(touched && errors.ref) || (mode === 'CASH' ? ' ' : 'From the PhonePe / bank app or the cheque')}
          />
          <TextField label="Remark" value={remark} onChange={(e) => setRemark(e.target.value)} multiline minRows={2} />
        </Stack>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={props.onClose}>Cancel</Button>
        <Button variant="contained" color="success" disabled={mark.isPending} onClick={() => void save().catch(() => {})}>
          Mark paid
        </Button>
      </DialogActions>
    </Dialog>
  );
}
