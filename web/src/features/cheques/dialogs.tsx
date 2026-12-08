import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  InputAdornment,
  MenuItem,
  Stack,
  Switch,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import { useState, type ReactNode } from 'react';

import { ErrorAlert } from '../../components/ErrorAlert';
import { formatRupees, rupeesToPaise } from '../../lib/money';
import {
  NEXT,
  PURPOSE,
  STATUS,
  useCreateAccount,
  useCreateBook,
  useLeafAction,
  useUpdateAccount,
  type Account,
  type Leaf,
  type LeafStatus,
  type Purpose,
} from './api';

/** Shared dialog frame: full screen on phones, error at the top, Cancel / confirm at the bottom. */
function Frame(props: { title: string; error?: unknown; busy?: boolean; confirm: string; onClose(): void; onConfirm(): void; children: ReactNode }) {
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  return (
    <Dialog open onClose={props.onClose} fullWidth maxWidth="sm" fullScreen={phone}>
      <DialogTitle>{props.title}</DialogTitle>
      <DialogContent>
        <ErrorAlert error={props.error} />
        <Stack spacing={2} sx={{ mt: 1 }}>
          {props.children}
        </Stack>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={props.onClose}>Cancel</Button>
        <Button variant="contained" disabled={props.busy} onClick={props.onConfirm}>
          {props.confirm}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

const required = (v: string) => (v.trim() === '' ? 'Required' : null);

/** CHQ-01: add a bank account, or edit one (the account number cannot change). */
export function AccountDialog(props: { account?: Account; onClose(): void; onDone(message: string): void }) {
  const editing = Boolean(props.account);
  const create = useCreateAccount();
  const update = useUpdateAccount();
  const m = editing ? update : create;
  const [v, setV] = useState({
    bank: props.account?.bank ?? '',
    branch: props.account?.branch ?? '',
    accountNo: '',
    ifsc: props.account?.ifsc ?? '',
    active: props.account?.active ?? true,
  });
  const [touched, setTouched] = useState(false);
  const errors = {
    bank: required(v.bank),
    accountNo: editing ? null : /^\d{9,18}$/.test(v.accountNo.replace(/[\s-]/g, '')) ? null : '9 to 18 digits',
    ifsc: /^[A-Z]{4}0[A-Z0-9]{6}$/.test(v.ifsc.trim().toUpperCase()) ? null : 'e.g. SBIN0001234',
  };
  const save = async () => {
    setTouched(true);
    if (Object.values(errors).some(Boolean)) return;
    if (props.account) {
      await update.mutateAsync({ id: props.account.id!, body: { bank: v.bank, branch: v.branch || undefined, ifsc: v.ifsc, active: v.active } });
      props.onDone('Bank account saved.');
    } else {
      await create.mutateAsync({ bank: v.bank, branch: v.branch || undefined, accountNo: v.accountNo, ifsc: v.ifsc });
      props.onDone('Bank account added. Now add its cheque book.');
    }
  };
  const field = (k: 'bank' | 'branch' | 'accountNo' | 'ifsc', label: string, hint: string, extra: object = {}) => (
    <TextField
      label={label}
      value={v[k]}
      onChange={(e) => setV({ ...v, [k]: k === 'ifsc' ? e.target.value.toUpperCase() : e.target.value })}
      error={touched && !!errors[k as keyof typeof errors]}
      helperText={(touched && errors[k as keyof typeof errors]) || hint}
      {...extra}
    />
  );
  return (
    <Frame
      title={editing ? `Edit ${props.account?.label}` : 'Add bank account'}
      error={m.error}
      busy={m.isPending}
      confirm="Save"
      onClose={props.onClose}
      onConfirm={() => void save().catch(() => {})}
    >
      {field('bank', 'Bank *', 'e.g. State Bank of India')}
      {field('branch', 'Branch', 'e.g. Lohoner')}
      {editing ? (
        <TextField label="Account number" value={props.account?.accountNo ?? ''} disabled helperText="The account number cannot be changed" />
      ) : (
        field('accountNo', 'Account number *', 'Stored secretly; staff see only the last 4 digits', { slotProps: { htmlInput: { inputMode: 'numeric' } } })
      )}
      {field('ifsc', 'IFSC *', 'On the cheque, e.g. SBIN0001234', { slotProps: { htmlInput: { maxLength: 11 } } })}
      {editing && (
        <FormControlLabel
          control={<Switch checked={v.active} onChange={(e) => setV({ ...v, active: e.target.checked })} />}
          label={v.active ? 'Active: cheques can be issued' : 'Inactive: no new books or security cheques'}
        />
      )}
    </Frame>
  );
}

/** CHQ-02: a cheque book from first to last number. */
export function BookDialog(props: { accounts: Account[]; defaultAccountId?: string; onClose(): void; onDone(message: string): void }) {
  const create = useCreateBook();
  const active = props.accounts.filter((a) => a.active);
  const [v, setV] = useState({ bankAccountId: props.defaultAccountId ?? active[0]?.id ?? '', firstNo: '', lastNo: '' });
  const [touched, setTouched] = useState(false);
  const digits = (s: string) => /^\d{1,10}$/.test(s.trim());
  const count = digits(v.firstNo) && digits(v.lastNo) ? Number(v.lastNo) - Number(v.firstNo) + 1 : null;
  const errors = {
    bankAccountId: v.bankAccountId ? null : 'Choose the bank account',
    firstNo: digits(v.firstNo) ? null : 'Digits only, e.g. 006276',
    lastNo: !digits(v.lastNo) ? 'Digits only, e.g. 006325' : count !== null && count < 1 ? 'Must be after the first number' : count !== null && count > 500 ? 'At most 500 cheques in a book' : null,
  };
  const save = async () => {
    setTouched(true);
    if (Object.values(errors).some(Boolean)) return;
    const b = await create.mutateAsync({ bankAccountId: v.bankAccountId, firstNo: v.firstNo.trim(), lastNo: v.lastNo.trim() });
    props.onDone(`Cheque book ${b.range} added with ${b.leafCount} cheques.`);
  };
  return (
    <Frame title="Add cheque book" error={create.error} busy={create.isPending} confirm="Add book" onClose={props.onClose} onConfirm={() => void save().catch(() => {})}>
      <TextField
        select
        label="Bank account *"
        value={v.bankAccountId}
        onChange={(e) => setV({ ...v, bankAccountId: e.target.value })}
        error={touched && !!errors.bankAccountId}
        helperText={(touched && errors.bankAccountId) || ' '}
      >
        {active.map((a) => (
          <MenuItem key={a.id} value={a.id}>
            {a.label}
          </MenuItem>
        ))}
      </TextField>
      <Stack direction="row" spacing={2}>
        <TextField
          fullWidth
          label="First cheque no. *"
          value={v.firstNo}
          onChange={(e) => setV({ ...v, firstNo: e.target.value })}
          error={touched && !!errors.firstNo}
          helperText={(touched && errors.firstNo) || 'Keep the zeros, e.g. 006276'}
          slotProps={{ htmlInput: { inputMode: 'numeric' } }}
        />
        <TextField
          fullWidth
          label="Last cheque no. *"
          value={v.lastNo}
          onChange={(e) => setV({ ...v, lastNo: e.target.value })}
          error={touched && !!errors.lastNo}
          helperText={(touched && errors.lastNo) || 'e.g. 006325'}
          slotProps={{ htmlInput: { inputMode: 'numeric' } }}
        />
      </Stack>
      {count !== null && count >= 1 && count <= 500 && (
        <Alert severity="info">This book has {count} cheques. Each one gets its own row in the register.</Alert>
      )}
    </Frame>
  );
}

/** CHQ-03: issue an unused cheque. Empty dates are printed as BLANK. */
export function IssueDialog(props: { leaf: Leaf; onClose(): void; onDone(message: string): void }) {
  const act = useLeafAction();
  const [v, setV] = useState({ purpose: 'LOAN_PDC' as Purpose, issuedTo: '', amount: '', chequeDate: '', maturityDate: '', remark: '' });
  const [touched, setTouched] = useState(false);
  const paise = v.amount.trim() ? rupeesToPaise(v.amount) : undefined;
  const errors = { issuedTo: required(v.issuedTo), amount: v.amount.trim() && !paise ? 'Enter the amount in rupees' : null };
  const save = async () => {
    setTouched(true);
    if (Object.values(errors).some(Boolean)) return;
    await act.mutateAsync({
      id: props.leaf.id!,
      action: 'issue',
      body: {
        purpose: v.purpose,
        issuedTo: v.issuedTo.trim(),
        amount: paise ?? undefined,
        chequeDate: v.chequeDate || undefined,
        maturityDate: v.maturityDate || undefined,
        remark: v.remark.trim() || undefined,
        version: props.leaf.version,
      },
    });
    props.onDone(`Cheque ${props.leaf.chequeNo} issued to ${v.issuedTo.trim()}.`);
  };
  const dateField = (k: 'chequeDate' | 'maturityDate', label: string) => (
    <TextField
      fullWidth
      type="date"
      label={label}
      value={v[k]}
      onChange={(e) => setV({ ...v, [k]: e.target.value })}
      slotProps={{ inputLabel: { shrink: true } }}
      helperText={v[k] ? ' ' : 'Leave empty for BLANK'}
    />
  );
  return (
    <Frame
      title={`Issue cheque ${props.leaf.chequeNo}`}
      error={act.error}
      busy={act.isPending}
      confirm="Issue cheque"
      onClose={props.onClose}
      onConfirm={() => void save().catch(() => {})}
    >
      <Typography variant="body2" color="text.secondary">
        {props.leaf.bankLabel} · book {props.leaf.bookRange}. Security cheques for investments are issued from the investment itself.
      </Typography>
      <TextField select label="Purpose" value={v.purpose} onChange={(e) => setV({ ...v, purpose: e.target.value as Purpose })}>
        {(['LOAN_PDC', 'LOAN_CLOSURE', 'OTHER'] as Purpose[]).map((p) => (
          <MenuItem key={p} value={p}>
            {PURPOSE[p]}
          </MenuItem>
        ))}
      </TextField>
      <TextField
        label="Issued to *"
        value={v.issuedTo}
        onChange={(e) => setV({ ...v, issuedTo: e.target.value })}
        error={touched && !!errors.issuedTo}
        helperText={(touched && errors.issuedTo) || 'Name on the cheque'}
      />
      <TextField
        label="Amount"
        value={v.amount}
        onChange={(e) => setV({ ...v, amount: e.target.value })}
        error={touched && !!errors.amount}
        helperText={(touched && errors.amount) || (paise ? formatRupees(paise) : 'Optional')}
        slotProps={{ input: { startAdornment: <InputAdornment position="start">₹</InputAdornment> }, htmlInput: { inputMode: 'decimal' } }}
      />
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        {dateField('chequeDate', 'Cheque date')}
        {dateField('maturityDate', 'Maturity date')}
      </Stack>
      <TextField label="Remark" value={v.remark} onChange={(e) => setV({ ...v, remark: e.target.value })} multiline minRows={2} />
    </Frame>
  );
}

/** CHQ-05: change status with a remark; only the allowed next steps are offered. */
export function StatusDialog(props: { leaf: Leaf; onClose(): void; onDone(message: string): void }) {
  const act = useLeafAction();
  const options = NEXT[props.leaf.status as LeafStatus] ?? [];
  const [to, setTo] = useState<LeafStatus>(options[0]);
  const [remark, setRemark] = useState('');
  const [touched, setTouched] = useState(false);
  const save = async () => {
    setTouched(true);
    if (!remark.trim()) return;
    await act.mutateAsync({ id: props.leaf.id!, action: 'status', body: { status: to, remark: remark.trim(), version: props.leaf.version } });
    props.onDone(`Cheque ${props.leaf.chequeNo} marked ${STATUS[to].label.toLowerCase()}.`);
  };
  return (
    <Frame
      title={`Change cheque ${props.leaf.chequeNo}`}
      error={act.error}
      busy={act.isPending}
      confirm="Save"
      onClose={props.onClose}
      onConfirm={() => void save().catch(() => {})}
    >
      <Typography variant="body2">
        Now: <strong>{STATUS[props.leaf.status as LeafStatus]?.label}</strong>
        {props.leaf.issuedTo ? ` · issued to ${props.leaf.issuedTo}` : ''}
      </Typography>
      <TextField select label="Mark as" value={to} onChange={(e) => setTo(e.target.value as LeafStatus)}>
        {options.map((s) => (
          <MenuItem key={s} value={s}>
            {STATUS[s].label}
          </MenuItem>
        ))}
      </TextField>
      <TextField
        label="Remark *"
        value={remark}
        onChange={(e) => setRemark(e.target.value)}
        multiline
        minRows={2}
        error={touched && !remark.trim()}
        helperText={touched && !remark.trim() ? 'Please write why' : 'e.g. Party lost the cheque; stop requested at bank'}
      />
    </Frame>
  );
}
