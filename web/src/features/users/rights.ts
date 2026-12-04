import type { GridRow, PermissionItem } from './api';

export type Scope = 'OWN' | 'TEAM' | 'ALL';
/** code → scope for each ticked right; unticked rights are absent. */
export type Selection = Record<string, Scope>;

const ORDER: Scope[] = ['OWN', 'TEAM', 'ALL'];

/** Scopes a role may give for a right, narrowest first (mirrors DataScope.covers on the server). */
export function scopesUpTo(max: Scope | undefined): Scope[] {
  const limit = ORDER.indexOf(max ?? 'ALL');
  return ORDER.slice(0, limit + 1);
}

/** What the user currently holds, as shown in the grid. */
export function selectionFromRows(rows: GridRow[]): Selection {
  const result: Selection = {};
  for (const r of rows) {
    if (r.granted && r.code) result[r.code] = r.scope ?? r.maxScope ?? 'ALL';
  }
  return result;
}

/** The role's default ticks, each at the widest scope the role allows (AUTH-03). */
export function roleDefaults(rows: GridRow[]): Selection {
  const result: Selection = {};
  for (const r of rows) {
    if (r.defaultOn && r.code) result[r.code] = r.maxScope ?? 'ALL';
  }
  return result;
}

export function everything(rows: GridRow[]): Selection {
  const result: Selection = {};
  for (const r of rows) {
    if (r.code) result[r.code] = r.maxScope ?? 'ALL';
  }
  return result;
}

export function toRequest(rows: GridRow[], selection: Selection): PermissionItem[] {
  return rows
    .filter((r) => r.code && selection[r.code])
    .map((r) => ({ code: r.code!, scope: r.scoped ? selection[r.code!] : undefined }));
}

export function groupByModule(rows: GridRow[]): [string, GridRow[]][] {
  const groups = new Map<string, GridRow[]>();
  for (const r of rows) {
    const key = r.module ?? 'Other';
    groups.set(key, [...(groups.get(key) ?? []), r]);
  }
  return [...groups.entries()];
}

export function sameSelection(a: Selection, b: Selection): boolean {
  const ka = Object.keys(a);
  return ka.length === Object.keys(b).length && ka.every((k) => a[k] === b[k]);
}
