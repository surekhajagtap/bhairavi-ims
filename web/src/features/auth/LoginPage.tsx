import { zodResolver } from '@hookform/resolvers/zod';
import { Alert, Box, Button, InputAdornment, Stack, TextField, Typography } from '@mui/material';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Navigate, useLocation, useNavigate } from 'react-router';
import { z } from 'zod';

import { useAuth } from '../../app/auth';
import { errorMessage } from '../../lib/errors';
import { MarigoldArt } from './MarigoldArt';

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
  const [showPassword, setShowPassword] = useState(false);

  const loginForm = useForm<LoginForm>({ resolver: zodResolver(loginSchema), defaultValues: { login: '', password: '' } });
  const otpForm = useForm<OtpForm>({ resolver: zodResolver(otpSchema), defaultValues: { code: '' } });

  if (status === 'authenticated') return <Navigate to={from} replace />;

  const onLogin = loginForm.handleSubmit(async (v) => {
    setError(null);
    setShowPassword(false);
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
    <Box sx={{ minHeight: '100vh', display: 'flex', flexDirection: { xs: 'column', md: 'row' } }}>
      <Box
        sx={{
          position: 'relative',
          overflow: 'hidden',
          flex: { xs: '0 0 240px', md: '1 1 50%' },
          bgcolor: 'var(--bh-brand)',
          color: 'var(--bh-on-brand)',
        }}
      >
        <MarigoldArt />
        <Box sx={{ position: 'relative', p: { xs: 3, md: 6 } }}>
          <Typography component="p" sx={{ fontSize: { xs: 26, md: 34 }, fontWeight: 500, lineHeight: 1.1, letterSpacing: '-0.02em' }}>
            Bhairavi Investor’s
          </Typography>
          <Typography component="p" sx={{ fontSize: 18, mt: 1, color: 'var(--bh-action)' }}>
            Investor management
          </Typography>
        </Box>
      </Box>
      <Box component="main" sx={{ flex: { xs: '1 0 auto', md: '1 1 50%' }, display: 'grid', placeItems: 'center', px: 3, py: 5 }}>
        <Box sx={{ width: '100%', maxWidth: 380 }}>
          <Typography variant="h4" component="h1" sx={{ mb: 2.5 }}>
            {otp ? 'Check your email' : 'Log in'}
          </Typography>
          {endedReason && !error && (
            <Alert severity="info" sx={{ mb: 2.5 }}>
              {endedReason}
            </Alert>
          )}
          {error && (
            <Alert severity="error" sx={{ mb: 2.5 }} role="alert">
              {error}
            </Alert>
          )}
          {!otp ? (
            <form onSubmit={onLogin} noValidate>
              <Stack spacing={2.5}>
                <TextField
                  label="Mobile number or email"
                  autoComplete="username"
                  autoFocus
                  slotProps={{ htmlInput: { autoCapitalize: 'none', spellCheck: false } }}
                  {...loginForm.register('login')}
                  error={Boolean(loginForm.formState.errors.login)}
                  helperText={loginForm.formState.errors.login?.message}
                />
                <TextField
                  label="Password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  slotProps={{
                    htmlInput: { autoCapitalize: 'none', spellCheck: false },
                    input: {
                      endAdornment: (
                        <InputAdornment position="end">
                          <Button size="small" type="button" aria-pressed={showPassword} onClick={() => setShowPassword((s) => !s)}>
                            {showPassword ? 'Hide' : 'Show'}
                          </Button>
                        </InputAdornment>
                      ),
                    },
                  }}
                  {...loginForm.register('password')}
                  error={Boolean(loginForm.formState.errors.password)}
                  helperText={loginForm.formState.errors.password?.message}
                />
                <Button type="submit" variant="contained" disabled={loginForm.formState.isSubmitting}>
                  Log in
                </Button>
                <Typography variant="body2" color="text.secondary">
                  Forgot your password? Ask the Super Admin.
                </Typography>
              </Stack>
            </form>
          ) : (
            <form onSubmit={onOtp} noValidate>
              <Stack spacing={2.5}>
                <Typography color="text.secondary">
                  This device is new, so we sent a 6-digit code to <strong>{otp.sentTo}</strong>. It is valid for 5 minutes.
                </Typography>
                <TextField
                  label="Code"
                  autoComplete="one-time-code"
                  autoFocus
                  slotProps={{ htmlInput: { inputMode: 'numeric', maxLength: 6, style: { fontSize: 24, letterSpacing: '0.3em' } } }}
                  {...otpForm.register('code')}
                  error={Boolean(otpForm.formState.errors.code)}
                  helperText={otpForm.formState.errors.code?.message}
                />
                <Button type="submit" variant="contained" disabled={otpForm.formState.isSubmitting}>
                  Verify
                </Button>
                <Button
                  type="button"
                  variant="outlined"
                  onClick={() => {
                    setOtp(null);
                    setError(null);
                    otpForm.reset();
                    loginForm.resetField('password');
                  }}
                >
                  Back
                </Button>
              </Stack>
            </form>
          )}
        </Box>
      </Box>
    </Box>
  );
}
