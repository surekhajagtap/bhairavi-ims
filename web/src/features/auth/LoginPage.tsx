import { zodResolver } from '@hookform/resolvers/zod';
import { Alert, Box, Button, Link, Paper, Stack, TextField, Typography } from '@mui/material';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Navigate, useLocation, useNavigate } from 'react-router';
import { z } from 'zod';

import { useAuth } from '../../app/auth';
import { errorMessage } from '../../lib/errors';

const loginSchema = z.object({
  login: z.string().trim().min(1, 'Enter your mobile number or email'),
  password: z.string().min(1, 'Enter your password'),
});
const otpSchema = z.object({
  code: z.string().trim().regex(/^\d{6}$/, 'Enter the 6-digit code'),
});

type LoginForm = z.infer<typeof loginSchema>;
type OtpForm = z.infer<typeof otpSchema>;

export function LoginPage() {
  const { status, login, verifyOtp, endedReason } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/';
  const [otp, setOtp] = useState<{ challengeId: string; sentTo: string } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loginForm = useForm<LoginForm>({ resolver: zodResolver(loginSchema), defaultValues: { login: '', password: '' } });
  const otpForm = useForm<OtpForm>({ resolver: zodResolver(otpSchema), defaultValues: { code: '' } });

  if (status === 'authenticated') return <Navigate to={from} replace />;

  const onLogin = loginForm.handleSubmit(async (v) => {
    setError(null);
    try {
      const step = await login(v.login.trim(), v.password);
      if (step.kind === 'otp') {
        setOtp({ challengeId: step.challengeId, sentTo: step.sentTo });
      } else {
        navigate(from, { replace: true });
      }
    } catch (e) {
      setError(errorMessage(e));
    }
  });

  const onOtp = otpForm.handleSubmit(async (v) => {
    if (!otp) return;
    setError(null);
    try {
      await verifyOtp(otp.challengeId, v.code.trim());
      navigate(from, { replace: true });
    } catch (e) {
      setError(errorMessage(e));
    }
  });

  return (
    <Box sx={{ minHeight: '100vh', display: 'grid', placeItems: 'center', bgcolor: 'background.default', p: 2 }}>
      <Paper sx={{ p: 4, width: '100%', maxWidth: 400 }}>
        <Typography variant="h5" component="h1" color="primary" gutterBottom>
          Bhairavi Investor&apos;s
        </Typography>
        {endedReason && !error && (
          <Alert severity="info" sx={{ mb: 2 }}>
            {endedReason}
          </Alert>
        )}
        {error && (
          <Alert severity="error" sx={{ mb: 2 }} role="alert">
            {error}
          </Alert>
        )}
        {!otp ? (
          <form onSubmit={onLogin} noValidate>
            <Stack spacing={2}>
              <Typography variant="body2" color="text.secondary">
                Log in with your mobile number or email.
              </Typography>
              <TextField
                label="Mobile or email"
                autoComplete="username"
                autoFocus
                {...loginForm.register('login')}
                error={Boolean(loginForm.formState.errors.login)}
                helperText={loginForm.formState.errors.login?.message}
              />
              <TextField
                label="Password"
                type="password"
                autoComplete="current-password"
                {...loginForm.register('password')}
                error={Boolean(loginForm.formState.errors.password)}
                helperText={loginForm.formState.errors.password?.message}
              />
              <Button type="submit" variant="contained" disabled={loginForm.formState.isSubmitting}>
                Log in
              </Button>
            </Stack>
          </form>
        ) : (
          <form onSubmit={onOtp} noValidate>
            <Stack spacing={2}>
              <Typography variant="body2">
                This is a new device. We sent a 6-digit code to <strong>{otp.sentTo}</strong>. It is valid for 5
                minutes.
              </Typography>
              <TextField
                label="Code"
                autoComplete="one-time-code"
                autoFocus
                slotProps={{ htmlInput: { inputMode: 'numeric', maxLength: 6 } }}
                {...otpForm.register('code')}
                error={Boolean(otpForm.formState.errors.code)}
                helperText={otpForm.formState.errors.code?.message}
              />
              <Button type="submit" variant="contained" disabled={otpForm.formState.isSubmitting}>
                Verify
              </Button>
              <Link
                component="button"
                type="button"
                variant="body2"
                onClick={() => {
                  setOtp(null);
                  setError(null);
                  otpForm.reset();
                }}
              >
                Back to login
              </Link>
            </Stack>
          </form>
        )}
      </Paper>
    </Box>
  );
}
