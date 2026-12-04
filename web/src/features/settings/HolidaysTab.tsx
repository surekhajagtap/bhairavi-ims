import DeleteIcon from '@mui/icons-material/Delete';
import { zodResolver } from '@hookform/resolvers/zod';
import {
  Box,
  Button,
  IconButton,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material';
import dayjs from 'dayjs';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { z } from 'zod';

import { ConfirmDialog } from '../../components/ConfirmDialog';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { formatDate } from '../../lib/format';
import { useAddHoliday, useDeleteHoliday, useHolidays, type Holiday } from './api';

const schema = z.object({
  date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/, 'Pick a date'),
  name: z.string().trim().min(1, 'Enter the holiday name').max(120),
});
type Form = z.infer<typeof schema>;

/** LV-03 holiday list; holidays are skipped in absence and TAT counting. */
export function HolidaysTab({ editable }: { editable: boolean }) {
  const thisYear = dayjs().year();
  const [year, setYear] = useState(thisYear);
  const holidays = useHolidays(year);
  const add = useAddHoliday();
  const remove = useDeleteHoliday();
  const notify = useNotify();
  const [deleting, setDeleting] = useState<Holiday | null>(null);
  const form = useForm<Form>({ resolver: zodResolver(schema), defaultValues: { date: '', name: '' } });
  const { errors } = form.formState;

  const submit = form.handleSubmit(async (v) => {
    await add.mutateAsync({ date: v.date, name: v.name.trim() });
    form.reset();
    notify('Holiday added.');
  });

  return (
    <Box>
      <Stack direction="row" spacing={2} sx={{ mb: 2, alignItems: 'center' }}>
        <TextField select label="Year" value={year} onChange={(e) => setYear(Number(e.target.value))} sx={{ width: 120 }} fullWidth={false}>
          {[thisYear - 1, thisYear, thisYear + 1, thisYear + 2].map((y) => (
            <MenuItem key={y} value={y}>
              {y}
            </MenuItem>
          ))}
        </TextField>
      </Stack>
      {editable && (
        <form onSubmit={(e) => void submit(e).catch(() => {})} noValidate>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ mb: 2, alignItems: 'flex-start' }}>
            <TextField
              label="Date"
              type="date"
              slotProps={{ inputLabel: { shrink: true } }}
              {...form.register('date')}
              error={!!errors.date}
              helperText={errors.date?.message}
              sx={{ maxWidth: { sm: 200 } }}
            />
            <TextField label="Holiday" {...form.register('name')} error={!!errors.name} helperText={errors.name?.message} />
            <Button type="submit" variant="contained" disabled={form.formState.isSubmitting} sx={{ flexShrink: 0 }}>
              Add holiday
            </Button>
          </Stack>
        </form>
      )}
      <ErrorAlert error={add.error ?? remove.error ?? holidays.error} />
      <Table size="small" aria-label="Holidays">
        <TableHead>
          <TableRow>
            <TableCell sx={{ width: 140 }}>Date</TableCell>
            <TableCell sx={{ width: 120 }}>Day</TableCell>
            <TableCell>Holiday</TableCell>
            {editable && <TableCell sx={{ width: 60 }} />}
          </TableRow>
        </TableHead>
        <TableBody>
          {(holidays.data ?? []).map((h) => (
            <TableRow key={h.id}>
              <TableCell>{formatDate(h.date)}</TableCell>
              <TableCell>{dayjs(h.date).format('dddd')}</TableCell>
              <TableCell>{h.name}</TableCell>
              {editable && (
                <TableCell>
                  <Tooltip title="Remove">
                    <IconButton size="small" aria-label={`Remove ${h.name}`} onClick={() => setDeleting(h)}>
                      <DeleteIcon fontSize="small" />
                    </IconButton>
                  </Tooltip>
                </TableCell>
              )}
            </TableRow>
          ))}
          {holidays.data?.length === 0 && (
            <TableRow>
              <TableCell colSpan={4}>
                <Typography variant="body2" color="text.secondary">
                  No holidays for {year} yet.
                </Typography>
              </TableCell>
            </TableRow>
          )}
        </TableBody>
      </Table>
      <ConfirmDialog
        open={Boolean(deleting)}
        title="Remove holiday?"
        message={deleting ? `${deleting.name} on ${formatDate(deleting.date)} will become a working day.` : ''}
        confirmLabel="Remove"
        danger
        busy={remove.isPending}
        onClose={() => setDeleting(null)}
        onConfirm={() => {
          if (!deleting?.id) return;
          void remove
            .mutateAsync(deleting.id)
            .then(() => notify('Holiday removed.'))
            .catch(() => {})
            .finally(() => setDeleting(null));
        }}
      />
    </Box>
  );
}
