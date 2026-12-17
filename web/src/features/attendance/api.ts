import { useQuery } from '@tanstack/react-query';
import dayjs from 'dayjs';

import { api, unwrap, type Schemas } from '../../api/client';
import { IST } from '../../lib/format';

export type Board = Schemas['BoardResponse'];
export type BoardRow = Schemas['BoardRowResponse'];
export type MonthRow = Schemas['MonthRow'];
export type Day = Schemas['AttendanceResponse'];

export function useBoard(date: string) {
  return useQuery({
    queryKey: ['attendance', 'board', date],
    queryFn: () => unwrap(api.GET('/api/v1/attendance/board', { params: { query: { date } } })),
    refetchInterval: 60_000,
  });
}

export function useMonthReport(month: string) {
  return useQuery({
    queryKey: ['attendance', 'report', month],
    queryFn: () => unwrap(api.GET('/api/v1/attendance/report', { params: { query: { month } as never } })),
  });
}

export function usePersonMonth(userId: string | null, month: string) {
  return useQuery({
    queryKey: ['attendance', 'person', userId, month],
    queryFn: () => unwrap(api.GET('/api/v1/attendance', { params: { query: { month, userId: userId! } as never } })),
    enabled: !!userId,
  });
}

export const STATE: Record<string, { label: string; color: 'success' | 'warning' | 'info' | 'default' | 'error' }> = {
  IN_OFFICE: { label: 'In office', color: 'success' },
  LATE: { label: 'Late', color: 'warning' },
  OUT_ON_DUTY: { label: 'Out on duty', color: 'info' },
  NOT_IN: { label: 'Not in yet', color: 'default' },
  ABSENT: { label: 'Absent', color: 'error' },
  OFF: { label: 'Off', color: 'default' },
};

export const DAY_STATUS: Record<string, string> = { PRESENT: 'Present', LATE: 'Late', OUT_ON_DUTY: 'Out on duty', ABSENT: 'Absent' };

export const time = (iso?: string) => (iso ? dayjs(iso).tz(IST).format('h:mm a') : '');

/** 645 → "10 h 45 min". */
export function hours(min?: number | null): string {
  if (min == null) return '';
  const h = Math.floor(min / 60);
  const m = min % 60;
  return h ? `${h} h ${m} min` : `${m} min`;
}

export const todayIst = () => dayjs().tz(IST).format('YYYY-MM-DD');
export const thisMonth = () => dayjs().tz(IST).format('YYYY-MM');
