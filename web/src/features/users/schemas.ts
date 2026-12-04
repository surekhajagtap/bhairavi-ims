import { z } from 'zod';

import type { Role } from './api';

/** Mirrors the server's mobile rule (Mobiles.normalize): 10 digits starting 6–9, optional +91 or 0. */
export function isIndianMobile(value: string): boolean {
  const digits = value.replace(/\D/g, '');
  const ten = digits.length === 12 && digits.startsWith('91') ? digits.slice(2) : digits.length === 11 && digits.startsWith('0') ? digits.slice(1) : digits;
  return /^[6-9]\d{9}$/.test(ten);
}

const profile = {
  name: z.string().trim().min(1, 'Enter the name').max(120),
  mobile: z.string().trim().refine(isIndianMobile, 'Enter a 10-digit mobile number'),
  email: z.string().trim().min(1, 'Enter the email (login codes are sent here)').email('Enter a valid email').max(254),
  reportsTo: z.string().optional(),
};

export const profileSchema = z.object(profile);
export type ProfileForm = z.infer<typeof profileSchema>;

export const createUserSchema = z.object({
  ...profile,
  role: z.enum(['SUPER_ADMIN', 'ADMIN', 'MANAGER', 'EMPLOYEE']),
  password: z.string().min(8, 'At least 8 characters').max(200),
});
export type CreateUserForm = z.infer<typeof createUserSchema>;

/** Roles the current user may create or manage (mirrors Role.canManage on the server). */
export function manageableRoles(myRole: string | undefined): Role[] {
  switch (myRole) {
    case 'SUPER_ADMIN':
      return ['ADMIN', 'MANAGER', 'EMPLOYEE'];
    case 'ADMIN':
      return ['MANAGER', 'EMPLOYEE'];
    default:
      return [];
  }
}
