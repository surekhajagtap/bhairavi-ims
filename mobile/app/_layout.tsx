import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';

import { Providers } from '../src/providers/Providers';
import { StartupScreen } from '../src/features/auth/AuthGate';
import { useAuth } from '../src/features/auth/AuthProvider';

function RootStack() {
  const { status } = useAuth();
  if (status === 'loading' || status === 'offline') return <StartupScreen />;
  return (
    <Stack screenOptions={{ headerShown: false }}>
      <Stack.Protected guard={status === 'authenticated'}>
        <Stack.Screen name="index" />
      </Stack.Protected>
      <Stack.Protected guard={status === 'anonymous'}>
        <Stack.Screen name="login" />
      </Stack.Protected>
    </Stack>
  );
}

export default function RootLayout() {
  return (
    <Providers>
      <StatusBar style="dark" />
      <RootStack />
    </Providers>
  );
}
