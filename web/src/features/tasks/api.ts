import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import dayjs from 'dayjs';

import { api, unwrap, uploadFile, type Schemas } from '../../api/client';
import { IST } from '../../lib/format';

export type Task = Schemas['TaskResponse'];
export type TaskType = Schemas['TypeResponse'];
export type Person = Schemas['Person'];
export type View = 'TODAY' | 'LATER' | 'LATE' | 'GIVEN' | 'FINISHED' | 'ALL';
export type NewTask = Schemas['CreateRequest'];

export const STATUS_LABEL: Record<string, string> = {
  TODO: 'Not started',
  IN_PROGRESS: 'Working on it',
  DONE: 'Done – waiting for check',
  CANT_DO: "Could not do",
  CLOSED: 'Finished',
};

export const PRIORITY_LABEL: Record<string, string> = { LOW: 'Low', NORMAL: 'Normal', HIGH: 'Urgent' };

export function useTasks(view: View, enabled = true) {
  return useQuery({
    queryKey: ['tasks', view],
    queryFn: () => unwrap(api.GET('/api/v1/tasks', { params: { query: { view, size: 200 } as never } })),
    refetchInterval: 60_000,
    enabled,
  });
}

export function useTask(id: string) {
  return useQuery({ queryKey: ['tasks', 'one', id], queryFn: () => unwrap(api.GET('/api/v1/tasks/{id}', { params: { path: { id } } })) });
}

export function useTaskTypes() {
  return useQuery({ queryKey: ['task-types'], queryFn: () => unwrap(api.GET('/api/v1/task-types')), staleTime: 300_000 });
}

export function usePeople(enabled = true) {
  return useQuery({ queryKey: ['tasks', 'people'], queryFn: () => unwrap(api.GET('/api/v1/tasks/people')), enabled });
}

export function useCreateTask() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: NewTask) => unwrap(api.POST('/api/v1/tasks', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['tasks'] }),
  });
}

export type Action = 'start' | 'done' | 'cant-do' | 'accept' | 'reopen';

export function useTaskAction() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, action, text, photo }: { id: string; action: Action; text?: string; photo?: File | null }) => {
      const path = { params: { path: { id } } };
      const run = async () => {
        if (photo) await uploadFile(photo, { path: `/api/v1/tasks/${id}/files`, fields: { kind: 'PHOTO' } });
        switch (action) {
          case 'start':
            return unwrap(api.POST('/api/v1/tasks/{id}/start', path));
          case 'done':
            return unwrap(api.POST('/api/v1/tasks/{id}/done', { ...path, body: { remark: text } }));
          case 'cant-do':
            return unwrap(api.POST('/api/v1/tasks/{id}/cant-do', { ...path, body: { reason: text } }));
          case 'accept':
            return unwrap(api.POST('/api/v1/tasks/{id}/accept', path));
          case 'reopen':
            return unwrap(api.POST('/api/v1/tasks/{id}/reopen', { ...path, body: { reason: text } }));
        }
      };
      return run();
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['tasks'] }),
  });
}

export function useTick() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, itemId, done }: { id: string; itemId: string; done: boolean }) =>
      unwrap(api.PATCH('/api/v1/tasks/{id}/checklist/{itemId}', { params: { path: { id, itemId } }, body: { done } })),
    onSuccess: (data) => qc.setQueryData(['tasks', 'one', data.id], data),
  });
}

/** "Today, 10:30 am", "Tomorrow, 9:00 am" or "Sat 9 Jan, 10:30 am" in IST. */
export function dueText(iso?: string): string {
  if (!iso) return '';
  const t = dayjs(iso).tz(IST);
  const today = dayjs().tz(IST).startOf('day');
  const day = t.startOf('day');
  const time = t.format('h:mm a');
  if (day.isSame(today)) return `Today, ${time}`;
  if (day.isSame(today.add(1, 'day'))) return `Tomorrow, ${time}`;
  if (day.isSame(today.subtract(1, 'day'))) return `Yesterday, ${time}`;
  return `${t.format('ddd D MMM')}, ${time}`;
}

/** Time colour for the card: green, amber (80 % used) or red (late), from the server. */
export function slaColor(t: Task): 'success' | 'warning' | 'error' | 'default' {
  if (t.status !== 'TODO' && t.status !== 'IN_PROGRESS') return 'default';
  return t.slaState === 'RED' ? 'error' : t.slaState === 'AMBER' ? 'warning' : 'success';
}

export function hoursText(min?: number): string {
  if (!min) return '';
  const h = min / 60;
  return `${Number.isInteger(h) ? h : h.toFixed(1)} hour${h === 1 ? '' : 's'}`;
}
