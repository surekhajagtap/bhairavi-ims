import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import * as ImagePicker from 'expo-image-picker';

import { api, unwrap, type Schemas } from '../../api/client';
import { uploadPhoto } from '../../api/upload';
import { Banner, Button, colors, Field } from '../../components/ui';
import { errorMessage } from '../../lib/errors';

type Task = Schemas['TaskResponse'];

const BAR = { RED: '#c62828', AMBER: '#ef8f00', GREEN: '#2e7d32' } as const;
const WORD = { RED: 'Late', AMBER: 'Time almost over', GREEN: 'On time' } as const;

/** "Today 10:30 am" / "Yesterday 5:00 pm" / "Sat 9 Jan 10:30 am" in India time. */
export function dueText(iso?: string, now = new Date()): string {
  if (!iso) return '';
  const ist = (d: Date) => new Date(d.getTime() + 330 * 60_000); // IST = UTC + 5:30, no daylight saving
  const t = ist(new Date(iso));
  const today = ist(now);
  const dayKey = (d: Date) => d.toISOString().slice(0, 10);
  const yesterday = new Date(today.getTime() - 86_400_000);
  const h = t.getUTCHours();
  const time = `${h % 12 === 0 ? 12 : h % 12}:${String(t.getUTCMinutes()).padStart(2, '0')} ${h < 12 ? 'am' : 'pm'}`;
  if (dayKey(t) === dayKey(today)) return `Today ${time}`;
  if (dayKey(t) === dayKey(yesterday)) return `Yesterday ${time}`;
  const days = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
  const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  return `${days[t.getUTCDay()]} ${t.getUTCDate()} ${months[t.getUTCMonth()]} ${time}`;
}

/** Today's work on the phone (R1): my to-dos due today, late ones first, with Start / Done / Can't do. */
export function TodayWork() {
  const qc = useQueryClient();
  const list = useQuery({
    queryKey: ['tasks', 'TODAY'],
    queryFn: () => unwrap(api.GET('/api/v1/tasks', { params: { query: { view: 'TODAY', size: 100 } as never } })),
    refetchInterval: 60_000,
  });
  const act = useMutation({
    mutationFn: ({ id, action, text }: { id: string; action: 'start' | 'done' | 'cant-do'; text?: string }) => {
      const path = { params: { path: { id } } };
      if (action === 'start') return unwrap(api.POST('/api/v1/tasks/{id}/start', path));
      if (action === 'done') return unwrap(api.POST('/api/v1/tasks/{id}/done', { ...path, body: { remark: text } }));
      return unwrap(api.POST('/api/v1/tasks/{id}/cant-do', { ...path, body: { reason: text } }));
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['tasks'] }),
  });
  const [doneFor, setDoneFor] = useState<string | null>(null);
  const [photoNote, setPhotoNote] = useState<string | null>(null);
  const [reasonFor, setReasonFor] = useState<string | null>(null);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState('');
  const rows = list.data?.content ?? [];

  /** Finish with a photo from the camera (optional proof, TASK-03). */
  const doneWithPhoto = async (id: string) => {
    setPhotoNote(null);
    const permission = await ImagePicker.requestCameraPermissionsAsync();
    if (!permission.granted) {
      setPhotoNote('The app needs the camera for the photo. Allow Camera in phone Settings, or finish without a photo.');
      return;
    }
    const shot = await ImagePicker.launchCameraAsync({ quality: 0.6 });
    if (shot.canceled || !shot.assets?.[0]) return;
    try {
      await uploadPhoto(`/api/v1/tasks/${id}/files`, shot.assets[0].uri, { kind: 'PHOTO' });
      act.mutate({ id, action: 'done' }, { onSuccess: () => setDoneFor(null) });
    } catch (e) {
      setPhotoNote(errorMessage(e));
    }
  };

  const cantDo = (id: string) => {
    if (!reason.trim()) {
      setReasonError('Please write the reason');
      return;
    }
    act.mutate(
      { id, action: 'cant-do', text: reason.trim() },
      { onSuccess: () => { setReasonFor(null); setReason(''); setReasonError(''); } },
    );
  };

  return (
    <View style={styles.card}>
      <Text style={styles.heading}>Today&apos;s work</Text>
      {list.error ? <Banner tone="error" text={errorMessage(list.error)} /> : null}
      {act.error ? <Banner tone="error" text={errorMessage(act.error)} /> : null}
      {!list.isPending && rows.length === 0 ? <Text style={styles.muted}>Nothing to do today. Well done!</Text> : null}
      {rows.map((t: Task) => {
        const sla = (t.slaState ?? 'GREEN') as keyof typeof BAR;
        return (
          <View key={t.id} style={styles.task} accessibilityLabel={`To-do ${t.title}`}>
            <View style={[styles.bar, { backgroundColor: BAR[sla] }]} />
            <View style={styles.body}>
              <Text style={styles.title}>{t.title}</Text>
              <Text style={[styles.when, { color: BAR[sla] }]}>
                {WORD[sla]} · Finish by {dueText(t.dueAt)}
              </Text>
              <Text style={styles.muted}>
                {t.assigner ? `From ${t.assigner.name}` : 'Made by the app'}
                {t.status === 'IN_PROGRESS' ? ' · Working on it' : ''}
              </Text>
              {t.details ? <Text style={styles.details}>{t.details}</Text> : null}
              {doneFor === t.id ? (
                <View style={{ marginTop: 8 }}>
                  {photoNote ? <Banner tone="error" text={photoNote} /> : null}
                  <Button title="Take photo and finish" onPress={() => void doneWithPhoto(t.id!)} busy={act.isPending} />
                  <Button title="Finish without photo" variant="text" onPress={() => act.mutate({ id: t.id!, action: 'done' }, { onSuccess: () => setDoneFor(null) })} />
                  <Button title="Cancel" variant="text" onPress={() => { setDoneFor(null); setPhotoNote(null); }} />
                </View>
              ) : reasonFor === t.id ? (
                <View style={{ marginTop: 8 }}>
                  <Field label="Why can't you do it?" value={reason} onChangeText={setReason} error={reasonError} multiline />
                  <Button title="Send reason" onPress={() => cantDo(t.id!)} busy={act.isPending} />
                  <Button title="Cancel" variant="text" onPress={() => { setReasonFor(null); setReasonError(''); }} />
                </View>
              ) : (
                <View style={styles.actions}>
                  {t.status === 'TODO' ? (
                    <Pressable accessibilityRole="button" accessibilityLabel={`Start ${t.title}`} style={styles.small} onPress={() => act.mutate({ id: t.id!, action: 'start' })}>
                      <Text style={styles.smallText}>Start</Text>
                    </Pressable>
                  ) : null}
                  <Pressable accessibilityRole="button" accessibilityLabel={`Done ${t.title}`} style={[styles.small, styles.done]} onPress={() => setDoneFor(t.id!)}>
                    <Text style={[styles.smallText, { color: '#fff' }]}>Done</Text>
                  </Pressable>
                  <Pressable accessibilityRole="button" accessibilityLabel={`Can't do ${t.title}`} style={styles.small} onPress={() => setReasonFor(t.id!)}>
                    <Text style={styles.smallText}>Can&apos;t do</Text>
                  </Pressable>
                </View>
              )}
            </View>
          </View>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { backgroundColor: '#fff', borderRadius: 10, borderWidth: 1, borderColor: colors.border, padding: 16, marginBottom: 14 },
  heading: { fontSize: 18, fontWeight: '700', color: colors.text, marginBottom: 10 },
  task: { flexDirection: 'row', borderWidth: 1, borderColor: colors.border, borderRadius: 8, marginBottom: 10, overflow: 'hidden' },
  bar: { width: 8 },
  body: { flex: 1, padding: 12 },
  title: { fontSize: 16, fontWeight: '600', color: colors.text },
  when: { fontSize: 14, fontWeight: '600', marginTop: 2 },
  details: { color: colors.text, marginTop: 4 },
  muted: { color: colors.muted },
  actions: { flexDirection: 'row', gap: 8, marginTop: 10, flexWrap: 'wrap' },
  small: { borderWidth: 1, borderColor: colors.primary, borderRadius: 8, paddingVertical: 10, paddingHorizontal: 16 },
  done: { backgroundColor: '#2e7d32', borderColor: '#2e7d32' },
  smallText: { color: colors.primary, fontSize: 15, fontWeight: '600' },
});
