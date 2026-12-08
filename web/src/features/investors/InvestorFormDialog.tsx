import AddIcon from '@mui/icons-material/Add';
import DeleteIcon from '@mui/icons-material/DeleteOutlined';
import { zodResolver } from '@hookform/resolvers/zod';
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
  Divider,
  Grid,
  IconButton,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import dayjs from 'dayjs';
import { useState, type ChangeEvent, type FocusEvent, type ReactNode } from 'react';
import { useFieldArray, useForm, useWatch, type Path } from 'react-hook-form';

import { ConfirmDialog } from '../../components/ConfirmDialog';
import { ErrorAlert } from '../../components/ErrorAlert';
import {
  findDuplicates,
  useCreateInvestor,
  useUpdateInvestor,
  type Duplicate,
  type Investor,
  type SavedInvestor,
} from './api';
import { DuplicateList } from './DuplicateList';
import { formatAadhaar, upper } from './format';
import { emptyInvestor, formFromInvestor, investorSchema, toRequest, type InvestorForm } from './schemas';

type Simple = Exclude<Path<InvestorForm>, `nominees${string}`>;

/**
 * Create (no investor) or edit an investor (INVR-01). Checks for duplicates by mobile or PAN as soon as either is
 * typed (INVR-02). Built for non-technical staff: examples under every field, numbers keyboard on phones,
 * PAN / IFSC upper-cased and Aadhaar grouped as you type, live nominee share total.
 */
export function InvestorFormDialog(props: { investor?: Investor; onClose(): void; onSaved(saved: SavedInvestor): void }) {
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const editing = Boolean(props.investor);
  const piiVisible = Boolean(props.investor?.piiVisible);
  const create = useCreateInvestor();
  const update = useUpdateInvestor(props.investor?.id ?? '');
  const mutation = editing ? update : create;
  const [duplicates, setDuplicates] = useState<Duplicate[]>([]);
  const [confirmClose, setConfirmClose] = useState(false);

  const form = useForm<InvestorForm>({
    resolver: zodResolver(investorSchema),
    defaultValues: props.investor ? formFromInvestor(props.investor) : emptyInvestor,
  });
  const nominees = useFieldArray({ control: form.control, name: 'nominees' });
  const shares = useWatch({ control: form.control, name: 'nominees' }) ?? [];
  const totalShare = shares.reduce((t, n) => t + (Number(n?.sharePercent) || 0), 0);
  const { errors, isDirty, isSubmitting } = form.formState;
  const today = dayjs().format('YYYY-MM-DD');

  const checkDuplicates = async () => {
    const { mobile, pan } = form.getValues();
    const okMobile = investorSchema.shape.mobile.safeParse(mobile).success ? mobile.trim() : '';
    const okPan = pan.trim() && investorSchema.shape.pan.safeParse(pan).success ? pan.trim() : '';
    try {
      setDuplicates(await findDuplicates(okMobile, okPan, props.investor?.id));
    } catch {
      setDuplicates([]); // the check is a convenience; saving still works
    }
  };

  const submit = form.handleSubmit(async (v) => {
    const saved = await mutation.mutateAsync(toRequest(v, { editing, piiVisible }));
    props.onSaved(saved);
  });

  const close = () => (isDirty ? setConfirmClose(true) : props.onClose());

  /** A text field with an example underneath; the error replaces the example when there is one. */
  const field = (
    name: Simple,
    label: string,
    options: { hint?: string; format?: (v: string) => string; onBlur?: () => void; extra?: object } = {},
  ) => {
    const reg = form.register(name);
    return (
      <TextField
        fullWidth
        label={label}
        {...reg}
        onChange={(e: ChangeEvent<HTMLInputElement>) => {
          if (options.format) e.target.value = options.format(e.target.value);
          void reg.onChange(e);
        }}
        onBlur={(e: FocusEvent<HTMLInputElement>) => {
          void reg.onBlur(e);
          options.onBlur?.();
        }}
        error={!!errors[name]}
        helperText={(errors[name]?.message as string | undefined) ?? options.hint}
        {...options.extra}
      />
    );
  };

  const numeric = { slotProps: { htmlInput: { inputMode: 'numeric' } } };
  const keepHint = (masked: string | undefined, normal: string) =>
    editing && !piiVisible && masked ? `Saved as ${masked}. Leave blank to keep it, or type a new number.` : normal;

  return (
    <Dialog open onClose={close} fullWidth maxWidth="md" fullScreen={phone}>
      <form onSubmit={(e) => void submit(e).catch(() => {})} noValidate>
        <DialogTitle>{editing ? `Edit ${props.investor?.nameEn}` : 'New investor'}</DialogTitle>
        <DialogContent>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
            Only the fields marked * are required. You can add the rest later.
          </Typography>
          <ErrorAlert error={mutation.error} />
          {duplicates.length > 0 && (
            <Alert severity="warning" sx={{ mb: 2 }}>
              <strong>Is this the same person?</strong> These investors already have this mobile or PAN:
              <DuplicateList duplicates={duplicates} />
              If it is a different person, you can still save.
            </Alert>
          )}

          <Section title="Investor">
            <Grid size={{ xs: 12, sm: 6 }}>
              {field('nameEn', 'Name in English *', { hint: 'As on PAN / Aadhaar, e.g. Ramesh Shankar Patil' })}
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              {field('nameMr', 'नाव (मराठी)', {
                hint: 'In Marathi letters, printed on the note, e.g. रमेश शंकर पाटील. Use the Marathi keyboard (Windows: Win + Space).',
                extra: { lang: 'mr' },
              })}
            </Grid>
            <Grid size={{ xs: 12, sm: 4 }}>
              {field('mobile', 'Mobile *', {
                hint: '10 digits',
                onBlur: () => void checkDuplicates(),
                extra: { type: 'tel', slotProps: { htmlInput: { inputMode: 'tel', maxLength: 14 } } },
              })}
            </Grid>
            <Grid size={{ xs: 12, sm: 8 }}>{field('email', 'Email', { extra: { type: 'email' } })}</Grid>
            <Grid size={12}>{field('address', 'Address', { extra: { multiline: true, minRows: 2 } })}</Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              {field('dob', 'Date of birth', {
                hint: 'Used for birthday reminders to staff',
                extra: { type: 'date', slotProps: { inputLabel: { shrink: true }, htmlInput: { max: today } } },
              })}
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              {field('anniversary', 'Wedding anniversary', {
                extra: { type: 'date', slotProps: { inputLabel: { shrink: true }, htmlInput: { max: today } } },
              })}
            </Grid>
          </Section>

          <Section title="Aadhaar and PAN" note="Kept secret: most staff see only the last 4 characters.">
            <Grid size={{ xs: 12, sm: 6 }}>
              {field('aadhaar', 'Aadhaar number', {
                hint: keepHint(props.investor?.aadhaar, '12 digits, e.g. 1234 5678 9012'),
                format: formatAadhaar,
                extra: { slotProps: { htmlInput: { inputMode: 'numeric', maxLength: 14 } } },
              })}
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              {field('pan', 'PAN', {
                hint: keepHint(props.investor?.pan, 'e.g. ABCDE1234F'),
                format: upper,
                onBlur: () => void checkDuplicates(),
                extra: { slotProps: { htmlInput: { maxLength: 10 } } },
              })}
            </Grid>
          </Section>

          <Section title="Where to pay returns" note="Bank account with IFSC, or UPI id, or both.">
            <Grid size={{ xs: 12, sm: 5 }}>
              {field('bankAccount', 'Bank account number', {
                hint: keepHint(props.investor?.bankAccount, '9 to 18 digits'),
                extra: numeric,
              })}
            </Grid>
            <Grid size={{ xs: 12, sm: 3 }}>
              {field('ifsc', 'IFSC', { hint: 'On the cheque, e.g. SBIN0001234', format: upper, extra: { slotProps: { htmlInput: { maxLength: 11 } } } })}
            </Grid>
            <Grid size={{ xs: 12, sm: 4 }}>{field('upiId', 'UPI id', { hint: 'e.g. ramesh@okaxis' })}</Grid>
          </Section>

          <Divider textAlign="left" sx={{ mt: 3, mb: 1 }}>
            <Typography variant="subtitle2">Nominees</Typography>
          </Divider>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
            <Typography variant="body2" color="text.secondary" sx={{ flex: 1, minWidth: 200 }}>
              {nominees.fields.length === 0
                ? 'No nominee added. Add one if the investor wants to name someone.'
                : 'Shares of all nominees must add up to 100 %.'}
            </Typography>
            {nominees.fields.length > 0 && (
              <Chip
                size="small"
                color={totalShare === 100 ? 'success' : 'warning'}
                label={`Total share: ${totalShare} %`}
              />
            )}
            <Button
              size="small"
              variant="outlined"
              startIcon={<AddIcon />}
              onClick={() =>
                nominees.append({
                  name: '',
                  relation: '',
                  mobile: '',
                  sharePercent: Math.max(0, 100 - totalShare),
                })
              }
            >
              Add nominee
            </Button>
          </Box>
          {(errors.nominees?.root?.message || errors.nominees?.message) && (
            <Alert severity="error" sx={{ my: 1 }}>
              {errors.nominees?.root?.message ?? errors.nominees?.message}
            </Alert>
          )}
          {nominees.fields.map((f, i) => (
            <Grid container spacing={1} key={f.id} sx={{ mt: 1.5, alignItems: 'flex-start' }}>
              <Grid size={{ xs: 12, sm: 4 }}>
                <TextField
                  fullWidth
                  size="small"
                  label="Nominee name *"
                  {...form.register(`nominees.${i}.name`)}
                  error={!!errors.nominees?.[i]?.name}
                  helperText={errors.nominees?.[i]?.name?.message}
                />
              </Grid>
              <Grid size={{ xs: 6, sm: 2 }}>
                <TextField
                  fullWidth
                  size="small"
                  label="Relation *"
                  placeholder="Wife, Son…"
                  {...form.register(`nominees.${i}.relation`)}
                  error={!!errors.nominees?.[i]?.relation}
                  helperText={errors.nominees?.[i]?.relation?.message}
                />
              </Grid>
              <Grid size={{ xs: 6, sm: 3 }}>
                <TextField
                  fullWidth
                  size="small"
                  label="Nominee mobile"
                  type="tel"
                  {...form.register(`nominees.${i}.mobile`)}
                  error={!!errors.nominees?.[i]?.mobile}
                  helperText={errors.nominees?.[i]?.mobile?.message}
                />
              </Grid>
              <Grid size={{ xs: 8, sm: 2 }}>
                <TextField
                  fullWidth
                  size="small"
                  type="number"
                  label="Share %"
                  slotProps={{ htmlInput: { min: 1, max: 100, inputMode: 'numeric' } }}
                  {...form.register(`nominees.${i}.sharePercent`, { valueAsNumber: true })}
                  error={!!errors.nominees?.[i]?.sharePercent}
                  helperText={errors.nominees?.[i]?.sharePercent?.message}
                />
              </Grid>
              <Grid size={{ xs: 4, sm: 1 }}>
                <IconButton aria-label={`Remove nominee ${i + 1}`} onClick={() => nominees.remove(i)}>
                  <DeleteIcon />
                </IconButton>
              </Grid>
            </Grid>
          ))}
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={close}>Cancel</Button>
          <Button
            type="submit"
            variant="contained"
            disabled={isSubmitting}
            startIcon={isSubmitting ? <CircularProgress size={16} color="inherit" /> : undefined}
          >
            {editing ? 'Save changes' : 'Create'}
          </Button>
        </DialogActions>
      </form>
      <ConfirmDialog
        open={confirmClose}
        title="Discard changes?"
        message="You have typed details that are not saved yet."
        confirmLabel="Discard"
        danger
        onConfirm={props.onClose}
        onClose={() => setConfirmClose(false)}
      />
    </Dialog>
  );
}

function Section({ title, note, children }: { title: string; note?: string; children: ReactNode }) {
  return (
    <>
      <Divider textAlign="left" sx={{ mt: 3, mb: note ? 0.5 : 1.5 }}>
        <Typography variant="subtitle2">{title}</Typography>
      </Divider>
      {note && (
        <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>
          {note}
        </Typography>
      )}
      <Grid container spacing={2}>
        {children}
      </Grid>
    </>
  );
}
