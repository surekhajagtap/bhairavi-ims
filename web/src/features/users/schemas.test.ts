import { describe, expect, it } from 'vitest';

import { createUserSchema, isIndianMobile, manageableRoles } from './schemas';

describe('user form rules', () => {
  it('accepts Indian mobile formats the server accepts', () => {
    expect(isIndianMobile('9800000001')).toBe(true);
    expect(isIndianMobile('+91 98000 00001')).toBe(true);
    expect(isIndianMobile('09800000001')).toBe(true);
    expect(isIndianMobile('5800000001')).toBe(false);
    expect(isIndianMobile('98000')).toBe(false);
  });

  it('requires email and an 8-character password', () => {
    const result = createUserSchema.safeParse({ name: 'A', mobile: '9800000002', email: '', role: 'EMPLOYEE', password: 'short' });
    expect(result.success).toBe(false);
    const fields = result.error!.issues.map((i) => i.path[0]);
    expect(fields).toContain('email');
    expect(fields).toContain('password');
  });

  it('only the owner manages admins', () => {
    expect(manageableRoles('SUPER_ADMIN')).toEqual(['ADMIN', 'MANAGER', 'EMPLOYEE']);
    expect(manageableRoles('ADMIN')).toEqual(['MANAGER', 'EMPLOYEE']);
    expect(manageableRoles('MANAGER')).toEqual([]);
  });
});
