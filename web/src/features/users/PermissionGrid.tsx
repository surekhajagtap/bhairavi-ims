import {
  Box,
  Button,
  Checkbox,
  MenuItem,
  Select,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';

import type { GridRow } from './api';
import { everything, groupByModule, roleDefaults, scopesUpTo, type Scope, type Selection } from './rights';

const SCOPE_LABELS: Record<Scope, string> = { OWN: 'Own', TEAM: 'Team', ALL: 'All' };

/**
 * AUTH-03 rights grid: one checkbox per right, grouped by module, with a data-scope choice (own / team / all)
 * limited to what the role allows.
 */
export function PermissionGrid(props: {
  rows: GridRow[];
  value: Selection;
  onChange(next: Selection): void;
  readOnly?: boolean;
}) {
  const { rows, value, onChange, readOnly } = props;

  const toggle = (row: GridRow, on: boolean) => {
    const next = { ...value };
    if (on) next[row.code!] = row.maxScope ?? 'ALL';
    else delete next[row.code!];
    onChange(next);
  };

  const toggleModule = (moduleRows: GridRow[], on: boolean) => {
    const next = { ...value };
    for (const r of moduleRows) {
      if (on) next[r.code!] ??= r.maxScope ?? 'ALL';
      else delete next[r.code!];
    }
    onChange(next);
  };

  return (
    <Box>
      {!readOnly && (
        <Box sx={{ display: 'flex', gap: 1, mb: 1, flexWrap: 'wrap' }}>
          <Button size="small" onClick={() => onChange(roleDefaults(rows))}>
            Role defaults
          </Button>
          <Button size="small" onClick={() => onChange(everything(rows))}>
            Tick all
          </Button>
          <Button size="small" onClick={() => onChange({})}>
            Clear all
          </Button>
        </Box>
      )}
      <Table size="small" aria-label="Rights">
        <TableHead>
          <TableRow>
            <TableCell padding="checkbox" />
            <TableCell>Right</TableCell>
            <TableCell sx={{ width: 140 }}>Records</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {groupByModule(rows).map(([module, moduleRows]) => {
            const ticked = moduleRows.filter((r) => value[r.code!]).length;
            return [
              <TableRow key={module} sx={{ bgcolor: 'action.hover' }}>
                <TableCell padding="checkbox">
                  <Checkbox
                    size="small"
                    checked={ticked === moduleRows.length}
                    indeterminate={ticked > 0 && ticked < moduleRows.length}
                    disabled={readOnly}
                    onChange={(e) => toggleModule(moduleRows, e.target.checked)}
                    slotProps={{ input: { 'aria-label': `All ${module} rights` } }}
                  />
                </TableCell>
                <TableCell colSpan={2}>
                  <Typography variant="subtitle2">{module}</Typography>
                </TableCell>
              </TableRow>,
              ...moduleRows.map((row) => {
                const scope = value[row.code!];
                return (
                  <TableRow key={row.code}>
                    <TableCell padding="checkbox">
                      <Checkbox
                        size="small"
                        checked={Boolean(scope)}
                        disabled={readOnly}
                        onChange={(e) => toggle(row, e.target.checked)}
                        slotProps={{ input: { 'aria-label': row.label } }}
                      />
                    </TableCell>
                    <TableCell>
                      {row.label}
                      <Typography component="span" variant="caption" color="text.secondary" sx={{ ml: 1 }}>
                        {row.code}
                      </Typography>
                    </TableCell>
                    <TableCell>
                      {row.scoped && scope ? (
                        <Select
                          size="small"
                          value={scope}
                          disabled={readOnly}
                          onChange={(e) => onChange({ ...value, [row.code!]: e.target.value as Scope })}
                          inputProps={{ 'aria-label': `${row.label} records` }}
                          sx={{ minWidth: 100 }}
                        >
                          {scopesUpTo(row.maxScope).map((s) => (
                            <MenuItem key={s} value={s}>
                              {SCOPE_LABELS[s]}
                            </MenuItem>
                          ))}
                        </Select>
                      ) : null}
                    </TableCell>
                  </TableRow>
                );
              }),
            ];
          })}
        </TableBody>
      </Table>
    </Box>
  );
}
