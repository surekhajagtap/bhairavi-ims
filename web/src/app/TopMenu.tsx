import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import { Box, ButtonBase, List, ListItemButton, ListItemIcon, ListItemText, ListSubheader, Paper } from '@mui/material';
import { useEffect, useId, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router';

import { isCurrent, MENU_ROUTES, type MenuEntry, type MenuLink } from './menu';

const barItem = (current: boolean) => ({
  minHeight: 44,
  px: 1.6,
  borderRadius: 'var(--bh-radius-input)',
  font: 'inherit',
  fontSize: 15,
  whiteSpace: 'nowrap',
  color: current ? 'var(--bh-action)' : 'var(--bh-on-brand)',
  fontWeight: current ? 600 : 400,
  '&:hover, &[aria-expanded="true"]': { bgcolor: 'var(--bh-brand-hover)' },
});

function SubmenuLink({ item, onClick }: { item: MenuLink; onClick(): void }) {
  const { pathname } = useLocation();
  const current = isCurrent(item.key, pathname);
  return (
    <ListItemButton
      component={Link}
      to={MENU_ROUTES[item.key].path}
      onClick={onClick}
      selected={current}
      aria-current={current ? 'page' : undefined}
      sx={{
        minHeight: 44,
        borderRadius: 2,
        px: 1.5,
        '&:hover': { bgcolor: 'var(--bh-menu-hover)' },
        '&.Mui-selected, &.Mui-selected:hover': { bgcolor: 'var(--bh-menu-current)', '& .MuiListItemText-primary': { fontWeight: 600 } },
      }}
    >
      <ListItemIcon sx={{ minWidth: 32, color: 'inherit', '& svg': { fontSize: 20 } }}>{MENU_ROUTES[item.key].icon}</ListItemIcon>
      <ListItemText primary={item.label} />
    </ListItemButton>
  );
}

function Submenu({ label, items, open, setOpen }: { label: string; items: MenuLink[]; open: boolean; setOpen(open: boolean): void }) {
  const { pathname } = useLocation();
  const id = useId();
  const button = useRef<HTMLButtonElement>(null);
  const current = items.some((i) => isCurrent(i.key, pathname));
  return (
    <Box
      sx={{ position: 'relative' }}
      onKeyDown={(e) => {
        if (e.key === 'Escape' && open) {
          setOpen(false);
          button.current?.focus();
        }
      }}
    >
      <ButtonBase ref={button} aria-expanded={open} aria-controls={id} onClick={() => setOpen(!open)} sx={barItem(current)}>
        {label}
        <ExpandMoreIcon aria-hidden sx={{ fontSize: 18, ml: 0.5 }} />
      </ButtonBase>
      {open && (
        <Paper
          id={id}
          sx={{ position: 'absolute', top: 50, left: 0, width: 220, p: 1, border: 0, borderRadius: '14px', boxShadow: 'var(--bh-shadow)', zIndex: 1 }}
        >
          <List disablePadding>
            {items.map((item) => (
              <SubmenuLink key={item.key} item={item} onClick={() => setOpen(false)} />
            ))}
          </List>
        </Paper>
      )}
    </Box>
  );
}

/** Menu in the burgundy bar (desktop). One submenu is open at a time; a click elsewhere or Escape closes it. */
export function TopMenu({ entries }: { entries: MenuEntry[] }) {
  const { pathname } = useLocation();
  const nav = useRef<HTMLElement>(null);
  const [open, setOpen] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    const close = (e: Event) => {
      if (!nav.current?.contains(e.target as Node)) setOpen(null);
    };
    document.addEventListener('mousedown', close);
    document.addEventListener('focusin', close);
    return () => {
      document.removeEventListener('mousedown', close);
      document.removeEventListener('focusin', close);
    };
  }, [open]);

  return (
    <Box component="nav" aria-label="Main menu" ref={nav} sx={{ display: 'flex', gap: 0.25, ml: 2 }}>
      {entries.map((e) => {
        if (e.kind === 'group') {
          return (
            <Submenu key={e.label} label={e.label} items={e.items} open={open === e.label} setOpen={(o) => setOpen(o ? e.label : null)} />
          );
        }
        const current = isCurrent(e.item.key, pathname);
        return (
          <ButtonBase
            key={e.item.key}
            component={Link}
            to={MENU_ROUTES[e.item.key].path}
            aria-current={current ? 'page' : undefined}
            onClick={() => setOpen(null)}
            sx={barItem(current)}
          >
            {e.item.label}
          </ButtonBase>
        );
      })}
    </Box>
  );
}

/** The same menu for phones and narrow windows, with every group open. */
export function DrawerMenu({ entries, onNavigate }: { entries: MenuEntry[]; onNavigate(): void }) {
  return (
    <Box component="nav" aria-label="Main menu" sx={{ p: 1 }}>
      {entries.map((e) =>
        e.kind === 'link' ? (
          <List key={e.item.key} disablePadding>
            <SubmenuLink item={e.item} onClick={onNavigate} />
          </List>
        ) : (
          <List
            key={e.label}
            disablePadding
            subheader={<ListSubheader disableSticky sx={{ px: 1.5, lineHeight: '36px', color: 'text.secondary' }}>{e.label}</ListSubheader>}
          >
            {e.items.map((item) => (
              <SubmenuLink key={item.key} item={item} onClick={onNavigate} />
            ))}
          </List>
        ),
      )}
    </Box>
  );
}
