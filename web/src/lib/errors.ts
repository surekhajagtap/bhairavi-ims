import { ApiError } from '@bhairavi/api-client';

/** Friendly text for known error codes; falls back to the server's own detail message. */
const MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'Wrong mobile/email or password.',
  USER_INACTIVE: 'This account has been deactivated. Please contact the owner.',
  TOO_MANY_ATTEMPTS: 'Too many attempts. Please wait 15 minutes and try again.',
  OTP_INVALID: 'That code is not correct.',
  OTP_EXPIRED: 'That code has expired. Please log in again to get a new one.',
  FORBIDDEN: 'You do not have the right to do this.',
  HTTP_403: 'You do not have the right to do this.',
  SECURITY_CHEQUE_REQUIRED: 'Choose the security cheque first. Open "Edit draft" and pick an unused cheque.',
  NAME_MR_INVALID: 'Type the Marathi name in Marathi letters, e.g. सुरेखा जगताप.',
  INVESTOR_NOT_FOUND: 'Investor not found, or not in your list.',
  INVESTOR_DOC_TYPE_INVALID: 'Choose a document type.',
  FILE_TOO_LARGE: 'Files can be at most 5 MB.',
  FILE_TYPE_NOT_ALLOWED: 'Only PDF, JPG and PNG files are allowed.',
};

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.problem.fieldErrors?.length) {
      return error.problem.fieldErrors.map((f) => `${f.field}: ${f.message}`).join('; ');
    }
    return MESSAGES[error.code] ?? error.problem.detail ?? error.problem.title ?? error.code;
  }
  if (error instanceof Error) {
    return error.message === 'Failed to fetch' ? 'Cannot reach the server. Check that the backend is running.' : error.message;
  }
  return 'Something went wrong.';
}
