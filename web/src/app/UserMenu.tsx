import LogoutIcon from '@mui/icons-material/Logout';
import { Avatar, Box, Divider, IconButton, ListItemIcon, Menu, MenuItem, Typography } from '@mui/material';
import { useState } from 'react';

import { ROLE_LABELS } from '../lib/format';
import { useAuth } from './auth';

/** "Daulat Shewale" → "DS". */
function initials(name: string): string {
  const words = name.trim().split(/\s+/).filter(Boolean);
  const picked = words.length > 1 ? [words[0], words[words.length - 1]] : words;
  return picked.map((w) => w[0].toUpperCase()).join('');
}

/** The round button at the end of the top bar: who is logged in, and Log out. */
export function UserMenu() {
  const { me, logout } = useAuth();
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const name = me?.name ?? '';
  return (
    <>
      <IconButton
        aria-label={`My account, ${name}`}
        aria-haspopup="menu"
        aria-expanded={Boolean(anchor)}
        onClick={(e) => setAnchor(e.currentTarget)}
        sx={{ p: 0.5 }}
      >
        <Avatar sx={{ width: 36, height: 36, fontSize: 15, fontWeight: 600, bgcolor: 'var(--bh-action)', color: 'var(--bh-on-action)' }}>
          {initials(name)}
        </Avatar>
      </IconButton>
      <Menu
        open={Boolean(anchor)}
        anchorEl={anchor}
        onClose={() => setAnchor(null)}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
        transformOrigin={{ vertical: 'top', horizontal: 'right' }}
      >
        <Box role="presentation" sx={{ px: 2, py: 1, minWidth: 200 }}>
          <Typography sx={{ fontWeight: 600 }}>{name}</Typography>
          <Typography variant="body2" color="text.secondary">
            {ROLE_LABELS[me?.role ?? ''] ?? me?.role}
          </Typography>
        </Box>
        <Divider />
        <MenuItem autoFocus onClick={() => void logout()} sx={{ minHeight: 44 }}>
          <ListItemIcon>
            <LogoutIcon fontSize="small" />
          </ListItemIcon>
          Log out
        </MenuItem>
      </Menu>
    </>
  );
}
