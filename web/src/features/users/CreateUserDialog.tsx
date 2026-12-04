import { zodResolver } from '@hookform/resolvers/zod';
import { Button, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Stack, TextField } from '@mui/material';
import { Controller, useForm } from 'react-hook-form';

import { ErrorAlert } from '../../components/ErrorAlert';
import { ROLE_LABELS } from '../../lib/format';
import { useCreateUser, type Role, type User } from './api';
import { createUserSchema, type CreateUserForm } from './schemas';

export function CreateUserDialog(props: {
  open: boolean;
  roles: Role[];
  users: User[];
  onClose(): void;
  onCreated(user: User): void;
}) {
  const create = useCreateUser();
  const form = useForm<CreateUserForm>({
    resolver: zodResolver(createUserSchema),
    defaultValues: { name: '', mobile: '', email: '', role: props.roles.at(-1) ?? 'EMPLOYEE', reportsTo: '', password: '' },
  });
  const { errors } = form.formState;

  const submit = form.handleSubmit(async (v) => {
    const user = await create.mutateAsync({ ...v, reportsTo: v.reportsTo || undefined });
    form.reset();
    props.onCreated(user);
  });

  const close = () => {
    create.reset();
    props.onClose();
  };

  return (
    <Dialog open={props.open} onClose={close} fullWidth maxWidth="sm">
      <form onSubmit={(e) => void submit(e).catch(() => {})} noValidate>
        <DialogTitle>New user</DialogTitle>
        <DialogContent>
          <ErrorAlert error={create.error} />
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField label="Name" {...form.register('name')} error={!!errors.name} helperText={errors.name?.message} />
            <TextField
              label="Mobile"
              {...form.register('mobile')}
              error={!!errors.mobile}
              helperText={errors.mobile?.message ?? 'Used to log in'}
            />
            <TextField
              label="Email"
              type="email"
              {...form.register('email')}
              error={!!errors.email}
              helperText={errors.email?.message ?? 'Login codes for new devices are sent here'}
            />
            <Controller
              control={form.control}
              name="role"
              render={({ field }) => (
                <TextField select label="Role" {...field} helperText="Rights start with this role's defaults">
                  {props.roles.map((r) => (
                    <MenuItem key={r} value={r}>
                      {ROLE_LABELS[r]}
                    </MenuItem>
                  ))}
                </TextField>
              )}
            />
            <Controller
              control={form.control}
              name="reportsTo"
              render={({ field }) => (
                <TextField select label="Reports to" {...field} value={field.value ?? ''}>
                  <MenuItem value="">
                    <em>Nobody</em>
                  </MenuItem>
                  {props.users
                    .filter((u) => u.active)
                    .map((u) => (
                      <MenuItem key={u.id} value={u.id}>
                        {u.name} ({ROLE_LABELS[u.role ?? ''] ?? u.role})
                      </MenuItem>
                    ))}
                </TextField>
              )}
            />
            <TextField
              label="First password"
              type="password"
              autoComplete="new-password"
              {...form.register('password')}
              error={!!errors.password}
              helperText={errors.password?.message ?? 'At least 8 characters. Give it to the user in person.'}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={close}>Cancel</Button>
          <Button type="submit" variant="contained" disabled={form.formState.isSubmitting}>
            Create
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
