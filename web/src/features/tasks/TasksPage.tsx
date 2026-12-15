import { Badge, Button, Stack, Tab, Tabs, Typography } from '@mui/material';
import { useState } from 'react';
import { useSearchParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { errorMessage } from '../../lib/errors';
import { ActionDialog } from './ActionDialog';
import { useTaskAction, useTasks, type Action, type Task, type View } from './api';
import { NewTaskDialog } from './NewTaskDialog';
import { TaskCard } from './TaskCard';

const TABS: { key: View; label: string; empty: string }[] = [
  { key: 'TODAY', label: 'Today', empty: 'Nothing to do today. Well done!' },
  { key: 'LATER', label: 'Later', empty: 'Nothing planned for later.' },
  { key: 'LATE', label: 'Late', empty: 'Nothing is late.' },
  { key: 'GIVEN', label: 'Given by me', empty: 'You have not given any to-dos to others.' },
  { key: 'FINISHED', label: 'Finished', empty: 'Nothing finished yet.' },
];

/** The to-do board (TASK-01..03, 06, 09): today's work first, late work stays on it until done. */
export function TasksPage() {
  const { can } = useAuth();
  const notify = useNotify();
  const [params, setParams] = useSearchParams();
  const view = (TABS.find((t) => t.key === params.get('tab'))?.key ?? 'TODAY') as View;
  const list = useTasks(view);
  const today = useTasks('TODAY', view !== 'TODAY');
  const late = useTasks('LATE', view !== 'LATE');
  const given = useTasks('GIVEN', view !== 'GIVEN');
  const run = useTaskAction();
  const [creating, setCreating] = useState(false);
  const [acting, setActing] = useState<{ task: Task; action: Action } | null>(null);
  const rows = list.data?.content ?? [];
  const tab = TABS.find((t) => t.key === view)!;

  const count = (k: View) => {
    const data = k === view ? list.data : k === 'TODAY' ? today.data : k === 'LATE' ? late.data : k === 'GIVEN' ? given.data : undefined;
    if (!data) return 0;
    return k === 'GIVEN' ? (data.content ?? []).filter((t) => t.status === 'DONE' || t.status === 'CANT_DO').length : (data.totalElements ?? 0);
  };

  const onAction = (task: Task, action: Action) => {
    if (action === 'start') {
      run.mutate({ id: task.id!, action }, { onSuccess: () => notify('Started.'), onError: (e) => notify(errorMessage(e), 'error') });
    } else {
      setActing({ task, action });
    }
  };

  return (
    <>
      <PageHeader
        title="To-dos"
        subtitle="Green = on time, orange = time almost over, red = late. Time counts only in office hours."
        actions={
          (can('TASK:CREATE') || can('TASK:ASSIGN')) && (
            <Button variant="contained" onClick={() => setCreating(true)}>
              New to-do
            </Button>
          )
        }
      />
      <Tabs value={view} onChange={(_, v: View) => setParams({ tab: v })} variant="scrollable" sx={{ mb: 2 }}>
        {TABS.map((t) => {
          const n = t.key === 'TODAY' || t.key === 'LATE' || t.key === 'GIVEN' ? count(t.key) : 0;
          const label = t.key === 'GIVEN' && n > 0 ? `${t.label} (${n} to check)` : t.label;
          return (
            <Tab
              key={t.key}
              value={t.key}
              label={n > 0 && t.key !== 'GIVEN' ? <Badge color={t.key === 'LATE' ? 'error' : 'primary'} badgeContent={n} sx={{ pr: 1.5 }}>{label}</Badge> : label}
            />
          );
        })}
      </Tabs>
      {list.error && <ErrorAlert error={list.error} />}
      {!list.isPending && rows.length === 0 && <Typography color="text.secondary">{tab.empty}</Typography>}
      <Stack spacing={1.5}>
        {rows.map((t) => (
          <TaskCard key={t.id} task={t} onAction={onAction} showAssignee={view === 'GIVEN' || view === 'LATE' || view === 'FINISHED'} />
        ))}
      </Stack>
      {creating && <NewTaskDialog onClose={() => setCreating(false)} />}
      {acting && <ActionDialog task={acting.task} action={acting.action} onClose={() => setActing(null)} />}
    </>
  );
}
