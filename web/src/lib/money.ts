/** Money on screen is rupees; the API uses paise (₹1 = 100 paise) and basis points (2 % = 200). */

const INR = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 2 });

/** 100000000 → "₹10,00,000.00" (Indian grouping). */
export function formatRupees(paise?: number | null): string {
  return paise == null ? '' : INR.format(paise / 100);
}

/** "10,00,000.50" or "1000000.5" → 100000050; null when not a valid amount with at most 2 decimals. */
export function rupeesToPaise(text: string): number | null {
  const clean = text.replace(/[,\s₹]/g, '');
  if (!/^\d+(\.\d{1,2})?$/.test(clean)) return null;
  const [whole, frac = ''] = clean.split('.');
  return Number(whole) * 100 + Number(frac.padEnd(2, '0'));
}

/** 100000050 → "1000000.5" for an input field (no grouping, so it stays editable). */
export function paiseToInput(paise?: number | null): string {
  if (paise == null) return '';
  const r = paise / 100;
  return Number.isInteger(r) ? String(r) : r.toFixed(2);
}

/** "2" or "1.75" (% ) → 200 / 175 basis points; null when invalid or more than 2 decimals. */
export function percentToBp(text: string): number | null {
  const clean = text.trim();
  if (!/^\d+(\.\d{1,2})?$/.test(clean)) return null;
  return Math.round(Number(clean) * 100);
}

export function bpToPercent(bp?: number | null): string {
  return bp == null ? '' : String(bp / 100);
}
