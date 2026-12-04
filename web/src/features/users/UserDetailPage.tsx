import ArrowBackIcon from '@mui/icons-material/ArrowBack';
import { zodResolver } from '@hookform/resolvers/zod';
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Grid,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { Link, useParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ConfirmDialog } from '../../components/ConfirmDialog';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { formatDateTime, ROLE_LABELS } from '../../lib/format';
import { useDeactivateUser, useSetPermissions, useUpdateUser, useUser, useUsers, type GridRow, type User } from './api';
import { PermissionGrid } from './PermissionGrid';
import { sameSelection, selectionFromRows, toRequest, type Selection } from './rights';
import { manageableRoles, profileSchema, type ProfileForm } from './schemas';

export function UserDetailPage() {
  const { id = '' } = useParams();
  const detail = useUser(id);

  if (detail.isPending) return <CircularProgress />;
  if (detail.error || !detail.data.user) return <ErrorAlert error={detail.error ?? new Error('User not found')} />;
  // Keyed by id so the forms start fresh when moving between users.
  return <UserDetail key={id} user={detail.data.user} rights={detail.data.permissions ?? []} />;
}

function UserDetail({ user, rights }: { user: User; rights: GridRow[] }) {
  const { me, can } = useAuth();
  const manageable = Boolean(user.active && user.id !== me?.id && manageableRoles(me?.role).includes(user.role as never));

  return (
    <>
      <Button component={Link} to="/users" startIcon={<ArrowBackIcon />} sx={{ mb: 1 }}>
        Users
      </Button>
      <PageHeader
        title={user.name ?? ''}
        subtitle={`${ROLE_LABELS[user.role ?? ''] ?? user.role} · created ${formatDateTime(user.createdAt)} · last login ${
          formatDateTime(user.lastLoginAt) || 'never'
        }`}
        actions={<Chip label={user.active ? 'Active' : 'Inactive'} color={user.active ? 'success' : 'default'} />}
      />
      {user.id === me?.id && (
        <Alert severity="info" sx={{ mb: 2 }}>
          This is your own login. Another manager or the owner changes your details and rights.
        </Alert>
      )}
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 4 }}>
          <ProfileCard user={user} editable={manageable && can('USER:EDIT')} />
          {manageable && can('USER:DEACTIVATE') && <DeactivateCard user={user} />}
        </Grid>
        <Grid size={{ xs: 12, md: 8 }}>
          <RightsCard user={user} rows={rights} editable={manageable && can('USER:PERMISSIONS')} />
        </Grid>
      </Grid>
    </>
  );
}

function ProfileCard({ user, editable }: { user: User; editable: boolean }) {
  const notify = useNotify();
  const users = useUsers();
  const update = useUpdateUser(user.id!);
  const form = useForm<ProfileForm>({
    resolver: zodResolver(profileSchema),
    defaultValues: { name: user.name ?? '', mobile: user.mobile ?? '', email: user.email ?? '', reportsTo: user.reportsTo ?? '' },
  });
  const { errors } = form.formState;

  const submit = form.handleSubmit(async (v) => {
    const saved = await update.mutateAsync({ ...v, reportsTo: v.reportsTo || undefined });
    form.reset({ name: saved.name ?? '', mobile: saved.mobile ?? '', email: saved.email ?? '', reportsTo: saved.reportsTo ?? '' });
    notify('Details saved.');
  });

  return (
    <Paper sx={{ p: 2, mb: 2 }}>
      <Typography variant="subtitle1" gutterBottom>
        Details
      </Typography>
      <ErrorAlert error={update.error} />
      <form onSubmit={(e) => void submit(e).catch(() => {})} noValidate>
        <Stack spacing={2}>
          <TextField label="Name" disabled={!editable} {...form.register('name')} error={!!errors.name} helperText={errors.name?.message} />
          <TextField label="Mobile" disabled={!editable} {...form.register('mobile')} error={!!errors.mobile} helperText={errors.mobile?.message} />
          <TextField label="Email" disabled={!editable} {...form.register('email')} error={!!errors.email} helperText={errors.email?.message} />
          <Controller
            control={form.control}
            name="reportsTo"
            render={({ field }) => (
              <TextField select label="Reports to" disabled={!editable} {...field} value={field.value ?? ''}>
                <MenuItem value="">
                  <em>Nobody</em>
                </MenuItem>
                {(users.data ?? [])
                  .filter((u) => u.id !== user.id && (u.active || u.id === user.reportsTo))
                  .map((u) => (
                    <MenuItem key={u.id} value={u.id}>
                      {u.name}
                    </MenuItem>
                  ))}
              </TextField>
            )}
          />
          {editable && (
            <Box>
              <Button type="submit" variant="contained" disabled={!form.formState.isDirty || form.formState.isSubmitting}>
                Save details
              </Button>
            </Box>
          )}
        </Stack>
      </form>
    </Paper>
  );
}

function RightsCard({ user, rows, editable }: { user: User; rows: GridRow[]; editable: boolean }) {
  const notify = useNotify();
  const save = useSetPermissions(user.id!);
  const saved = selectionFromRows(rows);
  const [selection, setSelection] = useState<Selection>(saved);
  const dirty = !sameSelection(selection, saved);

  const submit = async () => {
    const result = await save.mutateAsync(toRequest(rows, selection));
    setSelection(selectionFromRows(result.permissions ?? []));
    notify('Rights saved. They apply from the user’s next page load or within 15 minutes.');
  };

  return (
    <Paper sx={{ p: 2 }}>
      <Box sx={{ display: 'flex', alignItems: 'center', mb: 1 }}>
        <Typography variant="subtitle1" sx={{ flex: 1 }}>
          Rights
        </Typography>
        {editable && (
          <Stack direction="row" spacing={1}>
            <Button disabled={!dirty} onClick={() => setSelection(saved)}>
              Undo changes
            </Button>
            <Button variant="contained" disabled={!dirty || save.isPending} onClick={() => void submit().catch(() => {})}>
              Save rights
            </Button>
          </Stack>
        )}
      </Box>
      {user.role === 'SUPER_ADMIN' && (
        <Alert severity="info" sx={{ mb: 1 }}>
          The owner always has every right.
        </Alert>
      )}
      <ErrorAlert error={save.error} />
      <PermissionGrid rows={rows} value={selection} onChange={setSelection} readOnly={!editable} />
    </Paper>
  );
}

function DeactivateCard({ user }: { user: User }) {
  const notify = useNotify();
  const deactivate = useDeactivateUser(user.id!);
  const [confirming, setConfirming] = useState(false);
  return (
    <Paper sx={{ p: 2 }}>
      <Typography variant="subtitle1" gutterBottom>
        Deactivate
      </Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        The user is logged out everywhere and cannot log in again. Their records stay.
      </Typography>
      <ErrorAlert error={deactivate.error} />
      <Button color="error" variant="outlined" onClick={() => setConfirming(true)}>
        Deactivate {user.name}
      </Button>
      <ConfirmDialog
        open={confirming}
        title={`Deactivate ${user.name}?`}
        message="They will be logged out on all devices now. This cannot be undone from the app yet."
        confirmLabel="Deactivate"
        danger
        busy={deactivate.isPending}
        onClose={() => setConfirming(false)}
        onConfirm={() =>
          void deactivate
            .mutateAsync()
            .then(() => {
              setConfirming(false);
              notify(`${user.name} deactivated.`);
            })
            .catch(() => setConfirming(false))
        }
      />
    </Paper>
  );
}
