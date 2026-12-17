import DownloadIcon from '@mui/icons-material/Download';
import WarningIcon from '@mui/icons-material/WarningAmber';
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Paper,
  Stack,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material';
import { useState } from 'react';
import { useSearchParams } from 'react-router';

import { downloadFile } from '../../api/client';
import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { errorMessage } from '../../lib/errors';
import { formatDate } from '../../lib/format';
import { DAY_STATUS, hours, STATE, thisMonth, time, todayIst, useBoard, useMonthReport, usePersonMonth, type MonthRow } from './api';
import { RouteDialog } from './RouteView';

/** ATT-07: who is in today, and the monthly report with Excel. Salary is not affected by attendance. */
export function AttendancePage() {
  const [params, setParams] = useSearchParams();
  const tab = params.get('tab') === 'month' ? 'month' : 'today';
  return (
    <>
      <PageHeader title="Attendance" subtitle="Check-in and check-out happen on the phone. This page shows the result." />
      <Tabs value={tab} onChange={(_, v: string) => setParams({ tab: v }, { replace: true })} sx={{ mb: 2 }}>
        <Tab value="today" label="Day" />
        <Tab value="month" label="Month report" />
      </Tabs>
      {tab === 'today' ? <DayBoard /> : <MonthReport />}
    </>
  );
}

function DayBoard() {
  const { can } = useAuth();
  const [date, setDate] = useState(todayIst());
  const [route, setRoute] = useState<{ userId: string; name: string } | null>(null);
  const board = useBoard(date);
  const rows = board.data?.rows ?? [];
  const count = (s: string) => rows.filter((r) => r.state === s).length;
  const flagged = rows.filter((r) => r.record?.flagged);
  return (
    <Paper sx={{ p: 2 }}>
      <Stack direction="row" spacing={2} sx={{ alignItems: 'center', flexWrap: 'wrap', rowGap: 1, mb: 2 }}>
        <TextField type="date" size="small" label="Date" value={date} onChange={(e) => setDate(e.target.value)} slotProps={{ inputLabel: { shrink: true } }} />
        {board.data && board.data.dayType !== 'WORKING' && (
          <Chip label={board.data.dayType === 'HOLIDAY' ? 'Holiday' : 'Weekly off'} />
        )}
        {(['IN_OFFICE', 'LATE', 'OUT_ON_DUTY', 'NOT_IN', 'ABSENT'] as const).map((s) => (
          <Chip key={s} color={STATE[s].color} variant="outlined" label={`${STATE[s].label}: ${count(s)}`} />
        ))}
      </Stack>
      {board.error && <ErrorAlert error={board.error} />}
      {flagged.length > 0 && (
        <Alert severity="warning" icon={<WarningIcon />} sx={{ mb: 2 }}>
          {flagged.length === 1 ? '1 check-in needs a look' : `${flagged.length} check-ins need a look`} (fake location or weak GPS):{' '}
          {flagged.map((r) => `${r.name} – ${r.record?.flagReason}`).join('; ')}
        </Alert>
      )}
      {!board.isPending && rows.length === 0 && <Typography color="text.secondary">Nobody to show.</Typography>}
      {rows.length > 0 && (
        <Table size="small" aria-label="Attendance of the day">
          <TableHead>
            <TableRow>
              <TableCell>Name</TableCell>
              <TableCell>Status</TableCell>
              <TableCell>In</TableCell>
              <TableCell>Out</TableCell>
              <TableCell>Worked</TableCell>
              <TableCell>Late reason / note</TableCell>
              {can('LOCATION:VIEW') && <TableCell />}
            </TableRow>
          </TableHead>
          <TableBody>
            {rows.map((r) => (
              <TableRow key={r.userId}>
                <TableCell>{r.name}</TableCell>
                <TableCell>
                  <Chip size="small" color={STATE[r.state!].color} label={r.state === 'LATE' ? `Late ${r.record?.minutesLate} min` : STATE[r.state!].label} />
                  {r.record?.flagged && (
                    <Tooltip title={r.record.flagReason ?? ''}>
                      <WarningIcon color="warning" fontSize="small" sx={{ ml: 1, verticalAlign: 'middle' }} aria-label="Needs a look" />
                    </Tooltip>
                  )}
                </TableCell>
                <TableCell>{time(r.record?.inAt)}</TableCell>
                <TableCell>{time(r.record?.outAt)}</TableCell>
                <TableCell>{hours(r.record?.workedMin)}</TableCell>
                <TableCell>{r.record?.lateReason ?? ''}</TableCell>
                {can('LOCATION:VIEW') && (
                  <TableCell>
                    <Button size="small" onClick={() => setRoute({ userId: r.userId!, name: r.name ?? '' })}>
                      Route
                    </Button>
                  </TableCell>
                )}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      {route && <RouteDialog userId={route.userId} name={route.name} date={date} onClose={() => setRoute(null)} />}
    </Paper>
  );
}

function MonthReport() {
  const notify = useNotify();
  const [month, setMonth] = useState(thisMonth());
  const report = useMonthReport(month);
  const [person, setPerson] = useState<MonthRow | null>(null);
  const [busy, setBusy] = useState(false);
  const download = async () => {
    setBusy(true);
    try {
      await downloadFile(`/api/v1/attendance/report.xlsx?month=${month}`, `attendance-${month}.xlsx`);
    } catch (e) {
      notify(errorMessage(e), 'error');
    } finally {
      setBusy(false);
    }
  };
  return (
    <Paper sx={{ p: 2 }}>
      <Stack direction="row" spacing={2} sx={{ alignItems: 'center', mb: 2 }}>
        <TextField type="month" size="small" label="Month" value={month} onChange={(e) => setMonth(e.target.value)} slotProps={{ inputLabel: { shrink: true } }} />
        <Button variant="outlined" startIcon={<DownloadIcon />} disabled={busy} onClick={() => void download()}>
          Download Excel
        </Button>
      </Stack>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        Working days count up to today, without Sundays (weekly off) and holidays. Click a name to see each day.
      </Typography>
      {report.error && <ErrorAlert error={report.error} />}
      <Table size="small" aria-label="Month report">
        <TableHead>
          <TableRow>
            <TableCell>Name</TableCell>
            <TableCell align="right">Working days</TableCell>
            <TableCell align="right">Present</TableCell>
            <TableCell align="right">Late</TableCell>
            <TableCell align="right">Out on duty</TableCell>
            <TableCell align="right">Absent</TableCell>
            <TableCell align="right">Hours worked</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {(report.data ?? []).map((r) => (
            <TableRow key={r.userId} hover sx={{ cursor: 'pointer' }} onClick={() => setPerson(r)}>
              <TableCell>
                {r.name}
                {r.flagged! > 0 && <WarningIcon color="warning" fontSize="small" sx={{ ml: 1, verticalAlign: 'middle' }} aria-label="Needs a look" />}
              </TableCell>
              <TableCell align="right">{r.workingDays}</TableCell>
              <TableCell align="right">{r.present}</TableCell>
              <TableCell align="right">{r.late}</TableCell>
              <TableCell align="right">{r.outOnDuty}</TableCell>
              <TableCell align="right" sx={{ color: r.absent! > 0 ? 'error.main' : undefined, fontWeight: r.absent! > 0 ? 600 : undefined }}>
                {r.absent}
              </TableCell>
              <TableCell align="right">{hours(r.workedMin)}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
      {person && <PersonMonth person={person} month={month} onClose={() => setPerson(null)} />}
    </Paper>
  );
}

function PersonMonth({ person, month, onClose }: { person: MonthRow; month: string; onClose(): void }) {
  const days = usePersonMonth(person.userId!, month);
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>
        {person.name} – {month}
      </DialogTitle>
      <DialogContent>
        {days.error && <ErrorAlert error={days.error} />}
        {(days.data ?? []).length === 0 && !days.isPending && <Typography color="text.secondary">No days recorded.</Typography>}
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Date</TableCell>
                <TableCell>Status</TableCell>
                <TableCell>In</TableCell>
                <TableCell>Out</TableCell>
                <TableCell>Worked</TableCell>
                <TableCell>Note</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {(days.data ?? []).map((d) => (
                <TableRow key={d.id}>
                  <TableCell>{formatDate(d.workDate)}</TableCell>
                  <TableCell>{DAY_STATUS[d.status!] ?? d.status}{d.minutesLate ? ` (${d.minutesLate} min)` : ''}</TableCell>
                  <TableCell>{time(d.inAt)}</TableCell>
                  <TableCell>{time(d.outAt)}</TableCell>
                  <TableCell>{hours(d.workedMin)}</TableCell>
                  <TableCell>{[d.lateReason, d.flagged ? d.flagReason : null].filter(Boolean).join(' · ')}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Box>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  );
}
