import { useState } from 'react';
import { KeyboardAvoidingView, ScrollView, StyleSheet, Text } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { z } from 'zod';

import { Banner, Button, colors, Field } from '../../components/ui';
import { errorMessage } from '../../lib/errors';
import { useAuth } from './AuthProvider';

const loginSchema = z.object({
  login: z.string().trim().min(1, 'Enter your mobile number or email'),
  password: z.string().min(1, 'Enter your password'),
});
const codeSchema = z.string().trim().regex(/^\d{6}$/, 'Enter the 6-digit code');

/** AUTH-01: password login; a new phone gets a 6-digit code by email first. */
export function LoginScreen() {
  const { login, verifyOtp, endedReason } = useAuth();
  const [form, setForm] = useState({ login: '', password: '' });
  const [code, setCode] = useState('');
  const [otp, setOtp] = useState<{ challengeId: string; sentTo: string } | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const submitLogin = async () => {
    const parsed = loginSchema.safeParse(form);
    if (!parsed.success) {
      setFieldErrors(Object.fromEntries(parsed.error.issues.map((i) => [String(i.path[0]), i.message])));
      return;
    }
    setFieldErrors({});
    setError(null);
    setBusy(true);
    try {
      const step = await login(parsed.data.login, parsed.data.password);
      if (step.kind === 'otp') setOtp({ challengeId: step.challengeId, sentTo: step.sentTo });
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const submitCode = async () => {
    const parsed = codeSchema.safeParse(code);
    if (!parsed.success) {
      setFieldErrors({ code: parsed.error.issues[0].message });
      return;
    }
    setFieldErrors({});
    setError(null);
    setBusy(true);
    try {
      await verifyOtp(otp!.challengeId, parsed.data);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <SafeAreaView style={styles.screen}>
      <KeyboardAvoidingView behavior="height" style={{ flex: 1 }}>
        <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
          <Text style={styles.title}>Bhairavi Investor&apos;s</Text>
          {endedReason && !error ? <Banner tone="info" text={endedReason} /> : null}
          {error ? <Banner tone="error" text={error} /> : null}
          {!otp ? (
            <>
              <Text style={styles.hint}>Log in with your mobile number or email.</Text>
              <Field
                label="Mobile or email"
                autoCapitalize="none"
                autoComplete="username"
                keyboardType="email-address"
                value={form.login}
                onChangeText={(login) => setForm((f) => ({ ...f, login }))}
                error={fieldErrors.login}
              />
              <Field
                label="Password"
                secureTextEntry
                autoComplete="password"
                value={form.password}
                onChangeText={(password) => setForm((f) => ({ ...f, password }))}
                error={fieldErrors.password}
                onSubmitEditing={() => void submitLogin()}
              />
              <Button title="Log in" busy={busy} onPress={() => void submitLogin()} />
            </>
          ) : (
            <>
              <Text style={styles.hint}>
                This is a new phone. We sent a 6-digit code to {otp.sentTo}. It is valid for 5 minutes.
              </Text>
              <Field
                label="Code"
                keyboardType="number-pad"
                autoComplete="one-time-code"
                maxLength={6}
                value={code}
                onChangeText={setCode}
                error={fieldErrors.code}
              />
              <Button title="Verify" busy={busy} onPress={() => void submitCode()} />
              <Button
                title="Back to login"
                variant="text"
                onPress={() => {
                  setOtp(null);
                  setCode('');
                  setError(null);
                }}
              />
            </>
          )}
        </ScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { padding: 24, paddingTop: 64 },
  title: { fontSize: 26, fontWeight: '700', color: colors.primary, marginBottom: 20 },
  hint: { color: colors.text, marginBottom: 16, fontSize: 15 },
});
