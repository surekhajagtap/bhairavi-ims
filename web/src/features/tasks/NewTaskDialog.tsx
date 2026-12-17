import {
  Autocomplete,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  MenuItem,
  Stack,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material';
import dayjs from 'dayjs';
import { useState } from 'react';

import { useAuth } from '../../app/auth';
import { useNotify } from '../../components/Notifier';
import { errorMessage } from '../../lib/errors';
import { IST } from '../../lib/format';
import { hoursText, PRIORITY_LABEL, useCreateTask, usePeople, useTaskTypes, type Person } from './api';

/** "20.0050, 73.7600" → [20.005, 73.76] (a position copied from Google Maps). */
export function parsePosition(text: string): [number, number] | null {
  const m = /^\s*(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)\s*$/.exec(text);
  if (!m) return null;
  const lat = Number(m[1]);
  const lng = Number(m[2]);
  return Math.abs(lat) <= 90 && Math.abs(lng) <= 180 ? [lat, lng] : null;
}

/** TASK-01: give a to-do to yourself or others, with a usual time (hours of office time) or a finish time. */
export function NewTaskDialog({ onClose }: { onClose(): void }) {
  const { me } = useAuth();
  const people = usePeople();
  const types = useTaskTypes();
  const create = useCreateTask();
  const notify = useNotify();
  const self = { id: me?.id ?? '', name: `${me?.name ?? 'Me'} (me)` };
  const [title, setTitle] = useState('');
  const [who, setWho] = useState<Person[]>([self]);
  const [typeId, setTypeId] = useState('');
  const [timeBy, setTimeBy] = useState<'hours' | 'time'>('hours');
  const [hours, setHours] = useState('');
  const [finishBy, setFinishBy] = useState('');
  const [priority, setPriority] = useState<'LOW' | 'NORMAL' | 'HIGH'>('NORMAL');
  const [details, setDetails] = useState('');
  const [checklist, setChecklist] = useState('');
  const [outside, setOutside] = useState(false);
  const [place, setPlace] = useState('');
  const [position, setPosition] = useState('');
  const [touched, setTouched] = useState(false);

  const options: Person[] = (people.data ?? []).map((p) => (p.id === me?.id ? self : p));
  const chooseType = (id: string) => {
    setTypeId(id);
    const t = types.data?.find((x) => x.id === id);
    if (t) setHours(String(t.defaultTatMin! / 60));
  };
  const errors = {
    title: !title.trim() ? 'Write what needs to be done' : '',
    who: who.length === 0 ? 'Choose at least one person' : '',
    position: outside && position.trim() && !parsePosition(position) ? 'Paste two numbers like 20.0050, 73.7600' : '',
    time:
      timeBy === 'hours'
        ? !(Number(hours) > 0)
          ? 'Write how many hours it may take'
          : ''
        : !finishBy || !dayjs.tz(finishBy, IST).isAfter(dayjs())
          ? 'Choose a finish time later than now'
          : '',
  };
  const invalid = Object.values(errors).some(Boolean);

  const save = () => {
    setTouched(true);
    if (invalid) return;
    create.mutate(
      {
        title: title.trim(),
        details: details.trim() || undefined,
        typeId: typeId || undefined,
        assigneeIds: who.map((p) => p.id!),
        priority,
        tatHours: timeBy === 'hours' ? Number(hours) : undefined,
        dueAt: timeBy === 'time' ? dayjs.tz(finishBy, IST).toISOString() : undefined,
        outsideOffice: outside,
        placeText: outside ? place.trim() || undefined : undefined,
        placeLat: outside ? parsePosition(position)?.[0] : undefined,
        placeLng: outside ? parsePosition(position)?.[1] : undefined,
        checklist: checklist.split('\n').map((l) => l.trim()).filter(Boolean),
      },
      {
        onSuccess: (made) => {
          notify(made.length > 1 ? `To-do given to ${made.length} people.` : 'To-do saved.');
          onClose();
        },
        onError: (e) => notify(errorMessage(e), 'error'),
      },
    );
  };
  const show = (k: keyof typeof errors) => (touched && errors[k] ? errors[k] : undefined);

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>New to-do</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          <TextField label="What needs to be done? *" value={title} onChange={(e) => setTitle(e.target.value)} error={!!show('title')} helperText={show('title')} autoFocus />
          <Autocomplete
            multiple
            options={options}
            value={who}
            onChange={(_, v) => setWho(v)}
            getOptionLabel={(p) => p.name ?? ''}
            isOptionEqualToValue={(a, b) => a.id === b.id}
            renderInput={(params) => <TextField {...params} label="Who will do it? *" error={!!show('who')} helperText={show('who') ?? 'Each person gets their own copy.'} />}
          />
          <TextField select label="Type" value={typeId} onChange={(e) => chooseType(e.target.value)} helperText="Choosing a type fills in its usual time.">
            <MenuItem value="">—</MenuItem>
            {(types.data ?? []).filter((t) => t.active).map((t) => (
              <MenuItem key={t.id} value={t.id}>
                {t.name} ({hoursText(t.defaultTatMin)})
              </MenuItem>
            ))}
          </TextField>
          <div>
            <Typography variant="body2" gutterBottom>
              How much time?
            </Typography>
            <ToggleButtonGroup exclusive size="small" value={timeBy} onChange={(_, v) => v && setTimeBy(v)}>
              <ToggleButton value="hours">Hours of office time</ToggleButton>
              <ToggleButton value="time">Finish by a date and time</ToggleButton>
            </ToggleButtonGroup>
          </div>
          {timeBy === 'hours' ? (
            <TextField
              label="Hours *"
              type="number"
              value={hours}
              onChange={(e) => setHours(e.target.value)}
              slotProps={{ htmlInput: { min: 0.5, step: 0.5 } }}
              error={!!show('time')}
              helperText={show('time') ?? 'Counted only in office hours, without holidays and the weekly off.'}
            />
          ) : (
            <TextField
              label="Finish by *"
              type="datetime-local"
              value={finishBy}
              onChange={(e) => setFinishBy(e.target.value)}
              slotProps={{ inputLabel: { shrink: true } }}
              error={!!show('time')}
              helperText={show('time')}
            />
          )}
          <TextField select label="How urgent?" value={priority} onChange={(e) => setPriority(e.target.value as typeof priority)}>
            {(['LOW', 'NORMAL', 'HIGH'] as const).map((p) => (
              <MenuItem key={p} value={p}>
                {PRIORITY_LABEL[p]}
              </MenuItem>
            ))}
          </TextField>
          <TextField label="More details" multiline minRows={2} value={details} onChange={(e) => setDetails(e.target.value)} />
          <TextField label="Checklist (one step per line)" multiline minRows={2} value={checklist} onChange={(e) => setChecklist(e.target.value)} />
          <FormControlLabel control={<Checkbox checked={outside} onChange={(e) => setOutside(e.target.checked)} />} label="Work outside the office" />
          {outside && (
            <>
              <TextField label="Where? (place)" placeholder="Nashik, Bank of Maharashtra, College Road" value={place} onChange={(e) => setPlace(e.target.value)} />
              <TextField
                label="Map position (optional)"
                placeholder="20.0050, 73.7600"
                value={position}
                onChange={(e) => setPosition(e.target.value)}
                error={!!show('position')}
                helperText={show('position') ?? 'In Google Maps, press and hold on the place and copy the two numbers. Then the app shows how far the person was from it.'}
              />
            </>
          )}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={save} disabled={create.isPending}>
          Save
        </Button>
      </DialogActions>
    </Dialog>
  );
}
