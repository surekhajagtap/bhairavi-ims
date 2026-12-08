import { Link as MuiLink } from '@mui/material';
import { Link } from 'react-router';

import type { Duplicate } from './api';

const ON: Record<string, string> = { MOBILE: 'same mobile', PAN: 'same PAN' };

/** Investors that may be the same person (INVR-02). */
export function DuplicateList({ duplicates }: { duplicates: Duplicate[] }) {
  return (
    <ul style={{ margin: '4px 0' }}>
      {duplicates.map((d) => (
        <li key={d.id}>
          <MuiLink component={Link} to={`/investors/${d.id}`} target="_blank">
            {d.customerNo} · {d.nameEn}
          </MuiLink>{' '}
          ({(d.matchedOn ?? []).map((m) => ON[m] ?? m).join(', ')})
        </li>
      ))}
    </ul>
  );
}
