import { describe, expect, it } from 'vitest';

import type { GridRow } from './api';
import { everything, groupByModule, roleDefaults, sameSelection, scopesUpTo, selectionFromRows, toRequest } from './rights';

const rows: GridRow[] = [
  { code: 'INVESTOR:VIEW', module: 'Investors', label: 'See investors', scoped: true, maxScope: 'TEAM', defaultOn: true, granted: true, scope: 'OWN' },
  { code: 'INVESTOR:CREATE', module: 'Investors', label: 'Create investors', scoped: false, maxScope: 'ALL', defaultOn: false, granted: false },
  { code: 'TASK:VIEW', module: 'To-dos', label: 'See to-dos', scoped: true, maxScope: 'OWN', defaultOn: true, granted: false },
];

describe('rights helpers', () => {
  it('limits scopes to the role maximum', () => {
    expect(scopesUpTo('OWN')).toEqual(['OWN']);
    expect(scopesUpTo('TEAM')).toEqual(['OWN', 'TEAM']);
    expect(scopesUpTo('ALL')).toEqual(['OWN', 'TEAM', 'ALL']);
  });

  it('reads the held rights', () => {
    expect(selectionFromRows(rows)).toEqual({ 'INVESTOR:VIEW': 'OWN' });
  });

  it('ticks role defaults at the widest allowed scope', () => {
    expect(roleDefaults(rows)).toEqual({ 'INVESTOR:VIEW': 'TEAM', 'TASK:VIEW': 'OWN' });
    expect(Object.keys(everything(rows))).toHaveLength(3);
  });

  it('sends scope only for scoped rights', () => {
    expect(toRequest(rows, { 'INVESTOR:VIEW': 'TEAM', 'INVESTOR:CREATE': 'ALL' })).toEqual([
      { code: 'INVESTOR:VIEW', scope: 'TEAM' },
      { code: 'INVESTOR:CREATE', scope: undefined },
    ]);
  });

  it('groups by module in catalogue order', () => {
    expect(groupByModule(rows).map(([m, r]) => [m, r.length])).toEqual([
      ['Investors', 2],
      ['To-dos', 1],
    ]);
  });

  it('compares selections', () => {
    expect(sameSelection({ a: 'ALL' }, { a: 'ALL' })).toBe(true);
    expect(sameSelection({ a: 'ALL' }, { a: 'OWN' })).toBe(false);
    expect(sameSelection({ a: 'ALL' }, {})).toBe(false);
  });
});
