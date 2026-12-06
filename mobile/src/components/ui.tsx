import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View, type TextInputProps } from 'react-native';

export const colors = { primary: '#7b1f2b', text: '#1f1f1f', muted: '#6b6b6b', border: '#d0cfcc', error: '#b3261e', bg: '#f6f5f3' };

export function Field(props: TextInputProps & { label: string; error?: string }) {
  const { label, error, ...input } = props;
  return (
    <View style={styles.field}>
      <Text style={styles.label}>{label}</Text>
      <TextInput
        accessibilityLabel={label}
        placeholderTextColor={colors.muted}
        style={[styles.input, error ? { borderColor: colors.error } : null]}
        {...input}
      />
      {error ? <Text style={styles.fieldError}>{error}</Text> : null}
    </View>
  );
}

export function Button(props: { title: string; onPress(): void; busy?: boolean; variant?: 'primary' | 'text' }) {
  const text = props.variant === 'text';
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={props.title}
      disabled={props.busy}
      onPress={props.onPress}
      style={({ pressed }) => [text ? styles.textButton : styles.button, (pressed || props.busy) && { opacity: 0.7 }]}
    >
      {props.busy ? (
        <ActivityIndicator color="#fff" />
      ) : (
        <Text style={text ? styles.textButtonLabel : styles.buttonLabel}>{props.title}</Text>
      )}
    </Pressable>
  );
}

export function Banner({ text, tone }: { text: string; tone: 'error' | 'info' }) {
  return (
    <View accessibilityRole="alert" style={[styles.banner, tone === 'error' ? styles.bannerError : styles.bannerInfo]}>
      <Text style={{ color: tone === 'error' ? colors.error : colors.text }}>{text}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  field: { marginBottom: 14 },
  label: { fontSize: 13, color: colors.muted, marginBottom: 4 },
  input: { borderWidth: 1, borderColor: colors.border, borderRadius: 8, paddingHorizontal: 12, paddingVertical: 10, fontSize: 16, color: colors.text, backgroundColor: '#fff' },
  fieldError: { color: colors.error, fontSize: 12, marginTop: 4 },
  button: { backgroundColor: colors.primary, borderRadius: 8, paddingVertical: 13, alignItems: 'center', marginTop: 6 },
  buttonLabel: { color: '#fff', fontSize: 16, fontWeight: '600' },
  textButton: { paddingVertical: 12, alignItems: 'center' },
  textButtonLabel: { color: colors.primary, fontSize: 15 },
  banner: { borderRadius: 8, padding: 12, marginBottom: 14 },
  bannerError: { backgroundColor: '#fdecea' },
  bannerInfo: { backgroundColor: '#e8f0fe' },
});
