import type { ChipProps } from '@mui/material';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, type Schemas } from '../../api/client';

export type Account = Schemas['AccountResponse'];
export type Book = Schemas['BookResponse'];
export type Leaf = Schemas['LeafResponse'];
export type LeafStatus = NonNullable<Leaf['status']>;
export type Purpose = NonNullable<Leaf['purpose']>;
export type AvailableCheque = Schemas['AvailableCheque'];

/** Plain words for statuses and purposes (CHQ-03, CHQ-05). */
export const STATUS: Record<LeafStatus, { label: string; color: ChipProps['color'] }> = {
  AVAILABLE: { label: 'Unused', color: 'success' },
  ISSUED: { label: 'Issued', color: 'primary' },
  STOP_REQUIRED: { label: 'Stop required', color: 'warning' },
  STOPPED: { label: 'Stopped', color: 'error' },
  NOT_PRESENT: { label: 'Not in book', color: 'default' },
  RETURNED: { label: 'Returned', color: 'info' },
  CANCELLED: { label: 'Cancelled', color: 'default' },
};

export const PURPOSE: Record<Purpose, string> = {
  INVESTMENT_SECURITY: 'Investment security',
  LOAN_PDC: 'Loan PDC',
  LOAN_CLOSURE: 'Loan closure',
  OTHER: 'Other',
};

/** Manual status changes allowed from each status; mirrors LeafStatus.manualNext() on the server. */
export const NEXT: Partial<Record<LeafStatus, LeafStatus[]>> = {
  AVAILABLE: ['NOT_PRESENT', 'CANCELLED'],
  NOT_PRESENT: ['AVAILABLE'],
  ISSUED: ['STOP_REQUIRED', 'CANCELLED'],
  STOP_REQUIRED: ['STOPPED', 'ISSUED'],
};

const LOW = 5;
export const lowLeavesText = (b: Book) =>
  b.available === 0 ? 'No unused cheques left' : `Only ${b.available} unused cheque${b.available === 1 ? '' : 's'} left`;
export const isLow = (b: Book) => (b.available ?? 0) < LOW;

export function useAccounts(enabled = true) {
  return useQuery({ queryKey: ['bank-accounts'], queryFn: () => unwrap(api.GET('/api/v1/bank-accounts')), enabled });
}

export function useBooks(bankAccountId?: string) {
  return useQuery({
    queryKey: ['cheque-books', bankAccountId ?? ''],
    queryFn: () => unwrap(api.GET('/api/v1/cheque-books', { params: { query: { bankAccountId } } })),
  });
}

export function useLeaves(
  filter: { bookId?: string; bankAccountId?: string; status?: LeafStatus; q?: string },
  page: number,
  size: number,
) {
  return useQuery({
    queryKey: ['cheque-leaves', filter, page, size],
    queryFn: () =>
      unwrap(api.GET('/api/v1/cheque-leaves', { params: { query: { ...filter, q: filter.q || undefined, page, size } as never } })),
    placeholderData: keepPreviousData,
  });
}

/** Unused cheques for the investment form's security-cheque picker. */
export function useAvailableCheques(enabled = true) {
  return useQuery({
    queryKey: ['cheque-leaves', 'available'],
    queryFn: () => unwrap(api.GET('/api/v1/cheque-leaves/available')),
    enabled,
  });
}

function useRefresh() {
  const qc = useQueryClient();
  return () => {
    void qc.invalidateQueries({ queryKey: ['cheque-leaves'] });
    void qc.invalidateQueries({ queryKey: ['cheque-books'] });
    void qc.invalidateQueries({ queryKey: ['bank-accounts'] });
  };
}

export function useCreateAccount() {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: (body: Schemas['AccountRequest']) => unwrap(api.POST('/api/v1/bank-accounts', { body })),
    onSuccess: refresh,
  });
}

export function useUpdateAccount() {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: ({ id, body }: { id: string; body: Schemas['AccountUpdateRequest'] }) =>
      unwrap(api.PATCH('/api/v1/bank-accounts/{id}', { params: { path: { id } }, body })),
    onSuccess: refresh,
  });
}

export function useCreateBook() {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: (body: Schemas['BookRequest']) => unwrap(api.POST('/api/v1/cheque-books', { body })),
    onSuccess: refresh,
  });
}

export function useLeafAction() {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: (
      a:
        | { id: string; action: 'issue'; body: Schemas['IssueRequest'] }
        | { id: string; action: 'status'; body: Schemas['StatusRequest'] }
        | { id: string; action: 'colour'; body: Schemas['ColourRequest'] },
    ) => {
      const path = { params: { path: { id: a.id } } };
      switch (a.action) {
        case 'issue':
          return unwrap(api.POST('/api/v1/cheque-leaves/{id}/issue', { ...path, body: a.body }));
        case 'status':
          return unwrap(api.POST('/api/v1/cheque-leaves/{id}/status', { ...path, body: a.body }));
        case 'colour':
          return unwrap(api.POST('/api/v1/cheque-leaves/{id}/colour', { ...path, body: a.body }));
      }
    },
    onSuccess: refresh,
  });
}
