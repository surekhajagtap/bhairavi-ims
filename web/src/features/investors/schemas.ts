import { z } from 'zod';

import { isIndianMobile } from '../users/schemas';
import type { Investor, InvestorRequest } from './api';

// Mirrors InvestorRules on the server; the server checks again and has the final word.
/** Devanagari only (with spaces, . ' -), as on the server: the Marathi name is printed on the note. */
export const isMarathi = (v: string) => /^(?:[\u0900-\u097F .'-]|\u200C|\u200D)+$/u.test(v) && /[\u0900-\u097F]/.test(v);
const digits = (v: string) => v.replace(/[\s-]/g, '');
const optional = (test: (v: string) => boolean, message: string) =>
  z.string().trim().refine((v) => v === '' || test(v), message);

const nominee = z.object({
  name: z.string().trim().min(1, 'Enter the nominee name').max(160),
  relation: z.string().trim().min(1, 'Enter the relation').max(60),
  mobile: optional(isIndianMobile, 'Enter a 10-digit mobile number'),
  sharePercent: z.number({ error: 'Enter the share %' }).int('Whole number').min(1, '1 to 100').max(100, '1 to 100'),
});

export const investorSchema = z
  .object({
    nameEn: z.string().trim().min(1, 'Enter the name').max(160),
    nameMr: z
      .string()
      .trim()
      .max(160)
      .refine((v) => v === '' || isMarathi(v), 'Type the name in Marathi letters, e.g. सुरेखा जगताप'),
    mobile: z.string().trim().refine(isIndianMobile, 'Enter a 10-digit mobile number'),
    email: optional((v) => z.email().safeParse(v).success, 'Enter a valid email'),
    address: z.string().trim().max(1000),
    dob: z.string(),
    anniversary: z.string(),
    aadhaar: optional((v) => /^\d{12}$/.test(digits(v)), 'Aadhaar must be 12 digits'),
    pan: optional((v) => /^[A-Z]{5}\d{4}[A-Z]$/.test(digits(v).toUpperCase()), 'PAN must look like ABCDE1234F'),
    bankAccount: optional((v) => /^\d{9,18}$/.test(digits(v)), '9 to 18 digits'),
    ifsc: optional((v) => /^[A-Z]{4}0[A-Z0-9]{6}$/.test(v.toUpperCase()), 'IFSC must look like SBIN0001234'),
    upiId: optional((v) => /^[A-Za-z0-9._-]{2,256}@[A-Za-z]{2,64}$/.test(v), 'UPI id must look like name@bank'),
    nominees: z.array(nominee).max(10),
  })
  .refine((v) => v.nominees.length === 0 || v.nominees.reduce((t, n) => t + Number(n.sharePercent), 0) === 100, {
    message: 'Nominee shares must add up to 100 %',
    path: ['nominees'],
  });

export type InvestorForm = z.input<typeof investorSchema>;

export const emptyInvestor: InvestorForm = {
  nameEn: '',
  nameMr: '',
  mobile: '',
  email: '',
  address: '',
  dob: '',
  anniversary: '',
  aadhaar: '',
  pan: '',
  bankAccount: '',
  ifsc: '',
  upiId: '',
  nominees: [],
};

/**
 * Form values for an existing investor. Aadhaar / PAN / account number start filled only when the user may see
 * them in full; otherwise they start blank and blank means "keep the stored value".
 */
export function formFromInvestor(i: Investor): InvestorForm {
  const pii = i.piiVisible ? (v?: string) => v ?? '' : () => '';
  return {
    nameEn: i.nameEn ?? '',
    nameMr: i.nameMr ?? '',
    mobile: i.mobile ?? '',
    email: i.email ?? '',
    address: i.address ?? '',
    dob: i.dob ?? '',
    anniversary: i.anniversary ?? '',
    aadhaar: pii(i.aadhaar),
    pan: pii(i.pan),
    bankAccount: pii(i.bankAccount),
    ifsc: i.ifsc ?? '',
    upiId: i.upiId ?? '',
    nominees: (i.nominees ?? []).map((n) => ({
      name: n.name,
      relation: n.relation,
      mobile: n.mobile ?? '',
      sharePercent: n.sharePercent ?? 0,
    })),
  };
}

/**
 * Request body. On edit by a user who sees PII masked, a blank Aadhaar / PAN / account number is left out so the
 * server keeps it; a user who sees it in full sends blank to clear it.
 */
export function toRequest(v: InvestorForm, mode: { editing: boolean; piiVisible: boolean }): InvestorRequest {
  const text = (s: string) => (s.trim() === '' ? undefined : s.trim());
  const pii = (s: string) => {
    const t = s.trim();
    if (t !== '') return t;
    return mode.editing && mode.piiVisible ? '' : undefined;
  };
  return {
    nameEn: v.nameEn.trim(),
    nameMr: text(v.nameMr),
    mobile: v.mobile.trim(),
    email: text(v.email),
    address: text(v.address),
    dob: text(v.dob),
    anniversary: text(v.anniversary),
    aadhaar: pii(v.aadhaar),
    pan: pii(v.pan),
    bankAccount: pii(v.bankAccount),
    ifsc: text(v.ifsc),
    upiId: text(v.upiId),
    nominees: v.nominees.map((n) => ({
      name: n.name.trim(),
      relation: n.relation.trim(),
      mobile: text(n.mobile),
      sharePercent: Number(n.sharePercent),
    })),
  };
}
