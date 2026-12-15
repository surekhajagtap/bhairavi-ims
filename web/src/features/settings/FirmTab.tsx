import { zodResolver } from '@hookform/resolvers/zod';
import { Box, Button, CircularProgress, Grid, Stack, TextField } from '@mui/material';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';

import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { useFirm, useSaveFirm, type FirmProfile } from './api';
import { ImageField } from './ImageField';

const schema = z.object({
  name: z.string().trim().min(1, 'Enter the firm name').max(200),
  address: z.string().max(1000),
  phone: z.string().max(40),
  registrationNo: z.string().max(60),
  proprietorName: z.string().max(120),
  proprietorNameMr: z.string().max(120),
  proprietorMobile: z.string().max(15),
  logoFileId: z.string().optional(),
  stampFileId: z.string().optional(),
  signatureFileId: z.string().optional(),
});
type Form = z.infer<typeof schema>;

const toForm = (f: FirmProfile): Form => ({
  name: f.name ?? '',
  address: f.address ?? '',
  phone: f.phone ?? '',
  registrationNo: f.registrationNo ?? '',
  proprietorName: f.proprietorName ?? '',
  proprietorNameMr: f.proprietorNameMr ?? '',
  proprietorMobile: f.proprietorMobile ?? '',
  logoFileId: f.logoFileId,
  stampFileId: f.stampFileId,
  signatureFileId: f.signatureFileId,
});

/** Firm profile used on investment notes and invoices (name, address, proprietor, logo, stamp, signature). */
export function FirmTab({ editable }: { editable: boolean }) {
  const firm = useFirm();
  if (firm.isPending) return <CircularProgress />;
  if (firm.error) return <ErrorAlert error={firm.error} />;
  return <FirmForm initial={firm.data} editable={editable} />;
}

function FirmForm({ initial, editable }: { initial: FirmProfile; editable: boolean }) {
  const save = useSaveFirm();
  const notify = useNotify();
  const form = useForm<Form>({ resolver: zodResolver(schema), defaultValues: toForm(initial) });
  const { errors } = form.formState;

  const submit = form.handleSubmit(async (v) => {
    const blankToUndefined = (s: string) => (s.trim() ? s.trim() : undefined);
    const saved = await save.mutateAsync({
      ...v,
      address: blankToUndefined(v.address),
      phone: blankToUndefined(v.phone),
      registrationNo: blankToUndefined(v.registrationNo),
      proprietorName: blankToUndefined(v.proprietorName),
      proprietorNameMr: blankToUndefined(v.proprietorNameMr),
      proprietorMobile: blankToUndefined(v.proprietorMobile),
    });
    form.reset(toForm(saved));
    notify('Firm details saved.');
  });

  const image = (name: 'logoFileId' | 'stampFileId' | 'signatureFileId', label: string) => (
    <Controller
      control={form.control}
      name={name}
      render={({ field }) => (
        <ImageField
          label={label}
          fileId={field.value}
          disabled={!editable}
          onChange={(id) => field.onChange(id)}
        />
      )}
    />
  );

  return (
    <form onSubmit={(e) => void submit(e).catch(() => {})} noValidate>
      <ErrorAlert error={save.error} />
      <Grid container spacing={3}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Stack spacing={2}>
            <TextField label="Firm name" disabled={!editable} {...form.register('name')} error={!!errors.name} helperText={errors.name?.message} />
            <TextField label="Address" multiline minRows={3} disabled={!editable} {...form.register('address')} />
            <TextField label="Phone" disabled={!editable} {...form.register('phone')} />
            <TextField label="Registration no." disabled={!editable} {...form.register('registrationNo')} />
            <TextField label="Proprietor name (on the note)" placeholder="Daulat Shewale" disabled={!editable} {...form.register('proprietorName')} />
            <TextField label="Proprietor name in Marathi (signature line)" placeholder="दौलत अरुण शेवाळे" disabled={!editable} {...form.register('proprietorNameMr')} />
            <TextField label="Proprietor mobile (on the note)" disabled={!editable} {...form.register('proprietorMobile')} />
          </Stack>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Stack spacing={2}>
            {image('logoFileId', 'Logo')}
            {image('stampFileId', 'Stamp')}
            {image('signatureFileId', 'Signature')}
          </Stack>
        </Grid>
      </Grid>
      {editable && (
        <Box sx={{ mt: 2 }}>
          <Button type="submit" variant="contained" disabled={!form.formState.isDirty || form.formState.isSubmitting}>
            Save firm details
          </Button>
        </Box>
      )}
    </form>
  );
}
