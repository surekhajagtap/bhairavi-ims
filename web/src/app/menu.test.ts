import { describe, expect, it } from 'vitest';

import { buildMenu, isCurrent } from './menu';

const m = (...keys: string[]) => keys.map((key) => ({ key, label: key }));
const shape = (keys: string[]) =>
  buildMenu(m(...keys)).map((e) => (e.kind === 'link' ? e.item.key : { [e.label]: e.items.map((i) => i.key) }));

describe('top bar menu (AUTH-02)', () => {
  it('groups all twelve screens into six entries', () => {
    expect(
      shape(['home', 'investors', 'investments', 'payouts', 'cheques', 'tasks', 'attendance', 'employees', 'users', 'reports', 'settings', 'audit']),
    ).toEqual([
      'home',
      { Investing: ['investors', 'investments', 'payouts'] },
      'cheques',
      { Team: ['tasks', 'attendance', 'employees'] },
      'reports',
      { Admin: ['users', 'settings', 'audit'] },
    ]);
  });

  it('never shows a screen the server did not send, and drops empty submenus', () => {
    expect(shape(['home', 'tasks', 'attendance'])).toEqual(['home', { Team: ['tasks', 'attendance'] }]);
  });

  it('shows a submenu with one screen as a direct link', () => {
    expect(shape(['home', 'investors'])).toEqual(['home', 'investors']);
  });

  it('ignores a menu key this version has no screen for', () => {
    expect(shape(['home', 'wallet'])).toEqual(['home']);
  });

  it('marks detail pages as part of their menu', () => {
    expect(isCurrent('investors', '/investors/123')).toBe(true);
    expect(isCurrent('home', '/investors')).toBe(false);
  });
});
