import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';

import { Button, colors } from '../../components/ui';
import { useAuth } from './AuthProvider';

/** Shown while the saved session is restored, or when the server cannot be reached. */
export function StartupScreen() {
  const { status, retry, logout } = useAuth();
  if (status === 'offline') {
    return (
      <View style={styles.center}>
        <Text style={styles.text}>Cannot reach the office server. Check the Wi-Fi or mobile data and try again.</Text>
        <Button title="Try again" onPress={() => void retry()} />
        <Button title="Log out" variant="text" onPress={() => void logout()} />
      </View>
    );
  }
  return (
    <View style={styles.center}>
      <ActivityIndicator size="large" color={colors.primary} accessibilityLabel="Loading" />
    </View>
  );
}

const styles = StyleSheet.create({
  center: { flex: 1, justifyContent: 'center', padding: 24, backgroundColor: colors.bg },
  text: { fontSize: 16, color: colors.text, marginBottom: 16, textAlign: 'center' },
});
