import { Button, Dialog, DialogActions, DialogContent, DialogTitle, TextField, Typography } from '@mui/material';
import { useState } from 'react';

import { useNotify } from '../../components/Notifier';
import { errorMessage } from '../../lib/errors';
import { useTaskAction, type Action, type Task } from './api';

const TEXT: Record<Action, { title: string; label?: string; required?: boolean; button: string; done: string }> = {
  start: { title: 'Start', button: 'Start', done: 'Started.' },
  done: { title: 'Mark as done', label: 'What did you do? (optional)', button: 'Done', done: 'Marked as done.' },
  'cant-do': { title: "Can't do", label: 'Why not? *', required: true, button: "Can't do", done: 'Sent back with your reason.' },
  accept: { title: 'Accept the work', button: 'Accept', done: 'Accepted. The to-do is finished.' },
  reopen: { title: 'Send back', label: 'What should be done again? *', required: true, button: 'Send back', done: 'Sent back.' },
};

/** The small window for a status change: a reason when needed, a photo when marking done. */
export function ActionDialog({ task, action, onClose }: { task: Task; action: Action; onClose(): void }) {
  const t = TEXT[action];
  const run = useTaskAction();
  const notify = useNotify();
  const [text, setText] = useState('');
  const [photo, setPhoto] = useState<File | null>(null);
  const [touched, setTouched] = useState(false);
  const missing = t.required && !text.trim();

  const submit = () => {
    setTouched(true);
    if (missing) return;
    run.mutate(
      { id: task.id!, action, text: text.trim() || undefined, photo },
      { onSuccess: () => { notify(t.done); onClose(); }, onError: (e) => notify(errorMessage(e), 'error') },
    );
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="xs">
      <DialogTitle>{t.title}</DialogTitle>
      <DialogContent>
        <Typography sx={{ mb: 2, fontWeight: 600 }}>{task.title}</Typography>
        {t.label && (
          <TextField
            autoFocus
            fullWidth
            multiline
            minRows={2}
            label={t.label}
            value={text}
            onChange={(e) => setText(e.target.value)}
            error={touched && !!missing}
            helperText={touched && missing ? 'Please write the reason' : ' '}
          />
        )}
        {action === 'done' && (
          <Button component="label" variant="outlined" fullWidth>
            {photo ? `Photo: ${photo.name}` : 'Add a photo (optional)'}
            <input hidden type="file" accept="image/jpeg,image/png" onChange={(e) => setPhoto(e.target.files?.[0] ?? null)} />
          </Button>
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={submit} disabled={run.isPending}>
          {t.button}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
