import ArrowBackIcon from '@mui/icons-material/ArrowBack';
import CheckIcon from '@mui/icons-material/CheckCircleOutlined';
import EditIcon from '@mui/icons-material/Edit';
import SendIcon from '@mui/icons-material/Send';
import UndoIcon from '@mui/icons-material/Undo';
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  InputAdornment,
  Link as MuiLink,
  Paper,
  TextField,
  Typography,
} from '@mui/material';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ConfirmDialog } from '../../components/ConfirmDialog';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { NoteButtons } from './NoteButtons';
import { errorMessage } from '../../lib/errors';
import { formatDate, formatDateTime } from '../../lib/format';
import { formatRupees, paiseToInput, rupeesToPaise } from '../../lib/money';
import { useInvestment, useInvestmentAction, type Investment } from './api';
import { BASIS, MODE, STATUS, TYPE, frequencyText, tenureSentence } from './labels';
import { PayoutTable } from '../payouts/PayoutTable';
import { PreviewCard } from './PreviewCard';

export function InvestmentDetailPage() {
  const { id = '' } = useParams();
  const q = useInvestment(id);
  if (q.isPending) return <CircularProgress />;
  if (q.error || !q.data) return <ErrorAlert error={q.error ?? new Error('Investment not found')} />;
  return <InvestmentDetail key={id} i={q.data} />;
}

function InvestmentDetail({ i }: { i: Investment }) {
  const { can, me } = useAuth();
  const navigate = useNavigate();
  const notify = useNotify();
  const act = useInvestmentAction();
  const [dialog, setDialog] = useState<'activate' | 'reject' | 'override' | null>(null);
  const status = STATUS[i.status ?? ''];
  const draft = i.status === 'DRAFT';
  const pending = i.status === 'PENDING_APPROVAL';
  const canActivate = can('INVESTMENT:ACTIVATE');
  const canEdit = can('INVESTMENT:EDIT') || (can('INVESTMENT:CREATE') && i.createdBy === me?.id);
  const fixed = i.type === 'FIXED';
  const tenureLine = tenureSentence({
    type: i.type,
    tenureType: i.tenureType,
    noticeDays: i.noticeDays,
    tenureMonths: i.tenureMonths,
    frequency: frequencyText(i.frequency, i.customEvery, i.customUnit),
    principal: formatRupees(i.amount),
    maturityAmount: formatRupees(i.maturityAmount),
    maturityDate: i.maturityDate ? formatDate(i.maturityDate) : undefined,
  });

  const run = async (a: Parameters<typeof act.mutateAsync>[0], message: string) => {
    try {
      await act.mutateAsync(a);
      notify(message);
      setDialog(null);
    } catch (e) {
      notify(errorMessage(e), 'error');
    }
  };

  return (
    <>
      <Button component={Link} to="/investments" startIcon={<ArrowBackIcon />} sx={{ mb: 1 }}>
        Investments
      </Button>
      <PageHeader
        title={i.refNo ?? `${TYPE[i.type ?? '']} (draft)`}
        subtitle={`${i.investor?.nameEn} · ${i.investor?.customerNo} · ${formatRupees(i.amount)} invested on ${formatDate(i.investDate)}`}
        actions={<Chip label={status?.label ?? i.status} color={status?.color} />}
      />

      {draft && i.rejectionReason && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          <strong>Sent back by Admin:</strong> {i.rejectionReason}. Edit the draft and send it again.
        </Alert>
      )}
      {pending && !canActivate && (
        <Alert severity="info" sx={{ mb: 2 }}>
          Waiting for an Admin to approve (sent {formatDateTime(i.submittedAt)}). You will see the Ref. No. once it is approved.
        </Alert>
      )}
      {pending && canActivate && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          This investment is waiting for your approval. Check the details and the calculation, then approve or send it back.
        </Alert>
      )}

      {(draft || pending) && !i.securityCheque && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          No security cheque chosen yet. {draft && canEdit ? 'Use "Edit draft" to choose one' : 'It must be chosen'} before this investment can be sent
          for approval or activated.
        </Alert>
      )}
      <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mb: 2 }}>
        {draft && canEdit && (
          <Button variant="outlined" startIcon={<EditIcon />} onClick={() => navigate(`/investments/${i.id}/edit`)}>
            Edit draft
          </Button>
        )}
        {draft && canEdit && !canActivate && (
          <Button variant="contained" startIcon={<SendIcon />} disabled={act.isPending} onClick={() => void run({ id: i.id!, action: 'submit' }, 'Sent to Admin for approval.')}>
            Send for approval
          </Button>
        )}
        {(draft || pending) && canActivate && (
          <Button variant="contained" color="success" startIcon={<CheckIcon />} onClick={() => setDialog('activate')}>
            {pending ? 'Approve and activate' : 'Activate'}
          </Button>
        )}
        {pending && canActivate && (
          <Button variant="outlined" color="warning" startIcon={<UndoIcon />} onClick={() => setDialog('reject')}>
            Send back
          </Button>
        )}
        {(draft || pending || i.status === 'ACTIVE') && can('INVESTMENT:OVERRIDE_RETURN') && (
          <Button onClick={() => setDialog('override')}>{fixed ? 'Change maturity amount' : 'Change return amount'}</Button>
        )}
      </Box>

      {i.status === 'ACTIVE' && i.refNo && <NoteButtons investmentId={i.id!} refNo={i.refNo} />}

      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 7 }}>
          <Paper sx={{ p: 2 }}>
            <Typography variant="subtitle1" gutterBottom>
              Details
            </Typography>
            <Fields
              rows={[
                ['Investor', <MuiLink component={Link} to={`/investors/${i.investor?.id}`}>{`${i.investor?.nameEn} (${i.investor?.customerNo})`}</MuiLink>],
                ['Marathi name', i.investor?.nameMr],
                ['Type', TYPE[i.type ?? '']],
                ['Amount', formatRupees(i.amount)],
                ['Money received by', MODE[i.mode ?? '']],
                ['Investment date', formatDate(i.investDate)],
                ['Return rate', i.rateBp ? `${i.rateBp / 100} % ${BASIS[i.rateBasis ?? '']}` : undefined],
                ...(!fixed
                  ? ([
                      ['Return', `${formatRupees(i.payoutAmount)} ${frequencyText(i.frequency, i.customEvery, i.customUnit)}`],
                      ['Payout day', i.payoutDay ? `Day ${i.payoutDay} of the month` : undefined],
                      ['First payout', formatDate(i.firstPayoutDate)],
                      ['Pay returns by', MODE[i.payoutMode ?? '']],
                      ['How long', tenureLine],
                    ] as [string, React.ReactNode][])
                  : ([['How long', tenureLine]] as [string, React.ReactNode][])),
                ['Maturity', i.maturityDate ? `${formatRupees(i.maturityAmount)} on ${formatDate(i.maturityDate)}` : undefined],
                ['Changed amount', i.overrideReason ? `Reason: ${i.overrideReason}` : undefined],
                ['Security cheque', i.securityCheque ? `Cheque ${i.securityCheque.chequeNo} · ${i.securityCheque.bankLabel} · ${i.securityCheque.status === 'ISSUED' ? 'issued and locked' : 'locked when activated'}` : 'None chosen'],
                ['Remarks', i.remarks],
                ['Activated', i.activatedAt ? formatDateTime(i.activatedAt) : undefined],
              ]}
            />
          </Paper>
          {i.status === 'ACTIVE' ? (
            <PayoutTable investmentId={i.id!} title="Payout schedule" />
          ) : (
            <Alert severity="info" sx={{ mt: 2 }}>
              The payout schedule is created when the investment is activated. The printable note comes with a later step.
            </Alert>
          )}
        </Grid>
        <Grid size={{ xs: 12, md: 5 }}>
          <PreviewCard preview={i.calculation} periodText={frequencyText(i.frequency, i.customEvery, i.customUnit)} title="Returns and schedule" tenureText={tenureLine} />
        </Grid>
      </Grid>

      <ConfirmDialog
        open={dialog === 'activate'}
        title={pending ? 'Approve and activate?' : 'Activate this investment?'}
        message={`The investment gets the next ${fixed ? 'FTIN' : 'MOIN'} Ref. No. and becomes active. After this, only the amount can be changed (by an Admin, with a reason).`}
        confirmLabel={pending ? 'Approve' : 'Activate'}
        busy={act.isPending}
        onConfirm={() => void run({ id: i.id!, action: 'activate' }, 'Investment is active.')}
        onClose={() => setDialog(null)}
      />
      {dialog === 'reject' && (
        <ReasonDialog
          title="Send back to staff"
          label="What should be corrected?"
          confirm="Send back"
          busy={act.isPending}
          onClose={() => setDialog(null)}
          onConfirm={(reason) => void run({ id: i.id!, action: 'reject', reason }, 'Sent back to staff as a draft.')}
        />
      )}
      {dialog === 'override' && (
        <OverrideDialog
          i={i}
          busy={act.isPending}
          onClose={() => setDialog(null)}
          onConfirm={(amount, reason) => void run({ id: i.id!, action: 'override', amount, reason }, 'Amount changed. It is recorded in the activity log.')}
        />
      )}
    </>
  );
}

function Fields({ rows }: { rows: [string, React.ReactNode][] }) {
  return (
    <Box component="dl" sx={{ display: 'grid', gridTemplateColumns: { xs: '130px 1fr', sm: '170px 1fr' }, rowGap: 1, m: 0 }}>
      {rows
        .filter(([, v]) => v !== undefined && v !== '' && v !== null)
        .map(([label, value]) => (
          <Box key={label} sx={{ display: 'contents' }}>
            <Typography component="dt" variant="body2" color="text.secondary">
              {label}
            </Typography>
            <Typography component="dd" variant="body2" sx={{ m: 0 }}>
              {value}
            </Typography>
          </Box>
        ))}
    </Box>
  );
}

function ReasonDialog(props: { title: string; label: string; confirm: string; busy: boolean; onClose(): void; onConfirm(reason: string): void }) {
  const [reason, setReason] = useState('');
  const [touched, setTouched] = useState(false);
  const missing = reason.trim() === '';
  return (
    <Dialog open onClose={props.onClose} fullWidth maxWidth="sm">
      <DialogTitle>{props.title}</DialogTitle>
      <DialogContent>
        <TextField
          autoFocus
          fullWidth
          multiline
          minRows={3}
          label={props.label}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          error={touched && missing}
          helperText={touched && missing ? 'Please write the reason' : 'Staff will see this message'}
          sx={{ mt: 1 }}
        />
      </DialogContent>
      <DialogActions>
        <Button onClick={props.onClose}>Cancel</Button>
        <Button variant="contained" disabled={props.busy} onClick={() => (missing ? setTouched(true) : props.onConfirm(reason.trim()))}>
          {props.confirm}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/** INVT-03: Admin changes the calculated amount with a reason; both values stay in the activity log. */
function OverrideDialog(props: { i: Investment; busy: boolean; onClose(): void; onConfirm(amount: number, reason: string): void }) {
  const fixed = props.i.type === 'FIXED';
  const current = fixed ? props.i.maturityAmount : props.i.payoutAmount;
  const [amount, setAmount] = useState(paiseToInput(current));
  const [reason, setReason] = useState('');
  const [touched, setTouched] = useState(false);
  const paise = rupeesToPaise(amount);
  const amountError = !paise ? 'Enter the amount in rupees' : null;
  const reasonError = reason.trim() === '' ? 'Please write the reason' : null;
  return (
    <Dialog open onClose={props.onClose} fullWidth maxWidth="sm">
      <DialogTitle>{fixed ? 'Change maturity amount' : 'Change return amount'}</DialogTitle>
      <DialogContent>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Calculated: {formatRupees(fixed ? props.i.calculation?.calculatedMaturity ?? props.i.maturityAmount : props.i.payoutAmountCalculated)}. Now:{' '}
          {formatRupees(current)}. The old and new amounts and your reason are kept in the activity log.
        </Typography>
        <TextField
          fullWidth
          label={fixed ? 'New maturity amount' : 'New return per period'}
          value={amount}
          onChange={(e) => setAmount(e.target.value)}
          error={touched && !!amountError}
          helperText={touched && amountError}
          slotProps={{ input: { startAdornment: <InputAdornment position="start">₹</InputAdornment> }, htmlInput: { inputMode: 'decimal' } }}
          sx={{ mb: 2 }}
        />
        <TextField
          fullWidth
          multiline
          minRows={2}
          label="Reason"
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          error={touched && !!reasonError}
          helperText={touched ? reasonError : 'e.g. Agreed ₹21,000 with the investor'}
        />
      </DialogContent>
      <DialogActions>
        <Button onClick={props.onClose}>Cancel</Button>
        <Button
          variant="contained"
          disabled={props.busy}
          onClick={() => (amountError || reasonError ? setTouched(true) : props.onConfirm(paise!, reason.trim()))}
        >
          Save
        </Button>
      </DialogActions>
    </Dialog>
  );
}
