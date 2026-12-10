import { zodResolver } from '@hookform/resolvers/zod';
import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  InputAdornment,
  MenuItem,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';

import { ErrorAlert } from '../../components/ErrorAlert';
import { ROLE_LABELS } from '../../lib/format';
import { formatRupees, paiseToInput, rupeesToPaise } from '../../lib/money';
import { isIndianMobile, manageableRoles } from '../users/schemas';
import { useCreateEmployee, useUpdateEmployee, type Employee } from './api';

const schema = z.object({
  name: z.string().trim().min(1, 'Enter the name').max(120),
  mobile: z.string().trim().refine(isIndianMobile, 'Enter a 10-digit mobile number'),
  email: z.string().trim().min(1, 'Enter the email (login codes are sent here)').email('Enter a valid email'),
  role: z.string(),
  reportsTo: z.string(),
  password: z.string(),
  joiningDate: z.string(),
  salary: z.string().refine((s) => s.trim() === '' || rupeesToPaise(s) !== null, 'Enter the monthly salary in rupees, e.g. 25000'),
  address: z.string().max(1000),
});
type Form = z.infer<typeof schema>;

/** EMP-01: new employee (login + profile) or edit. Admins create only Managers and Employees. */
export function EmployeeDialog(props: {
  employee?: Employee;
  myRole?: string;
  bosses: Employee[];
  onClose(): void;
  onSaved(e: Employee): void;
}) {
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down('sm'));
  const editing = Boolean(props.employee);
  const roles = manageableRoles(props.myRole);
  const create = useCreateEmployee();
  const update = useUpdateEmployee(props.employee?.id ?? '');
  const m = editing ? update : create;
  const e = props.employee;
  const form = useForm<Form>({
    resolver: zodResolver(
      schema.superRefine((v, ctx) => {
        if (!editing && v.password.length < 8) ctx.addIssue({ code: 'custom', path: ['password'], message: 'At least 8 characters' });
      }),
    ),
    defaultValues: {
      name: e?.name ?? '',
      mobile: e?.mobile ?? '',
      email: e?.email ?? '',
      role: e?.role ?? roles.at(-1) ?? 'EMPLOYEE',
      reportsTo: e?.reportsTo ?? '',
      password: '',
      joiningDate: e?.joiningDate ?? '',
      salary: e?.salaryVisible ? paiseToInput(e.salary) : '',
      address: e?.address ?? '',
    },
  });
  const { errors } = form.formState;
  const salaryText = useWatch({ control: form.control, name: 'salary' }) ?? '';
  const salaryPaise = salaryText.trim() ? rupeesToPaise(salaryText) : null;

  const submit = form.handleSubmit(async (v) => {
    const common = {
      name: v.name,
      mobile: v.mobile,
      email: v.email,
      reportsTo: v.reportsTo || undefined,
      joiningDate: v.joiningDate || undefined,
      salary: v.salary.trim() ? (rupeesToPaise(v.salary) ?? undefined) : undefined,
      address: v.address.trim() || undefined,
    };
    const saved = editing
      ? await update.mutateAsync({ ...common, salary: e?.salaryVisible ? common.salary : undefined })
      : await create.mutateAsync({ ...common, role: v.role, password: v.password });
    props.onSaved(saved);
  });

  const text = (name: keyof Form, label: string, hint?: string, extra: object = {}) => (
    <TextField fullWidth label={label} {...form.register(name)} error={!!errors[name]} helperText={errors[name]?.message ?? hint} {...extra} />
  );

  return (
    <Dialog open onClose={props.onClose} fullWidth maxWidth="sm" fullScreen={phone}>
      <form onSubmit={(ev) => void submit(ev).catch(() => {})} noValidate>
        <DialogTitle>{editing ? `Edit ${e?.name}` : 'New employee'}</DialogTitle>
        <DialogContent>
          <ErrorAlert error={m.error} />
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
            {editing ? 'Rights are changed on the Users and rights screen.' : 'This also creates their login. Their rights start with the role defaults.'}
          </Typography>
          <Grid container spacing={2}>
            <Grid size={12}>{text('name', 'Name *')}</Grid>
            <Grid size={{ xs: 12, sm: 6 }}>{text('mobile', 'Mobile *', 'Used to log in', { type: 'tel', slotProps: { htmlInput: { inputMode: 'tel' } } })}</Grid>
            <Grid size={{ xs: 12, sm: 6 }}>{text('email', 'Email *', 'Login codes are sent here', { type: 'email' })}</Grid>
            {!editing && (
              <Grid size={{ xs: 12, sm: 6 }}>
                <Controller
                  control={form.control}
                  name="role"
                  render={({ field }) => (
                    <TextField select fullWidth label="Role" {...field}>
                      {roles.map((r) => (
                        <MenuItem key={r} value={r}>
                          {ROLE_LABELS[r]}
                        </MenuItem>
                      ))}
                    </TextField>
                  )}
                />
              </Grid>
            )}
            <Grid size={{ xs: 12, sm: 6 }}>
              <Controller
                control={form.control}
                name="reportsTo"
                render={({ field }) => (
                  <TextField select fullWidth label="Reports to" {...field}>
                    <MenuItem value="">
                      <em>Owner / nobody</em>
                    </MenuItem>
                    {props.bosses.filter((b) => b.id !== e?.id).map((b) => (
                      <MenuItem key={b.id} value={b.id}>
                        {b.name} ({ROLE_LABELS[b.role ?? ''] ?? b.role})
                      </MenuItem>
                    ))}
                  </TextField>
                )}
              />
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              {text('joiningDate', 'Joining date', undefined, { type: 'date', slotProps: { inputLabel: { shrink: true } } })}
            </Grid>
            {(!editing || e?.salaryVisible) && (
              <Grid size={{ xs: 12, sm: 6 }}>
                {text('salary', 'Monthly salary', salaryPaise ? formatRupees(salaryPaise) + ' per month' : 'In rupees, e.g. 25000', {
                  slotProps: { input: { startAdornment: <InputAdornment position="start">₹</InputAdornment> }, htmlInput: { inputMode: 'decimal' } },
                })}
              </Grid>
            )}
            <Grid size={12}>{text('address', 'Address', undefined, { multiline: true, minRows: 2 })}</Grid>
            {!editing && (
              <Grid size={12}>
                {text('password', 'First password *', 'At least 8 characters. Give it to the employee in person.', { type: 'password', autoComplete: 'new-password' })}
              </Grid>
            )}
          </Grid>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={props.onClose}>Cancel</Button>
          <Button type="submit" variant="contained" disabled={form.formState.isSubmitting}>
            {editing ? 'Save changes' : 'Create employee'}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
