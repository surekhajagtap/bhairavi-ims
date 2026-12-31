import NotificationsIcon from '@mui/icons-material/NotificationsOutlined';
import {
  Badge,
  Box,
  Button,
  Divider,
  IconButton,
  List,
  ListItemButton,
  ListItemText,
  Popover,
  Tooltip,
  Typography,
} from '@mui/material';
import { useState } from 'react';
import { useNavigate } from 'react-router';

import { useAuth } from '../../app/auth';
import { formatDateTime } from '../../lib/format';
import { AlertContent } from './AlertContent';
import { useAlerts, useMarkRead, useUnreadCount, type Alert } from './api';

/** NTF-01: the bell in the top bar – unread count, the latest alerts, a click opens the item. */
export function AlertBell() {
  const { can } = useAuth();
  const allowed = can('NOTIFICATION:VIEW');
  const navigate = useNavigate();
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const unread = useUnreadCount(allowed);
  const list = useAlerts(allowed && Boolean(anchor), 10);
  const markRead = useMarkRead();
  if (!allowed) return null;
  const count = unread.data?.unread ?? 0;

  const open = (a: Alert) => {
    setAnchor(null);
    if (!a.readAt) markRead.mutate([a.id!]);
    if (a.deepLink) navigate(a.deepLink);
  };

  return (
    <>
      <Tooltip title={count ? `${count} new alert${count === 1 ? '' : 's'}` : 'Alerts'}>
        <IconButton color="inherit" aria-label={`Alerts, ${count} new`} onClick={(e) => setAnchor(e.currentTarget)}>
          <Badge color="secondary" badgeContent={count} max={99}>
            <NotificationsIcon />
          </Badge>
        </IconButton>
      </Tooltip>
      <Popover
        open={Boolean(anchor)}
        anchorEl={anchor}
        onClose={() => setAnchor(null)}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
        transformOrigin={{ vertical: 'top', horizontal: 'right' }}
        slotProps={{ paper: { sx: { width: { xs: '92vw', sm: 380 }, maxHeight: 480 } } }}
      >
        <Box sx={{ display: 'flex', alignItems: 'center', px: 2, py: 1 }}>
          <Typography variant="subtitle1" sx={{ flex: 1 }}>
            Alerts
          </Typography>
          {count > 0 && (
            <Button size="small" onClick={() => markRead.mutate([])}>
              Mark all read
            </Button>
          )}
        </Box>
        <Divider />
        {(list.data?.items ?? []).length === 0 ? (
          <Typography color="text.secondary" sx={{ p: 2 }}>
            {list.isPending ? 'Loading…' : 'No alerts yet.'}
          </Typography>
        ) : (
          <List dense disablePadding>
            {list.data!.items!.map((a) => (
              <ListItemButton key={a.id} onClick={() => open(a)} sx={{ bgcolor: a.readAt ? undefined : 'action.hover', alignItems: 'flex-start' }}>
                <ListItemText
                  primary={
                    <Typography variant="body2" sx={{ fontWeight: a.readAt ? 400 : 600, color: a.critical ? 'error.main' : undefined }}>
                      {a.title}
                    </Typography>
                  }
                  secondary={
                    <>
                      <AlertContent alert={a} compact />
                      <Typography component="span" variant="caption" color="text.secondary">
                        {formatDateTime(a.createdAt)}
                      </Typography>
                    </>
                  }
                />
              </ListItemButton>
            ))}
          </List>
        )}
        <Divider />
        <Box sx={{ p: 1, textAlign: 'center' }}>
          <Button size="small" onClick={() => { setAnchor(null); navigate('/alerts'); }}>
            All alerts and settings
          </Button>
        </Box>
      </Popover>
    </>
  );
}
