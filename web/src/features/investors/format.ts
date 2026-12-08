/** Aadhaar as typed → digits in groups of four: "123456789012" → "1234 5678 9012". */
export function formatAadhaar(value: string): string {
  const digits = value.replace(/\D/g, '').slice(0, 12);
  return digits.replace(/(\d{4})(?=\d)/g, '$1 ');
}

/** PAN / IFSC are upper case. */
export function upper(value: string): string {
  return value.toUpperCase();
}
