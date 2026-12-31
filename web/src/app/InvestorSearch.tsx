import SearchIcon from '@mui/icons-material/Search';
import { Box, InputBase } from '@mui/material';
import { useState } from 'react';
import { useNavigate } from 'react-router';

import { useAuth } from './auth';

/** Quick search in the top bar. It opens the Investors list, which searches within the user's own rights. */
export function InvestorSearch({ onSearch }: { onSearch?(): void }) {
  const { can } = useAuth();
  const navigate = useNavigate();
  const [text, setText] = useState('');
  if (!can('INVESTOR:VIEW')) return null;
  return (
    <Box
      component="form"
      role="search"
      onSubmit={(e) => {
        e.preventDefault();
        const q = text.trim();
        if (!q) return;
        setText('');
        onSearch?.();
        navigate(`/investors?q=${encodeURIComponent(q)}`);
      }}
      sx={{
        display: 'flex',
        alignItems: 'center',
        gap: 1.25,
        height: 40,
        px: 2,
        flex: '0 1 270px',
        minWidth: 160,
        borderRadius: 'var(--bh-radius-button)',
        bgcolor: 'var(--bh-brand-hover)',
        color: 'var(--bh-on-brand-soft)',
        '&:focus-within': { outline: '3px solid var(--bh-action)' },
      }}
    >
      <SearchIcon aria-hidden sx={{ fontSize: 20 }} />
      <InputBase
        type="search"
        value={text}
        onChange={(e) => setText(e.target.value)}
        placeholder="Search investors"
        inputProps={{ 'aria-label': 'Search investors by name, customer number or mobile', maxLength: 100 }}
        sx={{ flex: 1, fontSize: 14, color: 'var(--bh-on-brand)', '& input::placeholder': { color: 'var(--bh-on-brand-soft)', opacity: 1 } }}
      />
    </Box>
  );
}
