import dayjs from 'dayjs';
import timezone from 'dayjs/plugin/timezone';
import utc from 'dayjs/plugin/utc';

dayjs.extend(utc);
dayjs.extend(timezone);

/** All times are stored in UTC and shown in IST (CLAUDE.md, dates and times). */
export const IST = 'Asia/Kolkata';

export function formatDateTime(iso?: string | null): string {
  return iso ? dayjs(iso).tz(IST).format('DD/MM/YYYY hh:mm A') : '';
}

/** Business dates (yyyy-MM-dd) are shown as dd/MM/yyyy, without any time-zone shift. */
export function formatDate(isoDate?: string | null): string {
  return isoDate ? dayjs(isoDate, 'YYYY-MM-DD').format('DD/MM/YYYY') : '';
}

/** "10:00:00" or "10:00" → "10:00" for <input type="time">. */
export function hhmm(time?: string | null): string {
  return time ? time.slice(0, 5) : '';
}

export const ROLE_LABELS: Record<string, string> = {
  SUPER_ADMIN: 'Super Admin',
  ADMIN: 'Admin',
  MANAGER: 'Manager',
  EMPLOYEE: 'Employee',
};
