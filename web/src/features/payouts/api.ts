import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, type Schemas } from '../../api/client';

export type Payout = Schemas['PayoutResponse'];
export type PaidMode = NonNullable<Payout['paidMode']>;
export type View = 'TODAY' | 'WEEK' | 'MONTH' | 'OVERDUE' | 'ALL';

export const PAID_MODE: Record<PaidMode, string> = {
  PHONEPE: 'PhonePe',
  UPI: 'UPI',
  NEFT: 'NEFT / bank transfer',
  CHEQUE: 'Cheque',
  CASH: 'Cash',
};

export function usePayouts(
  view: View,
  filter: { investorId?: string; investmentId?: string },
  page: number,
  size: number,
  enabled = true,
) {
  return useQuery({
    queryKey: ['payouts', view, filter, page, size],
    queryFn: () =>
      unwrap(api.GET('/api/v1/payouts', { params: { query: { due: view, ...filter, page, size } as never } })),
    placeholderData: keepPreviousData,
    enabled,
  });
}

export function useMarkPaid() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: string; body: Schemas['PaidRequest'] }) =>
      unwrap(api.POST('/api/v1/payouts/{id}/paid', { params: { path: { id } }, body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payouts'] }),
  });
}
