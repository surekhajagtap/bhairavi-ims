import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import { api, unwrap } from '../../api/client';
import { Banner, Button, colors } from '../../components/ui';
import { errorMessage } from '../../lib/errors';
import { startBackground, stopBackground, type BackgroundResult } from './background';
import { tracker } from './tracker';

/** Consent text (DPDP Act 2023), shown once. Version must match the server's CONSENT_VERSION. */
export const CONSENT_VERSION = '2026-12-16';

const PHONE_STEPS: { brand: string; steps: string }[] = [
  { brand: 'All phones', steps: 'Settings → Apps → Bhairavi Staff → Permissions → Location → "Allow all the time". Turn "Use precise location" on.' },
  { brand: 'Xiaomi / Redmi / POCO', steps: 'Settings → Apps → Bhairavi Staff → Battery saver → "No restrictions". Also: Autostart → on.' },
  { brand: 'Vivo / iQOO', steps: 'Settings → Battery → Background power consumption → Bhairavi Staff → "Allow".' },
  { brand: 'Oppo / Realme / OnePlus', steps: 'Settings → Battery → App battery management → Bhairavi Staff → "Allow background activity" and "Allow auto launch".' },
  { brand: 'Samsung', steps: 'Settings → Apps → Bhairavi Staff → Battery → "Unrestricted".' },
];

/** Location sharing on the Home screen: one-time consent, status, and the phone setup steps. */
export function TrackingCard() {
  const qc = useQueryClient();
  const config = useQuery({ queryKey: ['tracking', 'config'], queryFn: () => unwrap(api.GET('/api/v1/tracking/config')), refetchInterval: 300_000 });
  const [guide, setGuide] = useState(false);
  const agree = useMutation({
    mutationFn: () => unwrap(api.POST('/api/v1/tracking/consent', { body: { version: CONSENT_VERSION } })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['tracking'] }),
  });
  const c = config.data;
  const [how, setHow] = useState<BackgroundResult | null>(null);

  useEffect(() => {
    let cancelled = false;
    const minutes = c?.intervalMin ?? 15;
    if (c?.enabled && !c.consentNeeded) {
      // Background first (works with the app closed); if not possible, a timer while the app is open.
      void startBackground(minutes).then((r) => {
        if (cancelled) return;
        setHow(r);
        if (r === 'on') void tracker.stop();
        else tracker.start(minutes);
      });
    } else {
      void stopBackground();
      void tracker.stop();
    }
    return () => {
      cancelled = true;
      void tracker.stop();
    };
  }, [c?.enabled, c?.consentNeeded, c?.intervalMin]);

  if (!c || !c.enabled) return null;

  if (c.consentNeeded) {
    return (
      <View style={styles.card} accessibilityLabel="Location sharing">
        <Text style={styles.heading}>Location sharing</Text>
        <Text style={styles.text}>
          The office asks to see where your phone is during working time – only after you check in, or during outside-office
          work. Never on holidays or after office hours. The phone sends its place every {c.intervalMin} minutes. Only the Admin
          and the owner can see it. It is deleted after some months.
        </Text>
        <Text style={styles.text} accessibilityLanguage="mr">
          कामाच्या वेळेत – हजेरी लावल्यानंतर किंवा बाहेरच्या कामाच्या वेळी – कार्यालयाला तुमच्या फोनचे ठिकाण दिसेल. सुट्टीच्या दिवशी व कार्यालयीन वेळेनंतर नाही. फोन दर {c.intervalMin} मिनिटांनी ठिकाण पाठवेल. ते फक्त ॲडमिन व मालक पाहू शकतात.
        </Text>
        {agree.error ? <Banner tone="error" text={errorMessage(agree.error)} /> : null}
        <Button title="I agree / मी सहमत आहे" onPress={() => agree.mutate()} busy={agree.isPending} />
      </View>
    );
  }

  return (
    <View style={styles.card} accessibilityLabel="Location sharing">
      <Text style={styles.heading}>Location sharing</Text>
      <Text style={styles.status}>{c.activeNow ? 'On now – sending your location for work' : 'Not sending now (not checked in, or outside working time)'}</Text>
      {how === 'no-permission' ? (
        <Banner tone="error" text='Location works only while this app is open. Please allow location "All the time" – see the steps below.' />
      ) : null}
      {how === 'expo-go' || how === 'failed' ? <Text style={styles.text}>Keep this app open during work so the location is sent.</Text> : null}
      <Pressable accessibilityRole="button" accessibilityLabel="Phone setup steps" onPress={() => setGuide(!guide)}>
        <Text style={styles.link}>{guide ? 'Hide phone setup steps' : 'Phone setup steps (do this once)'}</Text>
      </Pressable>
      {guide
        ? PHONE_STEPS.map((s) => (
            <View key={s.brand} style={styles.step}>
              <Text style={styles.brand}>{s.brand}</Text>
              <Text style={styles.text}>{s.steps}</Text>
            </View>
          ))
        : null}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { backgroundColor: '#fff', borderRadius: 10, borderWidth: 1, borderColor: colors.border, padding: 16, marginBottom: 14 },
  heading: { fontSize: 18, fontWeight: '700', color: colors.text, marginBottom: 8 },
  text: { fontSize: 15, color: colors.text, marginBottom: 8, lineHeight: 21 },
  status: { fontSize: 16, fontWeight: '600', color: '#2e7d32', marginBottom: 8 },
  link: { color: colors.primary, fontSize: 15, fontWeight: '600', paddingVertical: 6 },
  step: { marginTop: 6 },
  brand: { fontWeight: '700', color: colors.text },
});
