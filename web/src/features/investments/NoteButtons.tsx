import DownloadIcon from '@mui/icons-material/Download';
import PrintIcon from '@mui/icons-material/Print';
import ShareIcon from '@mui/icons-material/Share';
import { Button, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Stack, TextField, ToggleButton, ToggleButtonGroup, Typography } from '@mui/material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';

import { api, fetchFile, unwrap } from '../../api/client';
import { useAuth } from '../../app/auth';
import { useNotify } from '../../components/Notifier';
import { errorMessage } from '../../lib/errors';
import { formatDateTime } from '../../lib/format';

type Digits = 'ENGLISH' | 'MARATHI';

/**
 * INVT-06, 07: the investment note (also the receipt) – print, download, or share (WhatsApp etc. through the phone's
 * share sheet). Staff choose English or Marathi digits for the Marathi text.
 */
export function NoteButtons({ investmentId, refNo }: { investmentId: string; refNo?: string }) {
  const notify = useNotify();
  const { can } = useAuth();
  const qc = useQueryClient();
  const saved = useQuery({
    queryKey: ['investment-notes', investmentId],
    queryFn: () => unwrap(api.GET('/api/v1/investments/{id}/notes', { params: { path: { id: investmentId } } })),
  });
  const [remaking, setRemaking] = useState(false);
  const [reason, setReason] = useState('');
  const [touched, setTouched] = useState(false);
  const remake = useMutation({
    mutationFn: () => unwrap(api.POST('/api/v1/investments/{id}/notes/remake', { params: { path: { id: investmentId } }, body: { reason: reason.trim() } })),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['investment-notes', investmentId] });
      notify('A corrected note was made. The old copy is kept.');
      setRemaking(false);
      setReason('');
    },
    onError: (e) => notify(errorMessage(e), 'error'),
  });
  const [digits, setDigits] = useState<Digits>('ENGLISH');
  const [busy, setBusy] = useState<string | null>(null);
  const fallback = `Note-${(refNo ?? 'investment').replace('/', '-')}.pdf`;
  const path = (download = false) => `/api/v1/investments/${investmentId}/note.pdf?digits=${digits}${download ? '&download=true' : ''}`;

  const run = async (what: string, job: () => Promise<void>) => {
    setBusy(what);
    try {
      await job();
    } catch (e) {
      notify(errorMessage(e), 'error');
    } finally {
      setBusy(null);
    }
  };

  const print = () =>
    run('print', async () => {
      const { blob } = await fetchFile(path(), fallback);
      const url = URL.createObjectURL(blob);
      const frame = document.createElement('iframe');
      frame.style.position = 'fixed';
      frame.style.width = '0';
      frame.style.height = '0';
      frame.style.border = '0';
      frame.src = url;
      frame.onload = () => {
        frame.contentWindow?.focus();
        frame.contentWindow?.print();
      };
      document.body.appendChild(frame);
      setTimeout(() => {
        frame.remove();
        URL.revokeObjectURL(url);
      }, 60_000);
    });

  const download = () =>
    run('download', async () => {
      const { blob, name } = await fetchFile(path(true), fallback);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = name;
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 10_000);
      notify('Note downloaded.');
    });

  const share = () =>
    run('share', async () => {
      const { blob, name } = await fetchFile(path(true), fallback);
      const file = new File([blob], name, { type: 'application/pdf' });
      if (navigator.canShare?.({ files: [file] })) {
        await navigator.share({ files: [file], title: name }).catch(() => undefined);
      } else {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = name;
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 10_000);
        notify('Sharing works on phones. The note was downloaded so you can send it on WhatsApp.', 'info');
      }
    });

  return (
    <Paper sx={{ p: 2, mb: 2 }} aria-label="Investment note">
      <Typography variant="subtitle1">Investment note (receipt)</Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        Print it for signing, or send the PDF to the investor.
      </Typography>
      <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', rowGap: 1, alignItems: 'center' }}>
        <Button variant="contained" startIcon={<PrintIcon />} disabled={!!busy} onClick={() => void print()}>
          {busy === 'print' ? 'Preparing…' : 'Print'}
        </Button>
        <Button variant="outlined" startIcon={<DownloadIcon />} disabled={!!busy} onClick={() => void download()}>
          {busy === 'download' ? 'Preparing…' : 'Download PDF'}
        </Button>
        <Button variant="outlined" startIcon={<ShareIcon />} disabled={!!busy} onClick={() => void share()}>
          {busy === 'share' ? 'Preparing…' : 'Share'}
        </Button>
        <ToggleButtonGroup exclusive size="small" value={digits} onChange={(_, v: Digits | null) => v && setDigits(v)} aria-label="Digits">
          <ToggleButton value="ENGLISH">123</ToggleButton>
          <ToggleButton value="MARATHI">१२३</ToggleButton>
        </ToggleButtonGroup>
        {can('INVESTMENT:ACTIVATE') && (
          <Button color="warning" disabled={!!busy} onClick={() => setRemaking(true)}>
            Make a corrected note
          </Button>
        )}
      </Stack>
      {(() => {
        const copy = (saved.data ?? []).find((n) => n.digits === digits);
        return (
          <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
            {copy
              ? `Saved copy from ${formatDateTime(copy.createdAt)}${copy.version! > 1 ? ` (corrected, version ${copy.version})` : ''}. It does not change later.`
              : 'The note is saved the first time it is printed or downloaded, and does not change later.'}
          </Typography>
        );
      })()}
      {remaking && (
        <Dialog open onClose={() => setRemaking(false)} fullWidth maxWidth="xs">
          <DialogTitle>Make a corrected note</DialogTitle>
          <DialogContent>
            <Typography variant="body2" sx={{ mb: 2 }}>
              A new note is made from today's details. The old note is kept in the records.
            </Typography>
            <TextField
              autoFocus
              fullWidth
              multiline
              minRows={2}
              label="What was corrected? *"
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              error={touched && !reason.trim()}
              helperText={touched && !reason.trim() ? 'Please write the reason' : ' '}
            />
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setRemaking(false)}>Cancel</Button>
            <Button
              variant="contained"
              disabled={remake.isPending}
              onClick={() => {
                setTouched(true);
                if (reason.trim()) remake.mutate();
              }}
            >
              Make corrected note
            </Button>
          </DialogActions>
        </Dialog>
      )}
    </Paper>
  );
}
