import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, uploadFile, type Schemas } from '../../api/client';

export type Investor = Schemas['InvestorResponse'];
export type InvestorRow = Schemas['InvestorListItem'];
export type InvestorRequest = Schemas['InvestorRequest'];
export type Duplicate = Schemas['DuplicateDto'];
export type SavedInvestor = Schemas['SavedResponse'];
export type StoredFile = Schemas['FileInfo'];

/** Document tags (INVR-03); must match InvestorDocType on the server. */
export const DOC_TYPES: Record<string, string> = {
  AADHAAR: 'Aadhaar',
  PAN: 'PAN card',
  PHOTO: 'Photo',
  CANCELLED_CHEQUE: 'Cancelled cheque',
  PASSBOOK: 'Bank passbook',
  OTHER: 'Other',
};

const keys = {
  list: (q: string, page: number, size: number) => ['investors', 'list', q, page, size] as const,
  detail: (id: string) => ['investors', id] as const,
  documents: (id: string) => ['investors', id, 'documents'] as const,
};

export function useInvestors(q: string, page: number, size: number) {
  return useQuery({
    queryKey: keys.list(q, page, size),
    queryFn: () =>
      unwrap(api.GET('/api/v1/investors', { params: { query: { q: q || undefined, page, size } as never } })),
    placeholderData: keepPreviousData,
  });
}

export function useInvestor(id: string) {
  return useQuery({
    queryKey: keys.detail(id),
    queryFn: () => unwrap(api.GET('/api/v1/investors/{id}', { params: { path: { id } } })),
    enabled: Boolean(id),
  });
}

export function useCreateInvestor() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: InvestorRequest) => unwrap(api.POST('/api/v1/investors', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['investors', 'list'] }),
  });
}

export function useUpdateInvestor(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: InvestorRequest) =>
      unwrap(api.PATCH('/api/v1/investors/{id}', { params: { path: { id } }, body })),
    onSuccess: (saved) => {
      qc.setQueryData(keys.detail(id), saved.investor);
      void qc.invalidateQueries({ queryKey: ['investors', 'list'] });
    },
  });
}

/** INVR-02: other investors with this mobile or PAN (checked while typing, before saving). */
export async function findDuplicates(mobile: string, pan: string, excludeId?: string): Promise<Duplicate[]> {
  if (!mobile && !pan) return [];
  return unwrap(
    api.GET('/api/v1/investors/duplicates', {
      params: { query: { mobile: mobile || undefined, pan: pan || undefined, excludeId } },
    }),
  );
}

export function useInvestorDocuments(id: string) {
  return useQuery({
    queryKey: keys.documents(id),
    queryFn: () => unwrap(api.GET('/api/v1/investors/{id}/documents', { params: { path: { id } } })),
  });
}

export function useUploadInvestorDocument(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ file, docType }: { file: File; docType: string }) =>
      uploadFile(file, { path: `/api/v1/investors/${id}/documents`, fields: { docType } }),
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.documents(id) }),
  });
}

/** Soft-deletes a document; the activity log keeps the record and an older version becomes current. */
export function useDeleteInvestorDocument(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (fileId: string) =>
      unwrap(api.DELETE('/api/v1/investors/{id}/documents/{fileId}', { params: { path: { id, fileId } } })),
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.documents(id) }),
  });
}

/** Opens a stored file in a new tab through a short-lived link. */
export async function openFile(fileId: string) {
  const link = await unwrap(api.GET('/api/v1/files/{id}/url', { params: { path: { id: fileId } } }));
  if (link.url) window.open(link.url, '_blank', 'noopener');
}
