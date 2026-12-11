import { Box, Typography } from '@mui/material';
import type { MouseEvent } from 'react';

import { formatRupees } from '../../lib/money';
import type { Alert } from './api';

/**
 * The words of an alert for office staff: the message, then one item per line (investor in bold, a small detail
 * under it, the amount on the right) and the total. Same content as the email.
 */
export function AlertContent({ alert, compact, onLine }: { alert: Alert; compact?: boolean; onLine?: (link: string) => void }) {
  const lines = alert.lines ?? [];
  const message = alert.message ?? (lines.length ? null : alert.body);
  const size = compact ? 'caption' : 'body2';
  return (
    <Box component="span" sx={{ display: 'block', mt: 0.25 }}>
      {message && (
        <Typography component="span" variant={size} sx={{ display: 'block', color: 'text.primary' }}>
          {message}
        </Typography>
      )}
      {lines.length > 0 && (
        <Box component="span" sx={{ display: 'block', mt: 0.5 }} aria-label="Items">
          {lines.map((l, i) => (
            <Box
              component="span"
              key={i}
              role={onLine && l.link ? 'link' : undefined}
              tabIndex={onLine && l.link ? 0 : undefined}
              onClick={
                onLine && l.link
                  ? (e: MouseEvent) => {
                      e.stopPropagation();
                      onLine(l.link!);
                    }
                  : undefined
              }
              sx={{
                display: 'flex',
                gap: 1,
                alignItems: 'baseline',
                py: 0.5,
                borderTop: i === 0 ? 'none' : '1px solid',
                borderColor: 'divider',
                cursor: onLine && l.link ? 'pointer' : undefined,
              }}
            >
              <Box component="span" sx={{ flex: 1, minWidth: 0 }}>
                <Typography component="span" variant={size} sx={{ display: 'block', fontWeight: 600, color: 'text.primary' }}>
                  {l.who}
                </Typography>
                {l.detail && (
                  <Typography component="span" variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                    {l.detail}
                  </Typography>
                )}
              </Box>
              {l.amountPaise != null && (
                <Typography component="span" variant={size} sx={{ fontWeight: 600, whiteSpace: 'nowrap', color: 'text.primary' }}>
                  {formatRupees(l.amountPaise)}
                </Typography>
              )}
            </Box>
          ))}
          {alert.totalPaise != null && lines.length > 1 && (
            <Box component="span" sx={{ display: 'flex', py: 0.5, borderTop: '2px solid', borderColor: 'divider' }}>
              <Typography component="span" variant={size} sx={{ flex: 1, color: 'text.primary' }}>
                Total
              </Typography>
              <Typography component="span" variant={size} sx={{ fontWeight: 700, whiteSpace: 'nowrap', color: 'text.primary' }}>
                {formatRupees(alert.totalPaise)}
              </Typography>
            </Box>
          )}
        </Box>
      )}
    </Box>
  );
}
