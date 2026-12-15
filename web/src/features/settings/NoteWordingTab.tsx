import { Alert, Box, Button, CircularProgress, Stack, TextField, Typography } from '@mui/material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';

import { api, unwrap, type Schemas } from '../../api/client';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { errorMessage } from '../../lib/errors';

type Template = Schemas['Template'];

const TITLES: Record<string, string> = {
  TAGLINE: 'Line under the firm name',
  INVEST_LINE: 'Point 1 – amount invested',
  MONTHLY_RETURN: 'Monthly return – the return amount',
  MONTHLY_PERIOD_OPEN: 'Monthly return – no fixed end (notice)',
  MONTHLY_PERIOD_FIXED: 'Monthly return – fixed months',
  MONTHLY_PAYMENT: 'Monthly return – when and how it is paid',
  FIXED_PERIOD: 'Fixed term – period',
  FIXED_RETURN: 'Fixed term – amount on maturity',
  SIGN_TAKER: 'Signature – investor side',
  SIGN_GIVER: 'Signature – firm side',
  FOOTER: 'Bottom line of the page',
};
const ORDER = Object.keys(TITLES);

/** INVT-06: the Super Admin edits the note wording. Words in {{double braces}} are filled in by the app. */
export function NoteWordingTab({ editable }: { editable: boolean }) {
  const list = useQuery({ queryKey: ['note-templates'], queryFn: () => unwrap(api.GET('/api/v1/note-templates')) });
  if (list.isPending) return <CircularProgress />;
  if (list.error) return <ErrorAlert error={list.error} />;
  const rows = [...(list.data ?? [])].sort((a, b) => ORDER.indexOf(a.key!) - ORDER.indexOf(b.key!));
  return (
    <Stack spacing={3}>
      <Alert severity="info">
        This is the wording printed on every investment note. Keep the words in {'{{double braces}}'} as they are – the app fills
        them in (name, amount, dates). Changes show on the next note you print.
      </Alert>
      {rows.map((t) => (
        <Wording key={`${t.key}-${t.language}`} template={t} editable={editable} />
      ))}
    </Stack>
  );
}

function Wording({ template, editable }: { template: Template; editable: boolean }) {
  const qc = useQueryClient();
  const notify = useNotify();
  const [body, setBody] = useState(template.body ?? '');
  const save = useMutation({
    mutationFn: () =>
      unwrap(api.PUT('/api/v1/note-templates/{key}/{language}', { params: { path: { key: template.key!, language: template.language! } }, body: { body } })),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['note-templates'] });
      notify('Wording saved.');
    },
    onError: (e) => notify(errorMessage(e), 'error'),
  });
  return (
    <Box>
      <Typography variant="subtitle2">{TITLES[template.key!] ?? template.key}</Typography>
      {template.hint && (
        <Typography variant="caption" color="text.secondary">
          {template.hint}
        </Typography>
      )}
      <TextField
        fullWidth
        multiline
        minRows={2}
        value={body}
        disabled={!editable}
        onChange={(e) => setBody(e.target.value)}
        slotProps={{ htmlInput: { lang: template.language } }}
        sx={{ mt: 0.5 }}
      />
      {editable && (
        <Button size="small" sx={{ mt: 0.5 }} disabled={!body.trim() || body === template.body || save.isPending} onClick={() => save.mutate()}>
          Save
        </Button>
      )}
    </Box>
  );
}
