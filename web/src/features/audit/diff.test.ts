import { describe, expect, it } from 'vitest';

import { changes, show } from './diff';

describe('audit diff', () => {
  it('lists only changed fields', () => {
    expect(changes({ name: 'A', mobile: '1' }, { name: 'B', mobile: '1' })).toEqual([{ field: 'name', before: 'A', after: 'B' }]);
  });

  it('handles create and delete', () => {
    expect(changes(null, { name: 'A' })).toEqual([{ field: 'name', before: undefined, after: 'A' }]);
    expect(changes({ name: 'A' }, null)).toEqual([{ field: 'name', before: 'A', after: undefined }]);
  });

  it('compares nested values by content', () => {
    expect(changes({ off: [7] }, { off: [7] })).toEqual([]);
    expect(show(['SUNDAY'])).toBe('["SUNDAY"]');
    expect(show(null)).toBe('–');
  });
});
