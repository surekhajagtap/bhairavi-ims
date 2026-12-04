import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, type Schemas } from '../../api/client';

export type FirmProfile = Schemas['FirmProfile'];
export type OfficeSettings = Schemas['OfficeSettings'];
export type Holiday = Schemas['HolidayResponse'];
export type DayName = Schemas['OfficeRequest']['weeklyOff'][number];

export function useFirm() {
  return useQuery({ queryKey: ['settings', 'firm'], queryFn: () => unwrap(api.GET('/api/v1/settings/firm')) });
}

export function useSaveFirm() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['FirmRequest']) => unwrap(api.PUT('/api/v1/settings/firm', { body })),
    onSuccess: (data) => qc.setQueryData(['settings', 'firm'], data),
  });
}

export function useOffice() {
  return useQuery({ queryKey: ['settings', 'office'], queryFn: () => unwrap(api.GET('/api/v1/settings/office')) });
}

export function useSaveOffice() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['OfficeRequest']) => unwrap(api.PUT('/api/v1/settings/office', { body })),
    onSuccess: (data) => qc.setQueryData(['settings', 'office'], data),
  });
}

export function useHolidays(year: number) {
  return useQuery({
    queryKey: ['holidays', year],
    queryFn: () => unwrap(api.GET('/api/v1/holidays', { params: { query: { year } } })),
  });
}

export function useAddHoliday() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['HolidayRequest']) => unwrap(api.POST('/api/v1/holidays', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['holidays'] }),
  });
}

export function useDeleteHoliday() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      await unwrap(api.DELETE('/api/v1/holidays/{id}', { params: { path: { id } } }));
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['holidays'] }),
  });
}

/** Short-lived signed link for showing an uploaded image (logo, stamp, signature). */
export function useFileUrl(id: string | undefined) {
  return useQuery({
    queryKey: ['files', id, 'url'],
    queryFn: () => unwrap(api.GET('/api/v1/files/{id}/url', { params: { path: { id: id! } } })),
    enabled: Boolean(id),
    staleTime: 4 * 60 * 1000, // links live 5 minutes
  });
}
