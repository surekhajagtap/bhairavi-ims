import { describe, expect, it } from 'vitest';

import { bpToPercent, formatRupees, paiseToInput, percentToBp, rupeesToPaise } from './money';

describe('money on screen', () => {
  it('formats paise as rupees in the Indian system', () => {
    expect(formatRupees(100_000_000)).toBe('₹10,00,000.00');
    expect(formatRupees(2_000_000)).toBe('₹20,000.00');
    expect(formatRupees(null)).toBe('');
  });

  it('reads typed rupees as paise exactly', () => {
    expect(rupeesToPaise('10,00,000')).toBe(100_000_000);
    expect(rupeesToPaise('1250.5')).toBe(125_050);
    expect(rupeesToPaise('0.01')).toBe(1);
    expect(rupeesToPaise('10.005')).toBeNull();
    expect(rupeesToPaise('abc')).toBeNull();
    expect(paiseToInput(125_050)).toBe('1250.50');
    expect(paiseToInput(100_000_000)).toBe('1000000');
  });

  it('converts percent to basis points', () => {
    expect(percentToBp('2')).toBe(200);
    expect(percentToBp('1.75')).toBe(175);
    expect(percentToBp('1.755')).toBeNull();
    expect(bpToPercent(150)).toBe('1.5');
  });
});
