import { useQuery } from '@tanstack/react-query';
import { useEffect } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { api, unwrap } from '../../api/client';
import { Button, colors } from '../../components/ui';
import { useAuth } from '../auth/AuthProvider';
import { registerForPush } from '../alerts/push';
import { CheckInCard } from '../attendance/CheckInCard';
import { TodayWork } from '../tasks/TodayWork';
import { TrackingCard } from '../tracking/TrackingCard';

const ROLE_LABELS: Record<string, string> = {
  SUPER_ADMIN: 'Super Admin',
  ADMIN: 'Admin',
  MANAGER: 'Manager',
  EMPLOYEE: 'Employee',
};

const INR = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' });

/** "2026-12-01" → "01/12/2026" without time-zone shifts. */
const date = (iso?: string) => (iso ? iso.split('-').reverse().join('/') : '—');

/** Home: check in / out (ATT-02..05), today's work (to-dos), and own details with salary (EMP-02). */
export function HomeScreen() {
  const { me, logout } = useAuth();
  const canSeeTasks = (me?.permissions ?? []).some((p) => p.code === 'TASK:VIEW');
  const canCheckIn = (me?.permissions ?? []).some((p) => p.code === 'ATTENDANCE:MARK');
  const canGetAlerts = (me?.permissions ?? []).some((p) => p.code === 'NOTIFICATION:VIEW');
  useEffect(() => {
    if (canGetAlerts) void registerForPush(); // once per login; does nothing in Expo Go
  }, [canGetAlerts, me?.id]);
  const mine = useQuery({
    queryKey: ['me', 'employee'],
    queryFn: () => unwrap(api.GET('/api/v1/me/employee')),
    enabled: me?.role !== 'SUPER_ADMIN',
  });
  return (
    <SafeAreaView style={styles.screen}>
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title}>Welcome, {me?.name}</Text>
        <Text style={styles.role}>{ROLE_LABELS[me?.role ?? ''] ?? me?.role}</Text>
        {canCheckIn ? <CheckInCard /> : null}
        {canCheckIn ? <TrackingCard /> : null}
        <View style={styles.card}>
          <Text style={styles.row}>Mobile: {me?.mobile}</Text>
          <Text style={styles.row}>Email: {me?.email}</Text>
          {mine.data && (
            <>
              <Text style={styles.row}>Joined: {date(mine.data.joiningDate)}</Text>
              <Text style={styles.row}>
                Monthly salary: {mine.data.salary == null ? 'Not set' : INR.format(mine.data.salary / 100)}
              </Text>
            </>
          )}
        </View>
        {canSeeTasks ? <TodayWork /> : null}
        <Button title="Log out" onPress={() => void logout()} />
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { padding: 24 },
  title: { fontSize: 24, fontWeight: '700', color: colors.text },
  role: { color: colors.muted, marginBottom: 16 },
  card: { backgroundColor: '#fff', borderRadius: 10, borderWidth: 1, borderColor: colors.border, padding: 16, marginBottom: 14 },
  row: { fontSize: 15, color: colors.text, marginBottom: 4 },
  muted: { color: colors.muted },
});
