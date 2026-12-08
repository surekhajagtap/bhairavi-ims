import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, type Schemas } from '../../api/client';

export type Investment = Schemas['InvestmentResponse'];
export type InvestmentRow = Schemas['InvestmentListItem'];
export type Terms = Schemas['TermsRequest'];
export type Preview = Schemas['PreviewResponse'];
export type InvestmentRequest = Schemas['InvestmentRequest'];
export type UpdateInvestmentRequest = Schemas['UpdateInvestmentRequest'];
export type Status = NonNullable<Investment['status']>;

const keys = {
  all: ['investments'] as const,
  list: (status: string, investorId: string, page: number, size: number) =>
    ['investments', 'list', status, investorId, page, size] as const,
  detail: (id: string) => ['investments', id] as const,
  preview: (terms: Terms | null) => ['investments', 'preview', terms] as const,
};

export function useInvestments(filter: { status?: Status; investorId?: string }, page: number, size: number, enabled = true) {
  return useQuery({
    queryKey: keys.list(filter.status ?? '', filter.investorId ?? '', page, size),
    queryFn: () =>
      unwrap(
        api.GET('/api/v1/investments', {
          params: { query: { status: filter.status, investorId: filter.investorId, page, size } as never },
        }),
      ),
    placeholderData: keepPreviousData,
    enabled,
  });
}

export function useInvestment(id: string) {
  return useQuery({
    queryKey: keys.detail(id),
    queryFn: () => unwrap(api.GET('/api/v1/investments/{id}', { params: { path: { id } } })),
    enabled: Boolean(id),
  });
}

/** Live calculation while the form is filled in; null terms = not enough entered yet. */
export function usePreview(terms: Terms | null) {
  return useQuery({
    queryKey: keys.preview(terms),
    queryFn: () => unwrap(api.POST('/api/v1/investments/preview', { body: terms! })),
    enabled: terms !== null,
    placeholderData: keepPreviousData,
    retry: false,
    staleTime: 60_000,
  });
}

function useInvalidate() {
  const qc = useQueryClient();
  return (saved: Investment) => {
    qc.setQueryData(keys.detail(saved.id!), saved);
    void qc.invalidateQueries({ queryKey: ['investments', 'list'] });
  };
}

export function useCreateInvestment() {
  const done = useInvalidate();
  return useMutation({
    mutationFn: (body: InvestmentRequest) => unwrap(api.POST('/api/v1/investments', { body })),
    onSuccess: done,
  });
}

export function useUpdateInvestment(id: string) {
  const done = useInvalidate();
  return useMutation({
    mutationFn: (body: UpdateInvestmentRequest) =>
      unwrap(api.PATCH('/api/v1/investments/{id}', { params: { path: { id } }, body })),
    onSuccess: done,
  });
}

/** Submit / activate / reject / change amount, all returning the updated investment. */
export function useInvestmentAction() {
  const done = useInvalidate();
  return useMutation({
    mutationFn: (a: { id: string; action: 'submit' | 'activate' } | { id: string; action: 'reject'; reason: string }
      | { id: string; action: 'override'; amount: number; reason: string }) => {
      const path = { params: { path: { id: a.id } } };
      switch (a.action) {
        case 'submit':
          return unwrap(api.POST('/api/v1/investments/{id}/submit', path));
        case 'activate':
          return unwrap(api.POST('/api/v1/investments/{id}/activate', path));
        case 'reject':
          return unwrap(api.POST('/api/v1/investments/{id}/reject', { ...path, body: { reason: a.reason } }));
        case 'override':
          return unwrap(
            api.PATCH('/api/v1/investments/{id}/payout-amount', { ...path, body: { amount: a.amount, reason: a.reason } }),
          );
      }
    },
    onSuccess: done,
  });
}
