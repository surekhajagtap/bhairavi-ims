import { describe, expect, it } from 'vitest';

import { formatAadhaar, upper } from './format';
import { isMarathi } from './schemas';

describe('investor input formatting', () => {
  it('groups Aadhaar digits in fours as typed and drops anything else', () => {
    expect(formatAadhaar('123456789012')).toBe('1234 5678 9012');
    expect(formatAadhaar('12345')).toBe('1234 5');
    expect(formatAadhaar('1234-5678 9012 99')).toBe('1234 5678 9012');
    expect(formatAadhaar('')).toBe('');
  });

  it('upper-cases PAN and IFSC', () => {
    expect(upper('abcde1234f')).toBe('ABCDE1234F');
  });

  it('accepts only Marathi letters in the Marathi name', () => {
    expect(isMarathi('सुरेखा जगताप')).toBe(true);
    expect(isMarathi('डॉ. रमेश पाटील')).toBe(true);
    expect(isMarathi('Surekha Jagtap')).toBe(false);
    expect(isMarathi('सुरेखा Jagtap')).toBe(false);
    expect(isMarathi('...')).toBe(false);
  });
});
