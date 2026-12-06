/**
 * Random RFC 4122 version-4 UUID.
 *
 * `crypto.randomUUID()` exists only in secure contexts (HTTPS or localhost). The web app is also opened
 * over plain HTTP on the LAN during development (e.g. from a phone), so fall back to
 * `crypto.getRandomValues()`, which is available in every context and is equally strong.
 */
export function randomUuid(): string {
  if (typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40; // version 4
  bytes[8] = (bytes[8] & 0x3f) | 0x80; // variant 10xx
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
