import ArrowBackIcon from '@mui/icons-material/ArrowBack';
import { zodResolver } from '@hookform/resolvers/zod';
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  CircularProgress,
  Grid,
  InputAdornment,
  Link as MuiLink,
  MenuItem,
  Paper,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material';
import { useEffect, useMemo, useState, type ReactNode } from 'react';
import { Controller, useForm, useWatch, type Path } from 'react-hook-form';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { useAvailableCheques } from '../cheques/api';
import { useInvestor, useInvestors } from '../investors/api';
import {
  useCreateInvestment,
  useInvestment,
  useInvestmentAction,
  usePreview,
  useUpdateInvestment,
  type Investment,
} from './api';
import { emptyForm, formFromInvestment, investmentSchema, toRequest, toTerms, type InvestmentForm } from './form';
import { FREQUENCY, MODE, frequencyText } from './labels';
import { PreviewCard } from './PreviewCard';

/** New investment (route /investments/new?investorId=…) or edit of a draft (/investments/:id/edit). */
export function InvestmentFormPage() {
  const { id } = useParams();
  const existing = useInvestment(id ?? '');
  if (id) {
    if (existing.isPending) return <CircularProgress />;
    if (existing.error || !existing.data) return <ErrorAlert error={existing.error} />;
    return <InvestmentFormView key={id} investment={existing.data} />;
  }
  return <InvestmentFormView />;
}

type Save = 'draft' | 'submit' | 'activate';

function InvestmentFormView({ investment }: { investment?: Investment }) {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const notify = useNotify();
  const { can } = useAuth();
  const editing = Boolean(investment);
  const canActivate = can('INVESTMENT:ACTIVATE');
  const create = useCreateInvestment();
  const update = useUpdateInvestment(investment?.id ?? '');
  const action = useInvestmentAction();
  const [saving, setSaving] = useState<Save | null>(null);
  const [error, setError] = useState<unknown>(null);

  const form = useForm<InvestmentForm>({
    resolver: zodResolver(investmentSchema),
    defaultValues: investment ? formFromInvestment(investment) : emptyForm(params.get('investorId') ?? ''),
  });
  const { errors } = form.formState;
  const v = useWatch({ control: form.control }) as InvestmentForm;

  // Live preview: recalculate when the terms settle for a moment.
  const terms = useMemo(() => toTerms(v), [v]);
  const [debounced, setDebounced] = useState(terms);
  useEffect(() => {
    const t = setTimeout(() => setDebounced(terms), 350);
    return () => clearTimeout(t);
  }, [terms]);
  const preview = usePreview(debounced);

  const monthly = v.type === 'MONTHLY';
  const byDays = v.frequency === 'CUSTOM' && v.customUnit === 'DAYS';
  const investDay = v.investDate ? Number(v.investDate.slice(8, 10)) : undefined;

  const save = (mode: Save) =>
    form.handleSubmit(async (values) => {
      const t = toTerms(values);
      if (!t) return;
      if (mode !== 'draft' && !values.securityChequeId) {
        form.setError('securityChequeId', {
          message: 'Choose the security cheque. It is needed before the investment can be approved. You can also save as draft and add it later.',
        });
        document.getElementById('security-cheque')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
        return;
      }
      setSaving(mode);
      setError(null);
      try {
        const req = toRequest(values, t);
        let saved = investment
          ? await update.mutateAsync({ terms: req.terms, mode: req.mode, payoutMode: req.payoutMode, remarks: req.remarks, securityChequeId: req.securityChequeId })
          : await create.mutateAsync(req);
        if (mode !== 'draft') saved = await action.mutateAsync({ id: saved.id!, action: mode });
        notify(
          mode === 'activate'
            ? `Investment activated: Ref. No. ${saved.refNo}.`
            : mode === 'submit'
              ? 'Sent to Admin for approval.'
              : 'Saved as draft.',
        );
        navigate(`/investments/${saved.id}`, { replace: true });
      } catch (e) {
        setError(e);
      } finally {
        setSaving(null);
      }
    })();

  const text = (name: Path<InvestmentForm>, label: string, hint?: ReactNode, extra: object = {}) => (
    <TextField
      fullWidth
      label={label}
      {...form.register(name)}
      error={!!errors[name as keyof InvestmentForm]}
      helperText={(errors[name as keyof InvestmentForm]?.message as string | undefined) ?? hint}
      {...extra}
    />
  );
  const select = (name: Path<InvestmentForm>, label: string, options: Record<string, string>, hint?: string) => (
    <Controller
      control={form.control}
      name={name}
      render={({ field }) => (
        <TextField select fullWidth label={label} {...field} value={field.value ?? ''} helperText={hint}>
          {Object.entries(options).map(([k, l]) => (
            <MenuItem key={k} value={k}>
              {l}
            </MenuItem>
          ))}
        </TextField>
      )}
    />
  );
  const rupees = { slotProps: { input: { startAdornment: <InputAdornment position="start">₹</InputAdornment> }, htmlInput: { inputMode: 'decimal' } } };
  const numeric = { slotProps: { htmlInput: { inputMode: 'numeric' } } };

  return (
    <>
      <Button component={Link} to={investment ? `/investments/${investment.id}` : '/investments'} startIcon={<ArrowBackIcon />} sx={{ mb: 1 }}>
        {investment ? 'Back to investment' : 'Investments'}
      </Button>
      <PageHeader
        title={editing ? 'Edit draft investment' : 'New investment'}
        subtitle="The calculation on the right updates as you type. Fields marked * are required."
      />
      {investment?.rejectionReason && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          Sent back by Admin: {investment.rejectionReason}
        </Alert>
      )}
      <ErrorAlert error={error} />
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 7 }}>
          <Section title="Investor">
            <Grid size={12}>
              {investment ? (
                <Typography>
                  {investment.investor?.nameEn} ({investment.investor?.customerNo})
                </Typography>
              ) : (
                <Controller
                  control={form.control}
                  name="investorId"
                  render={({ field }) => (
                    <InvestorPicker value={field.value} onChange={field.onChange} error={errors.investorId?.message} />
                  )}
                />
              )}
            </Grid>
          </Section>

          <Section title="Investment">
            <Grid size={12}>
              <Controller
                control={form.control}
                name="type"
                render={({ field }) => (
                  <ToggleButtonGroup exclusive fullWidth color="primary" value={field.value} onChange={(_, t) => t && field.onChange(t)}>
                    <ToggleButton value="MONTHLY">Monthly return (MOIN)</ToggleButton>
                    <ToggleButton value="FIXED">Fixed term (FTIN)</ToggleButton>
                  </ToggleButtonGroup>
                )}
              />
              <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                {monthly ? 'The investor gets a return regularly (e.g. every month).' : 'The investor gets one amount on the maturity date.'}
              </Typography>
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              {text('amount', 'Amount invested *', preview.data?.amountInWords?.en ?? 'In rupees, e.g. 1000000 for ₹10 lakh', rupees)}
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              {text('investDate', 'Investment date *', 'The day the money was received', { type: 'date', slotProps: { inputLabel: { shrink: true } } })}
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>{select('mode', 'Received by *', MODE)}</Grid>
          </Section>

          {monthly ? (
            <Section title="Return">
              <Grid size={{ xs: 6, sm: 4 }}>
                {text('rate', 'Rate *', 'e.g. 2', { slotProps: { input: { endAdornment: <InputAdornment position="end">%</InputAdornment> }, htmlInput: { inputMode: 'decimal' } } })}
              </Grid>
              <Grid size={{ xs: 6, sm: 4 }}>{select('rateBasis', 'Rate is', { PER_MONTH: 'per month', PER_YEAR: 'per year' })}</Grid>
              <Grid size={{ xs: 12, sm: 4 }}>{select('frequency', 'Pay return', FREQUENCY)}</Grid>
              {v.frequency === 'CUSTOM' && (
                <>
                  <Grid size={{ xs: 6, sm: 4 }}>{text('customEvery', 'Every *', 'Number', numeric)}</Grid>
                  <Grid size={{ xs: 6, sm: 4 }}>{select('customUnit', 'Unit', { MONTHS: 'months', DAYS: 'days' })}</Grid>
                </>
              )}
              {!byDays && (
                <Grid size={{ xs: 12, sm: 4 }}>
                  {text('payoutDay', 'Payout day of month', v.payoutDay ? 'Changed by you' : `Automatic: ${investDay ?? '–'} (investment date's day)`, {
                    ...numeric,
                    placeholder: investDay ? String(investDay) : '',
                  })}
                </Grid>
              )}
              <Grid size={{ xs: 12, sm: 8 }}>
                <TextField
                  fullWidth
                  type="date"
                  label="First payout date"
                  slotProps={{ inputLabel: { shrink: true } }}
                  value={v.firstPayoutDate || preview.data?.firstPayoutDate || ''}
                  onChange={(e) => form.setValue('firstPayoutDate', e.target.value, { shouldDirty: true })}
                  helperText={
                    v.firstPayoutDate ? (
                      <>
                        Changed by you.{' '}
                        <MuiLink component="button" type="button" onClick={() => form.setValue('firstPayoutDate', '')}>
                          Use the automatic date
                        </MuiLink>
                      </>
                    ) : (
                      'Filled in automatically: same day, one period later. You can change it.'
                    )
                  }
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>{select('payoutMode', 'Pay returns by', { ...MODE })}</Grid>
            </Section>
          ) : (
            <Section title="Maturity">
              <Grid size={{ xs: 12, sm: 4 }}>{text('tenureMonths', 'Tenure *', 'In months, e.g. 42', { ...numeric, slotProps: { input: { endAdornment: <InputAdornment position="end">months</InputAdornment> }, htmlInput: { inputMode: 'numeric' } } })}</Grid>
              <Grid size={{ xs: 12, sm: 8 }}>
                {text('maturityAmount', 'Maturity amount', 'What the investor gets at the end. Leave blank to calculate from a rate.', rupees)}
              </Grid>
              {v.maturityAmount.trim() === '' && (
                <>
                  <Grid size={{ xs: 6, sm: 4 }}>
                    {text('rate', 'Rate', 'Simple interest', { slotProps: { input: { endAdornment: <InputAdornment position="end">%</InputAdornment> }, htmlInput: { inputMode: 'decimal' } } })}
                  </Grid>
                  <Grid size={{ xs: 6, sm: 4 }}>{select('rateBasis', 'Rate is', { PER_MONTH: 'per month', PER_YEAR: 'per year' })}</Grid>
                </>
              )}
            </Section>
          )}

          {monthly && (
            <Section title="Tenure">
              <Grid size={12}>
                <Controller
                  control={form.control}
                  name="tenureType"
                  render={({ field }) => (
                    <ToggleButtonGroup exclusive size="small" color="primary" value={field.value} onChange={(_, t) => t && field.onChange(t)}>
                      <ToggleButton value="OPEN">Open (until notice)</ToggleButton>
                      <ToggleButton value="FIXED_MONTHS">Fixed months</ToggleButton>
                    </ToggleButtonGroup>
                  )}
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6 }}>
                {v.tenureType === 'OPEN'
                  ? text('noticeDays', 'Notice period', 'Days the investor must give before withdrawing', { ...numeric, slotProps: { input: { endAdornment: <InputAdornment position="end">days</InputAdornment> }, htmlInput: { inputMode: 'numeric' } } })
                  : text('tenureMonths', 'Tenure *', 'Principal is returned at the end', { ...numeric, slotProps: { input: { endAdornment: <InputAdornment position="end">months</InputAdornment> }, htmlInput: { inputMode: 'numeric' } } })}
              </Grid>
            </Section>
          )}

          <Section title="Security cheque">
            <Grid size={12}>
              <Controller
                control={form.control}
                name="securityChequeId"
                render={({ field }) => (
                  <SecurityChequePicker
                    value={field.value}
                    current={investment?.securityCheque}
                    error={errors.securityChequeId?.message}
                    onChange={(id) => {
                      field.onChange(id);
                      form.clearErrors('securityChequeId');
                    }}
                  />
                )}
              />
            </Grid>
          </Section>

          <Section title="Notes">
            <Grid size={12}>{text('remarks', 'Remarks', 'Optional, for the office', { multiline: true, minRows: 2 })}</Grid>
          </Section>

          <Paper sx={{ p: 2, mt: 2, display: 'flex', gap: 1, flexWrap: 'wrap', justifyContent: 'flex-end' }}>
            <Button onClick={() => void save('draft')} disabled={saving !== null}>
              {saving === 'draft' ? <CircularProgress size={18} /> : 'Save as draft'}
            </Button>
            {canActivate ? (
              <Button variant="contained" onClick={() => void save('activate')} disabled={saving !== null}>
                {saving === 'activate' ? <CircularProgress size={18} color="inherit" /> : 'Save and activate'}
              </Button>
            ) : (
              <Button variant="contained" onClick={() => void save('submit')} disabled={saving !== null}>
                {saving === 'submit' ? <CircularProgress size={18} color="inherit" /> : 'Save and send for approval'}
              </Button>
            )}
          </Paper>
          <Typography variant="body2" color="text.secondary" sx={{ mt: 1, textAlign: 'right' }}>
            {canActivate
              ? 'Activating gives the Ref. No. (MOIN / FTIN) and the investment becomes active.'
              : 'An Admin checks and activates it; the Ref. No. is given then.'}
          </Typography>
        </Grid>
        <Grid size={{ xs: 12, md: 5 }}>
          <PreviewCard
            preview={terms ? preview.data : undefined}
            loading={preview.isFetching}
            error={terms ? preview.error : null}
            periodText={frequencyText(v.frequency, Number(v.customEvery), v.customUnit)}
          />
        </Grid>
      </Grid>
    </>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Paper sx={{ p: 2, mb: 2 }}>
      <Typography variant="subtitle1" gutterBottom>
        {title}
      </Typography>
      <Grid container spacing={2}>
        {children}
      </Grid>
    </Paper>
  );
}

/** INVT-05: choose an unused firm cheque; it is issued to the investor and locked when the investment is activated. */
function SecurityChequePicker(props: { value: string; current?: Investment['securityCheque']; error?: string; onChange(id: string): void }) {
  const cheques = useAvailableCheques();
  const options = [
    ...(props.current && !(cheques.data ?? []).some((c) => c.id === props.current?.id)
      ? [{ id: props.current.id, chequeNo: props.current.chequeNo, bankLabel: props.current.bankLabel }]
      : []),
    ...(cheques.data ?? []),
  ];
  const value = options.find((o) => o.id === props.value) ?? null;
  return (
    <Autocomplete
      options={options}
      value={value}
      loading={cheques.isFetching}
      getOptionLabel={(o) => `Cheque ${o.chequeNo} · ${o.bankLabel}`}
      isOptionEqualToValue={(a, b) => a.id === b.id}
      onChange={(_, o) => props.onChange(o?.id ?? '')}
      noOptionsText="No unused cheques. Add a cheque book in the Cheque register."
      renderInput={(p) => (
        <TextField
          {...p}
          id="security-cheque"
          label="Security cheque *"
          error={!!props.error}
          helperText={
            props.error ??
            (cheques.error
              ? 'Cheques could not be loaded.'
              : 'Needed before sending for approval or activating. Locked on activation: monthly = principal, date BLANK; fixed term = maturity amount dated on maturity.')
          }
        />
      )}
    />
  );
}

/** Search investors by name, customer number or mobile. */
function InvestorPicker(props: { value: string; onChange(id: string): void; error?: string }) {
  const [input, setInput] = useState('');
  const [q, setQ] = useState('');
  useEffect(() => {
    const t = setTimeout(() => setQ(input.trim()), 300);
    return () => clearTimeout(t);
  }, [input]);
  const results = useInvestors(q, 0, 20);
  const chosen = useInvestor(props.value);
  const options = results.data?.content ?? [];
  const current = props.value
    ? (options.find((o) => o.id === props.value) ??
      (chosen.data ? { id: chosen.data.id, customerNo: chosen.data.customerNo, nameEn: chosen.data.nameEn, mobile: chosen.data.mobile } : null))
    : null;
  return (
    <Box>
      <Autocomplete
        options={options}
        value={current}
        filterOptions={(x) => x}
        loading={results.isFetching}
        getOptionLabel={(o) => `${o.nameEn} · ${o.customerNo}${o.mobile ? ` · ${o.mobile}` : ''}`}
        isOptionEqualToValue={(a, b) => a.id === b.id}
        onInputChange={(_, text, reason) => reason === 'input' && setInput(text)}
        onChange={(_, o) => props.onChange(o?.id ?? '')}
        noOptionsText={q ? 'No investor found. Check the spelling or add the investor first.' : 'Type a name, customer no. or mobile'}
        renderInput={(p) => (
          <TextField {...p} label="Investor *" error={!!props.error} helperText={props.error ?? 'Search by name, customer number or mobile'} />
        )}
      />
      <Typography variant="body2" sx={{ mt: 0.5 }}>
        New investor? <MuiLink component={Link} to="/investors">Add them in Investors</MuiLink> first.
      </Typography>
    </Box>
  );
}
