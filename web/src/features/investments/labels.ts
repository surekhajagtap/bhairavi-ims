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

/** "30 days (1 month)" style notice text. */
export function noticeText(days?: number | null): string {
  if (!days) return 'no notice period set';
  const months = days % 30 === 0 ? days / 30 : null;
  return `${days} days${months ? ` (${months} month${months === 1 ? '' : 's'})` : ''}`;
}

/**
 * How long the money stays, in one plain sentence (shown under the choice, in the preview and on the investment page).
 * Dates and amounts are already formatted by the caller.
 */
export function tenureSentence(o: {
  type?: string;
  tenureType?: string;
  noticeDays?: number | null;
  tenureMonths?: number | null;
  frequency: string;
  principal: string;
  maturityAmount?: string;
  maturityDate?: string;
}): string {
  if (o.type === 'FIXED') {
    return `One payment${o.maturityAmount ? ` of ${o.maturityAmount}` : ''}${o.maturityDate ? ` on ${o.maturityDate}` : ''}${o.tenureMonths ? `, after ${o.tenureMonths} months` : ''}. No returns in between.`;
  }
  if (o.tenureType === 'FIXED_MONTHS') {
    return `Returns ${o.frequency}${o.tenureMonths ? ` for ${o.tenureMonths} months` : ''}; ${o.principal} principal returned${o.maturityDate ? ` on ${o.maturityDate}` : ' at the end'}.`;
  }
  return `Returns ${o.frequency} until the investor asks for the money back, with ${noticeText(o.noticeDays)} notice.`;
}
