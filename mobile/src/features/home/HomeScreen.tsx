import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { Button, colors } from '../../components/ui';
import { useAuth } from '../auth/AuthProvider';

const ROLE_LABELS: Record<string, string> = {
  SUPER_ADMIN: 'Super Admin',
  ADMIN: 'Admin',
  MANAGER: 'Manager',
  EMPLOYEE: 'Employee',
};

/** Week 1 Home: who is logged in. Attendance, today's work and alerts arrive in weeks 3–4 (TRD build plan). */
export function HomeScreen() {
  const { me, logout } = useAuth();
  return (
    <SafeAreaView style={styles.screen}>
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title}>Welcome, {me?.name}</Text>
        <Text style={styles.role}>{ROLE_LABELS[me?.role ?? ''] ?? me?.role}</Text>
        <View style={styles.card}>
          <Text style={styles.row}>Mobile: {me?.mobile}</Text>
          <Text style={styles.row}>Email: {me?.email}</Text>
        </View>
        <View style={styles.card}>
          <Text style={styles.muted}>Attendance check-in, today&apos;s work and alerts will appear here soon.</Text>
        </View>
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
