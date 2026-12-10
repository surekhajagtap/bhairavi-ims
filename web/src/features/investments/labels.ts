import type { ChipProps } from '@mui/material';

/** Plain-language labels for investment codes (shown to non-technical staff). */
export const STATUS: Record<string, { label: string; color: ChipProps['color'] }> = {
  DRAFT: { label: 'Draft', color: 'default' },
  PENDING_APPROVAL: { label: 'Waiting for approval', color: 'warning' },
  ACTIVE: { label: 'Active', color: 'success' },
  NOTICE_GIVEN: { label: 'Notice given', color: 'info' },
  MATURED: { label: 'Matured', color: 'default' },
  CANCELLED: { label: 'Cancelled', color: 'error' },
};

export const TYPE: Record<string, string> = { MONTHLY: 'Monthly return', FIXED: 'Fixed term' };

export const MODE: Record<string, string> = { CASH: 'Cash', CHEQUE: 'Cheque', UPI: 'UPI', NEFT: 'NEFT / bank transfer', PHONEPE: 'PhonePe' };

export const FREQUENCY: Record<string, string> = {
  MONTHLY: 'Every month',
  QUARTERLY: 'Every 3 months',
  YEARLY: 'Every year',
  TWO_YEARLY: 'Every 2 years',
  CUSTOM: 'Custom',
};

export const BASIS: Record<string, string> = { PER_MONTH: 'per month', PER_YEAR: 'per year' };

/** "every month", "every 45 days" … for summaries. */
export function frequencyText(frequency?: string, every?: number, unit?: string): string {
  if (frequency === 'CUSTOM') return `every ${every} ${unit === 'DAYS' ? 'days' : 'months'}`;
  return (FREQUENCY[frequency ?? ''] ?? '').toLowerCase();
}
