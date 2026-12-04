import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';

import type { GridRow } from './api';
import { PermissionGrid } from './PermissionGrid';
import type { Selection } from './rights';

const rows: GridRow[] = [
  { code: 'INVESTOR:VIEW', module: 'Investors', label: 'See investors', scoped: true, maxScope: 'TEAM', defaultOn: true },
  { code: 'INVESTOR:CREATE', module: 'Investors', label: 'Create investors', scoped: false, maxScope: 'ALL', defaultOn: false },
  { code: 'TASK:VIEW', module: 'To-dos', label: 'See to-dos', scoped: true, maxScope: 'OWN', defaultOn: true },
];

function Harness({ onChange, readOnly }: { onChange(s: Selection): void; readOnly?: boolean }) {
  const [value, setValue] = useState<Selection>({});
  return (
    <PermissionGrid
      rows={rows}
      value={value}
      readOnly={readOnly}
      onChange={(s) => {
        setValue(s);
        onChange(s);
      }}
    />
  );
}

describe('PermissionGrid (AUTH-03)', () => {
  it('ticks a right at the widest scope the role allows and limits the scope choices', async () => {
    const onChange = vi.fn();
    const user = userEvent.setup();
    render(<Harness onChange={onChange} />);

    await user.click(screen.getByRole('checkbox', { name: 'See investors' }));
    expect(onChange).toHaveBeenLastCalledWith({ 'INVESTOR:VIEW': 'TEAM' });

    await user.click(screen.getByRole('combobox', { name: 'See investors records' }));
    const options = within(screen.getByRole('listbox')).getAllByRole('option').map((o) => o.textContent);
    expect(options).toEqual(['Own', 'Team']);
    await user.click(screen.getByRole('option', { name: 'Own' }));
    expect(onChange).toHaveBeenLastCalledWith({ 'INVESTOR:VIEW': 'OWN' });
  });

  it('ticks a whole module, applies role defaults, and clears', async () => {
    const onChange = vi.fn();
    const user = userEvent.setup();
    render(<Harness onChange={onChange} />);

    await user.click(screen.getByRole('checkbox', { name: 'All Investors rights' }));
    expect(onChange).toHaveBeenLastCalledWith({ 'INVESTOR:VIEW': 'TEAM', 'INVESTOR:CREATE': 'ALL' });

    await user.click(screen.getByRole('button', { name: 'Role defaults' }));
    expect(onChange).toHaveBeenLastCalledWith({ 'INVESTOR:VIEW': 'TEAM', 'TASK:VIEW': 'OWN' });

    await user.click(screen.getByRole('button', { name: 'Clear all' }));
    expect(onChange).toHaveBeenLastCalledWith({});
  });

  it('is read-only when the viewer may not set rights', () => {
    render(<Harness onChange={vi.fn()} readOnly />);
    expect(screen.getByRole('checkbox', { name: 'See investors' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Tick all' })).not.toBeInTheDocument();
  });
});
