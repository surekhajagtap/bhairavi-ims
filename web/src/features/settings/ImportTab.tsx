import DownloadIcon from '@mui/icons-material/Download';
import UploadIcon from '@mui/icons-material/UploadFile';
import { Alert, Box, Button, Stack, Table, TableBody, TableCell, TableHead, TableRow, Typography } from '@mui/material';
import { useState } from 'react';

import { downloadFile, uploadFile, type Schemas } from '../../api/client';
import { ConfirmDialog } from '../../components/ConfirmDialog';
import { useNotify } from '../../components/Notifier';
import { errorMessage } from '../../lib/errors';

type Report = Schemas['Report'];

/** One-time import of the records the office already has (Super Admin): template → check → import (all or nothing). */
export function ImportTab() {
  const notify = useNotify();
  const [file, setFile] = useState<File | null>(null);
  const [report, setReport] = useState<Report | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [confirm, setConfirm] = useState(false);

  const send = async (what: 'check' | 'run') => {
    if (!file) return;
    setBusy(what);
    try {
      const r = (await uploadFile(file, { path: `/api/v1/imports/${what}` })) as unknown as Report;
      setReport(r);
      if (what === 'run' && r.saved) notify('Import finished. Everything was saved.');
    } catch (e) {
      notify(errorMessage(e), 'error');
    } finally {
      setBusy(null);
    }
  };

  const ok = report && (report.problems ?? []).length === 0;
  return (
    <Stack spacing={3}>
      <Alert severity="info">
        Use this once, before you start, to bring in the investors, running investments and cheque books you already have.
        Fill the Excel template (the first sheet explains every column), then check it here. Nothing is saved until you press
        Import, and then either everything is saved or nothing.
      </Alert>
      <Box>
        <Typography variant="subtitle1" gutterBottom>
          1. Get the template
        </Typography>
        <Button
          variant="outlined"
          startIcon={<DownloadIcon />}
          onClick={() => void downloadFile('/api/v1/imports/template.xlsx', 'bhairavi-import-template.xlsx').catch((e) => notify(errorMessage(e), 'error'))}
        >
          Download template
        </Button>
      </Box>
      <Box>
        <Typography variant="subtitle1" gutterBottom>
          2. Choose the filled file and check it
        </Typography>
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', flexWrap: 'wrap', rowGap: 1 }}>
          <Button component="label" variant="outlined" startIcon={<UploadIcon />}>
            {file ? file.name : 'Choose Excel file'}
            <input
              hidden
              type="file"
              accept=".xlsx"
              onChange={(e) => {
                setFile(e.target.files?.[0] ?? null);
                setReport(null);
              }}
            />
          </Button>
          <Button variant="contained" disabled={!file || !!busy} onClick={() => void send('check')}>
            {busy === 'check' ? 'Checking…' : 'Check'}
          </Button>
        </Stack>
      </Box>

      {report && (
        <Box aria-label="Import result">
          {report.saved ? (
            <Alert severity="success">
              Saved: {report.investors} investors, {report.investments} investments ({report.payouts} payouts, {report.payoutsMarkedPaid}{' '}
              marked as paid before the app), {report.chequeBooks} cheque books ({report.cheques} cheques).
            </Alert>
          ) : ok ? (
            <Alert severity="success">
              The file is correct: {report.investors} investors, {report.investments} investments, {report.chequeBooks} cheque books.
              Nothing is saved yet – press Import.
            </Alert>
          ) : (
            <Alert severity="error">
              {(report.problems ?? []).length} problem{(report.problems ?? []).length === 1 ? '' : 's'} found. Nothing was saved. Correct
              the file and check again.
            </Alert>
          )}
          {!ok && (
            <Table size="small" sx={{ mt: 2 }} aria-label="Problems">
              <TableHead>
                <TableRow>
                  <TableCell>Sheet</TableCell>
                  <TableCell>Row</TableCell>
                  <TableCell>What to correct</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {(report.problems ?? []).map((p, i) => (
                  <TableRow key={i}>
                    <TableCell>{p.sheet}</TableCell>
                    <TableCell>{p.row || ''}</TableCell>
                    <TableCell>{p.message}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
          {ok && !report.saved && (
            <Button sx={{ mt: 2 }} variant="contained" color="success" disabled={!!busy} onClick={() => setConfirm(true)}>
              {busy === 'run' ? 'Importing…' : '3. Import'}
            </Button>
          )}
        </Box>
      )}
      <ConfirmDialog
        open={confirm}
        title="Import these records?"
        message="They are saved as real records. Import a file only once."
        confirmLabel="Import"
        onClose={() => setConfirm(false)}
        onConfirm={() => {
          setConfirm(false);
          void send('run');
        }}
      />
    </Stack>
  );
}
