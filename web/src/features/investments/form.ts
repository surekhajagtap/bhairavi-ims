import dayjs from 'dayjs';
import { z } from 'zod';

import { bpToPercent, paiseToInput, percentToBp, rupeesToPaise } from '../../lib/money';
import type { Investment, InvestmentRequest, Terms } from './api';

/** Everything the investment form holds, as typed (strings), before conversion to paise / basis points. */
export type InvestmentForm = {
  investorId: string;
  type: 'MONTHLY' | 'FIXED';
  investDate: string;
  amount: string;
  mode: 'CASH' | 'CHEQUE' | 'UPI' | 'NEFT' | 'PHONEPE';
  rate: string;
  rateBasis: 'PER_MONTH' | 'PER_YEAR';
  frequency: 'MONTHLY' | 'QUARTERLY' | 'YEARLY' | 'TWO_YEARLY' | 'CUSTOM';
  customEvery: string;
  customUnit: 'DAYS' | 'MONTHS';
  /** '' = automatic (the investment date's day). */
  payoutDay: string;
  /** '' = automatic (same day, one period later). */
  firstPayoutDate: string;
  tenureType: 'OPEN' | 'FIXED_MONTHS';
  noticeDays: string;
  tenureMonths: string;
  /** Fixed term: maturity amount typed directly ('' = calculate from the rate). */
  maturityAmount: string;
  payoutMode: '' | 'CASH' | 'CHEQUE' | 'UPI' | 'NEFT' | 'PHONEPE';
  remarks: string;
  /** '' = none chosen. Issued and locked when the investment is activated (INVT-05). */
  securityChequeId: string;
};

export function emptyForm(investorId = ''): InvestmentForm {
  return {
    investorId,
    type: 'MONTHLY',
    investDate: dayjs().format('YYYY-MM-DD'),
    amount: '',
    mode: 'NEFT',
    rate: '',
    rateBasis: 'PER_MONTH',
    frequency: 'MONTHLY',
    customEvery: '',
    customUnit: 'MONTHS',
    payoutDay: '',
    firstPayoutDate: '',
    tenureType: 'OPEN',
    noticeDays: '30', // pre-filled like the client's notes ("one month's notice"); can be changed
    tenureMonths: '',
    maturityAmount: '',
    payoutMode: 'PHONEPE',
    remarks: '',
    securityChequeId: '',
  };
}

export function formFromInvestment(i: Investment): InvestmentForm {
  const s = (n?: number | null) => (n == null ? '' : String(n));
  return {
    investorId: i.investor?.id ?? '',
    type: i.type ?? 'MONTHLY',
    investDate: i.investDate ?? '',
    amount: paiseToInput(i.amount),
    mode: i.mode ?? 'NEFT',
    rate: bpToPercent(i.rateBp),
    rateBasis: i.rateBasis ?? 'PER_MONTH',
    frequency: i.frequency ?? 'MONTHLY',
    customEvery: s(i.customEvery),
    customUnit: i.customUnit ?? 'MONTHS',
    payoutDay: s(i.payoutDay),
    firstPayoutDate: i.firstPayoutDate ?? '',
    tenureType: i.tenureType ?? 'OPEN',
    noticeDays: s(i.noticeDays),
    tenureMonths: s(i.tenureMonths),
    maturityAmount: i.type === 'FIXED' ? paiseToInput(i.maturityAmount) : '',
    payoutMode: i.payoutMode ?? '',
    remarks: i.remarks ?? '',
    securityChequeId: i.securityCheque?.id ?? '',
  };
}

const int = (s: string) => (s.trim() === '' ? undefined : Number(s));

/** Terms for the calculation, or null while the minimum (amount, date, and rate or maturity) is not entered yet. */
export function toTerms(v: InvestmentForm): Terms | null {
  const amount = rupeesToPaise(v.amount);
  const rateBp = v.rate.trim() === '' ? undefined : (percentToBp(v.rate) ?? undefined);
  if (!amount || !v.investDate) return null;
  if (v.type === 'FIXED') {
    const maturity = v.maturityAmount.trim() === '' ? undefined : (rupeesToPaise(v.maturityAmount) ?? undefined);
    if (!int(v.tenureMonths) || (maturity === undefined && rateBp === undefined)) return null;
    return {
      type: 'FIXED',
      amount,
      investDate: v.investDate,
      tenureType: 'FIXED_MONTHS',
      tenureMonths: int(v.tenureMonths),
      maturityAmount: maturity,
      rateBp,
      rateBasis: rateBp ? v.rateBasis : undefined,
    };
  }
  if (!rateBp) return null;
  if (v.frequency === 'CUSTOM' && !int(v.customEvery)) return null;
  if (v.tenureType === 'FIXED_MONTHS' && !int(v.tenureMonths)) return null;
  return {
    type: 'MONTHLY',
    amount,
    rateBp,
    rateBasis: v.rateBasis,
    frequency: v.frequency,
    customEvery: v.frequency === 'CUSTOM' ? int(v.customEvery) : undefined,
    customUnit: v.frequency === 'CUSTOM' ? v.customUnit : undefined,
    payoutDay: v.frequency === 'CUSTOM' && v.customUnit === 'DAYS' ? undefined : int(v.payoutDay),
    investDate: v.investDate,
    firstPayoutDate: v.firstPayoutDate || undefined,
    tenureType: v.tenureType,
    noticeDays: v.tenureType === 'OPEN' ? int(v.noticeDays) : undefined,
    tenureMonths: v.tenureType === 'FIXED_MONTHS' ? int(v.tenureMonths) : undefined,
  };
}

export function toRequest(v: InvestmentForm, terms: Terms): InvestmentRequest {
  return {
    investorId: v.investorId,
    terms,
    mode: v.mode,
    payoutMode: v.type === 'MONTHLY' && v.payoutMode ? v.payoutMode : undefined,
    remarks: v.remarks.trim() || undefined,
    securityChequeId: v.securityChequeId || undefined,
  };
}

const wholeNumber = (min: number, max: number, message: string) =>
  z.string().trim().refine((s) => s === '' || (/^\d+$/.test(s) && Number(s) >= min && Number(s) <= max), message);

/** Checks shown next to the fields before saving; the server checks the terms again. */
export const investmentSchema = z
  .object({
    investorId: z.string().min(1, 'Choose the investor'),
    type: z.enum(['MONTHLY', 'FIXED']),
    investDate: z.string().min(1, 'Enter the investment date'),
    amount: z.string().refine((s) => (rupeesToPaise(s) ?? 0) > 0, 'Enter the amount in rupees, e.g. 1000000'),
    mode: z.enum(['CASH', 'CHEQUE', 'UPI', 'NEFT', 'PHONEPE']),
    rate: z.string().refine((s) => s.trim() === '' || (percentToBp(s) ?? 0) > 0, 'Enter the rate in %, e.g. 2 or 1.5'),
    rateBasis: z.enum(['PER_MONTH', 'PER_YEAR']),
    frequency: z.enum(['MONTHLY', 'QUARTERLY', 'YEARLY', 'TWO_YEARLY', 'CUSTOM']),
    customEvery: wholeNumber(1, 3650, 'Enter a whole number'),
    customUnit: z.enum(['DAYS', 'MONTHS']),
    payoutDay: wholeNumber(1, 31, 'A day from 1 to 31'),
    firstPayoutDate: z.string(),
    tenureType: z.enum(['OPEN', 'FIXED_MONTHS']),
    noticeDays: wholeNumber(0, 3650, 'Enter the number of days'),
    tenureMonths: wholeNumber(1, 600, 'Months from 1 to 600'),
    maturityAmount: z.string().refine((s) => s.trim() === '' || (rupeesToPaise(s) ?? 0) > 0, 'Enter the amount in rupees'),
    payoutMode: z.enum(['', 'CASH', 'CHEQUE', 'UPI', 'NEFT', 'PHONEPE']),
    remarks: z.string().max(2000),
    securityChequeId: z.string(),
  })
  .superRefine((v, ctx) => {
    if (v.type === 'MONTHLY' && v.rate.trim() === '') {
      ctx.addIssue({ code: 'custom', path: ['rate'], message: 'Enter the rate in %, e.g. 2' });
    }
    if (v.type === 'MONTHLY' && v.frequency === 'CUSTOM' && v.customEvery.trim() === '') {
      ctx.addIssue({ code: 'custom', path: ['customEvery'], message: 'Every how many?' });
    }
    if ((v.type === 'FIXED' || v.tenureType === 'FIXED_MONTHS') && v.tenureMonths.trim() === '') {
      ctx.addIssue({ code: 'custom', path: ['tenureMonths'], message: 'Enter the tenure in months' });
    }
    if (v.type === 'FIXED' && v.maturityAmount.trim() === '' && v.rate.trim() === '') {
      ctx.addIssue({ code: 'custom', path: ['maturityAmount'], message: 'Enter the maturity amount, or a rate' });
    }
  });
