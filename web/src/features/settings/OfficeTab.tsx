import MyLocationIcon from '@mui/icons-material/MyLocation';
import { zodResolver } from '@hookform/resolvers/zod';
import {
  Alert,
  Box,
  Button,
  Checkbox,
  CircularProgress,
  FormControlLabel,
  FormGroup,
  FormHelperText,
  Grid,
  TextField,
  Typography,
} from '@mui/material';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';

import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { hhmm } from '../../lib/format';
import { useOffice, useSaveOffice, type OfficeSettings } from './api';
import { DAYS, officeSchema, type OfficeForm } from './officeSchema';

const text = (v: number | undefined | null) => (v === undefined || v === null ? '' : String(v));

const toForm = (o: OfficeSettings): OfficeForm => ({
  officeLat: text(o.officeLat),
  officeLng: text(o.officeLng),
  radiusM: text(o.radiusM),
  officeStart: hhmm(o.officeStart),
  officeEnd: hhmm(o.officeEnd),
  graceMin: text(o.graceMin),
  weeklyOff: o.weeklyOff ?? [],
  alertLeadDays: text(o.alertLeadDays),
  morningAlertTime: hhmm(o.morningAlertTime),
});

/** Office location, hours and alert timing used by attendance (ATT-01), TAT and payout reminders. */
export function OfficeTab({ editable }: { editable: boolean }) {
  const office = useOffice();
  if (office.isPending) return <CircularProgress />;
  if (office.error) return <ErrorAlert error={office.error} />;
  return <OfficeFormView initial={office.data} editable={editable} />;
}

function OfficeFormView({ initial, editable }: { initial: OfficeSettings; editable: boolean }) {
  const save = useSaveOffice();
  const notify = useNotify();
  const [locating, setLocating] = useState<string | null>(null);
  const form = useForm<OfficeForm>({ resolver: zodResolver(officeSchema), defaultValues: toForm(initial) });
  const { errors } = form.formState;

  const submit = form.handleSubmit(async (v) => {
    const saved = await save.mutateAsync({
      officeLat: Number(v.officeLat),
      officeLng: Number(v.officeLng),
      radiusM: Number(v.radiusM),
      officeStart: v.officeStart,
      officeEnd: v.officeEnd,
      graceMin: Number(v.graceMin),
      weeklyOff: v.weeklyOff,
      alertLeadDays: Number(v.alertLeadDays),
      morningAlertTime: v.morningAlertTime,
    });
    form.reset(toForm(saved));
    notify('Office settings saved.');
  });

  const useHere = () => {
    if (!navigator.geolocation) {
      setLocating('This browser cannot read the location.');
      return;
    }
    setLocating('Reading location…');
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        form.setValue('officeLat', pos.coords.latitude.toFixed(6), { shouldDirty: true, shouldValidate: true });
        form.setValue('officeLng', pos.coords.longitude.toFixed(6), { shouldDirty: true, shouldValidate: true });
        setLocating(`Location set (accuracy about ${Math.round(pos.coords.accuracy)} m).`);
      },
      () => setLocating('Could not read the location. Allow location access or type it in.'),
      { enableHighAccuracy: true, timeout: 15000 },
    );
  };

  const field = (name: keyof OfficeForm, label: string, props: Record<string, unknown> = {}) => (
    <TextField
      label={label}
      disabled={!editable}
      {...form.register(name)}
      error={!!errors[name]}
      helperText={errors[name]?.message as string | undefined}
      {...props}
    />
  );

  return (
    <form onSubmit={(e) => void submit(e).catch(() => {})} noValidate>
      {!initial.configured && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          Office location and hours are not set yet. Staff cannot check in on the app until they are.
        </Alert>
      )}
      <ErrorAlert error={save.error} />
      <Typography variant="subtitle1" gutterBottom>
        Office location
      </Typography>
      <Grid container spacing={2} sx={{ mb: 3 }}>
        <Grid size={{ xs: 12, sm: 4 }}>{field('officeLat', 'Latitude')}</Grid>
        <Grid size={{ xs: 12, sm: 4 }}>{field('officeLng', 'Longitude')}</Grid>
        <Grid size={{ xs: 12, sm: 4 }}>{field('radiusM', 'Check-in radius (metres)')}</Grid>
        {editable && (
          <Grid size={12}>
            <Button size="small" startIcon={<MyLocationIcon />} onClick={useHere}>
              Use this computer&apos;s location
            </Button>
            {locating && <FormHelperText>{locating}</FormHelperText>}
          </Grid>
        )}
      </Grid>
      <Typography variant="subtitle1" gutterBottom>
        Office hours (IST)
      </Typography>
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, sm: 4 }}>{field('officeStart', 'Start', { type: 'time', slotProps: { inputLabel: { shrink: true } } })}</Grid>
        <Grid size={{ xs: 12, sm: 4 }}>{field('officeEnd', 'End', { type: 'time', slotProps: { inputLabel: { shrink: true } } })}</Grid>
        <Grid size={{ xs: 12, sm: 4 }}>{field('graceMin', 'Late grace (minutes)')}</Grid>
      </Grid>
      <Controller
        control={form.control}
        name="weeklyOff"
        render={({ field: f }) => (
          <Box sx={{ mb: 3 }}>
            <Typography variant="body2">Weekly off</Typography>
            <FormGroup row>
              {DAYS.map((d) => (
                <FormControlLabel
                  key={d.value}
                  label={d.label}
                  control={
                    <Checkbox
                      size="small"
                      disabled={!editable}
                      checked={f.value.includes(d.value)}
                      onChange={(e) =>
                        f.onChange(e.target.checked ? [...f.value, d.value] : f.value.filter((x) => x !== d.value))
                      }
                    />
                  }
                />
              ))}
            </FormGroup>
            {errors.weeklyOff && <FormHelperText error>{errors.weeklyOff.message}</FormHelperText>}
          </Box>
        )}
      />
      <Typography variant="subtitle1" gutterBottom>
        Alerts
      </Typography>
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, sm: 4 }}>{field('alertLeadDays', 'Alert lead time (days before due)')}</Grid>
        <Grid size={{ xs: 12, sm: 4 }}>
          {field('morningAlertTime', 'Morning alert time', { type: 'time', slotProps: { inputLabel: { shrink: true } } })}
        </Grid>
      </Grid>
      {editable && (
        <Box sx={{ mt: 3 }}>
          <Button type="submit" variant="contained" disabled={!form.formState.isDirty || form.formState.isSubmitting}>
            Save office settings
          </Button>
        </Box>
      )}
    </form>
  );
}
