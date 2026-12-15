import { Box, Button, Chip, Paper, Stack, Typography } from '@mui/material';
import { useNavigate } from 'react-router';

import { dueText, PRIORITY_LABEL, slaColor, STATUS_LABEL, type Action, type Task } from './api';

const BAR = { success: 'success.main', warning: 'warning.main', error: 'error.main', default: 'grey.400' } as const;
const TIME_WORD = { success: 'On time', warning: 'Time almost over', error: 'Late', default: '' } as const;

/** One to-do as a card: colour bar, title, when it is due, who, and the next step as big buttons. */
export function TaskCard({ task, onAction, showAssignee }: { task: Task; onAction(t: Task, a: Action): void; showAssignee?: boolean }) {
  const navigate = useNavigate();
  const color = slaColor(task);
  return (
    <Paper
      variant="outlined"
      sx={{ display: 'flex', overflow: 'hidden', cursor: 'pointer', '&:hover': { boxShadow: 2 } }}
      onClick={() => navigate(`/tasks/${task.id}`)}
      aria-label={`To-do ${task.title}`}
    >
      <Box sx={{ width: 8, flexShrink: 0, bgcolor: BAR[color] }} />
      <Box sx={{ p: 1.5, flex: 1, minWidth: 0 }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap', rowGap: 0.5 }}>
          <Typography variant="subtitle1" sx={{ fontWeight: 600, flex: 1, minWidth: 160 }}>
            {task.title}
          </Typography>
          {task.priority === 'HIGH' && <Chip size="small" color="error" variant="outlined" label={PRIORITY_LABEL.HIGH} />}
          {color !== 'default' && <Chip size="small" color={color} label={TIME_WORD[color]} />}
          {color === 'default' && <Chip size="small" label={STATUS_LABEL[task.status!]} />}
        </Stack>
        <Typography variant="body2" sx={{ mt: 0.5 }}>
          Finish by: <strong>{dueText(task.dueAt)}</strong>
          {task.status === 'IN_PROGRESS' && ' · Working on it'}
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {showAssignee ? `For: ${task.assignee?.name ?? ''}` : task.assigner ? `From: ${task.assigner.name}` : 'Made by the app'}
          {task.type ? ` · ${task.type.name}` : ''}
          {task.outsideOffice ? ' · Outside office' : ''}
        </Typography>
        {(task.canWork || task.canCheck) && (
          <Stack direction="row" spacing={1} sx={{ mt: 1, flexWrap: 'wrap', rowGap: 1 }} onClick={(e) => e.stopPropagation()}>
            {task.canWork && task.status === 'TODO' && (
              <Button size="small" variant="outlined" onClick={() => onAction(task, 'start')}>
                Start
              </Button>
            )}
            {task.canWork && (
              <Button size="small" variant="contained" color="success" onClick={() => onAction(task, 'done')}>
                Done
              </Button>
            )}
            {task.canWork && (
              <Button size="small" color="inherit" onClick={() => onAction(task, 'cant-do')}>
                Can't do
              </Button>
            )}
            {task.canCheck && task.status !== 'CLOSED' && (
              <Button size="small" variant="contained" color="success" onClick={() => onAction(task, 'accept')}>
                Accept
              </Button>
            )}
            {task.canCheck && (
              <Button size="small" variant="outlined" color="warning" onClick={() => onAction(task, 'reopen')}>
                Send back
              </Button>
            )}
          </Stack>
        )}
      </Box>
    </Paper>
  );
}
