import { ApiError } from '@bhairavi/api-client';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from 'react-native';

import { api, unwrap, type Schemas } from '../../api/client';
import { Banner, Button, colors, Field } from '../../components/ui';
import { errorMessage } from '../../lib/errors';
import { currentPosition, LOCATION_HELP, type Reading } from './location';

type Record = Schemas['AttendanceResponse'];

/** "8:05 am" in India time. */
export function timeText(iso?: string): string {
  if (!iso) return '';
  const t = new Date(new Date(iso).getTime() + 330 * 60_000);
  const h = t.getUTCHours();
  return `${h % 12 === 0 ? 12 : h % 12}:${String(t.getUTCMinutes()).padStart(2, '0')} ${h < 12 ? 'am' : 'pm'}`;
}

export function workedText(min?: number): string {
  if (min == null) return '';
  const h = Math.floor(min / 60);
  const m = min % 60;
  return h ? `${h} h ${m} min` : `${m} min`;
}

function statusLine(r: Record): { text: string; color: string } {
  switch (r.status) {
    case 'LATE':
      return { text: `Checked in at ${timeText(r.inAt)} · Late by ${r.minutesLate} min`, color: '#b26a00' };
    case 'OUT_ON_DUTY':
      return { text: `Checked in at ${timeText(r.inAt)} · Out on duty`, color: '#1565c0' };
    default:
      return { text: `Checked in at ${timeText(r.inAt)} · On time`, color: '#2e7d32' };
  }
}

/** ATT-02..05 on the phone: one big button to check in, then to check out. */
export function CheckInCard() {
  const qc = useQueryClient();
  const today = useQuery({ queryKey: ['attendance', 'today'], queryFn: () => unwrap(api.GET('/api/v1/attendance/today')) });
  const tasks = useQuery({
    queryKey: ['tasks', 'TODAY'],
    queryFn: () => unwrap(api.GET('/api/v1/tasks', { params: { query: { view: 'TODAY', size: 100 } as never } })),
  });
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const [lateText, setLateText] = useState<string | null>(null); // server message when a reason is needed
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState('');
  const [held, setHeld] = useState<Reading | null>(null); // position kept while the reason is written

  const send = useMutation({
    mutationFn: ({ kind, reading, lateReason }: { kind: 'in' | 'out'; reading: Reading; lateReason?: string }) => {
      const body = { ...reading, lateReason };
      return kind === 'in'
        ? unwrap(api.POST('/api/v1/attendance/check-in', { body }))
        : unwrap(api.POST('/api/v1/attendance/check-out', { body }));
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['attendance'] }),
  });

  const run = async (kind: 'in' | 'out', lateReason?: string) => {
    setProblem(null);
    setBusy(true);
    try {
      let reading = held;
      if (!reading) {
        const pos = await currentPosition();
        if (!pos.ok) {
          setProblem(LOCATION_HELP[pos.reason]);
          return;
        }
        reading = pos.reading;
      }
      try {
        await send.mutateAsync({ kind, reading, lateReason });
        setHeld(null);
        setLateText(null);
        setReason('');
      } catch (e) {
        if (e instanceof ApiError && e.code === 'LATE_REASON_REQUIRED') {
          setHeld(reading);
          setLateText(errorMessage(e));
        } else {
          setHeld(null);
          setProblem(errorMessage(e));
        }
      }
    } finally {
      setBusy(false);
    }
  };

  const sendReason = () => {
    if (!reason.trim()) {
      setReasonError('Please write the reason');
      return;
    }
    setReasonError('');
    void run('in', reason.trim());
  };

  if (today.isPending) {
    return (
      <View style={styles.card}>
        <ActivityIndicator />
      </View>
    );
  }
  if (today.error) {
    return (
      <View style={styles.card}>
        <Banner tone="error" text={errorMessage(today.error)} />
      </View>
    );
  }
  const t = today.data;
  const r = t.record ?? undefined;
  const line = r ? statusLine(r) : null;
  const dutyTask = r?.taskId ? (tasks.data?.content ?? []).find((x) => x.id === r.taskId)?.title : undefined;

  return (
    <View style={styles.card} accessibilityLabel="Attendance">
      <Text style={styles.heading}>Attendance</Text>
      {!t.officeSet ? (
        <Banner tone="info" text="The office location is not set yet. Please ask the Super Admin to set it." />
      ) : null}
      {!t.required ? <Text style={styles.muted}>Super Admin does not need to check in.</Text> : null}
      {t.officeSet && !t.workingDay && !r ? <Text style={styles.muted}>Today is a holiday or weekly off.</Text> : null}
      {line ? <Text style={[styles.status, { color: line.color }]}>{line.text}</Text> : null}
      {dutyTask ? <Text style={styles.muted}>For: {dutyTask}</Text> : null}
      {r?.outAt ? (
        <Text style={styles.status}>
          Checked out at {timeText(r.outAt)} · Worked {workedText(r.workedMin)}
        </Text>
      ) : null}
      {problem ? <Banner tone="error" text={problem} /> : null}

      {lateText ? (
        <View>
          <Banner tone="info" text={lateText} />
          <Field label="Why are you late?" value={reason} onChangeText={setReason} error={reasonError} multiline />
          <Button title="Send and check in" onPress={sendReason} busy={busy} />
          <Button
            title="Cancel"
            variant="text"
            onPress={() => {
              setLateText(null);
              setHeld(null);
              setReasonError('');
            }}
          />
        </View>
      ) : t.officeSet && !r ? (
        <BigButton title="Check in" color="#2e7d32" busy={busy} onPress={() => void run('in')} />
      ) : t.officeSet && r && !r.outAt ? (
        <BigButton title="Check out" color={colors.primary} busy={busy} onPress={() => void run('out')} />
      ) : null}
    </View>
  );
}

function BigButton(props: { title: string; color: string; busy: boolean; onPress(): void }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={props.title}
      disabled={props.busy}
      onPress={props.onPress}
      style={({ pressed }) => [styles.big, { backgroundColor: props.color }, (pressed || props.busy) && { opacity: 0.7 }]}
    >
      {props.busy ? <ActivityIndicator color="#fff" /> : <Text style={styles.bigText}>{props.title}</Text>}
      {!props.busy ? <Text style={styles.bigHint}>Uses your location</Text> : null}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: { backgroundColor: '#fff', borderRadius: 10, borderWidth: 1, borderColor: colors.border, padding: 16, marginBottom: 14 },
  heading: { fontSize: 18, fontWeight: '700', color: colors.text, marginBottom: 10 },
  status: { fontSize: 17, fontWeight: '600', color: colors.text, marginBottom: 8 },
  muted: { color: colors.muted, marginBottom: 8 },
  big: { borderRadius: 14, paddingVertical: 26, alignItems: 'center', marginTop: 6 },
  bigText: { color: '#fff', fontSize: 26, fontWeight: '700' },
  bigHint: { color: '#fff', fontSize: 13, marginTop: 4, opacity: 0.9 },
});
