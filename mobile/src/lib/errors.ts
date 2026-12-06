import { ApiError } from '@bhairavi/api-client';

const MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'Wrong mobile/email or password.',
  USER_INACTIVE: 'This account has been deactivated. Please contact the office.',
  TOO_MANY_ATTEMPTS: 'Too many attempts. Please wait 15 minutes and try again.',
  OTP_INVALID: 'That code is not correct.',
  OTP_EXPIRED: 'That code has expired. Please log in again to get a new one.',
};

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return MESSAGES[error.code] ?? error.problem.detail ?? error.problem.title ?? error.code;
  }
  if (error instanceof TypeError) {
    return 'Cannot reach the server. Check the Wi-Fi and that the office server is running.';
  }
  return error instanceof Error ? error.message : 'Something went wrong.';
}
