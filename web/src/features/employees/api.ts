import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, uploadFile, type Schemas } from '../../api/client';

export type Employee = Schemas['EmployeeResponse'];

/** Employee document tags; must match EmployeeDocType on the server. A PHOTO also becomes the profile photo. */
export const EMPLOYEE_DOC_TYPES: Record<string, string> = { AADHAAR: 'Aadhaar', PAN: 'PAN card', PHOTO: 'Photo', OTHER: 'Other' };

export function useEmployees(enabled = true) {
  return useQuery({ queryKey: ['employees'], queryFn: () => unwrap(api.GET('/api/v1/employees')), enabled });
}

export function useEmployee(id: string) {
  return useQuery({
    queryKey: ['employees', id],
    queryFn: () => unwrap(api.GET('/api/v1/employees/{id}', { params: { path: { id } } })),
    enabled: Boolean(id),
  });
}

/** EMP-02: my own details and salary. */
export function useMyEmployee() {
  return useQuery({ queryKey: ['me', 'employee'], queryFn: () => unwrap(api.GET('/api/v1/me/employee')) });
}

export function useCreateEmployee() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['CreateEmployeeRequest']) => unwrap(api.POST('/api/v1/employees', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['employees'] }),
  });
}

export function useUpdateEmployee(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['UpdateEmployeeRequest']) =>
      unwrap(api.PATCH('/api/v1/employees/{id}', { params: { path: { id } }, body })),
    onSuccess: (e) => {
      qc.setQueryData(['employees', id], e);
      void qc.invalidateQueries({ queryKey: ['employees'] });
    },
  });
}

export function useEmployeeDocuments(id: string) {
  return useQuery({
    queryKey: ['employees', id, 'documents'],
    queryFn: () => unwrap(api.GET('/api/v1/employees/{id}/documents', { params: { path: { id } } })),
  });
}

export function useUploadEmployeeDocument(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ file, docType }: { file: File; docType: string }) =>
      uploadFile(file, { path: `/api/v1/employees/${id}/documents`, fields: { docType } }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['employees', id] });
    },
  });
}
