import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, type Schemas } from '../../api/client';

export type User = Schemas['UserResponse'];
export type GridRow = Schemas['GridRow'];
export type PermissionItem = Schemas['PermissionItem'];
export type Role = Schemas['CreateUserRequest']['role'];

const keys = {
  all: ['users'] as const,
  detail: (id: string) => ['users', id] as const,
  catalog: (role: string) => ['permissions', 'catalog', role] as const,
};

export function useUsers(enabled = true) {
  return useQuery({ queryKey: keys.all, queryFn: () => unwrap(api.GET('/api/v1/users')), enabled });
}

export function useUser(id: string) {
  return useQuery({
    queryKey: keys.detail(id),
    queryFn: () => unwrap(api.GET('/api/v1/users/{id}', { params: { path: { id } } })),
  });
}

/** Rights a role may hold, with the role's default ticks. */
export function useCatalog(role: Role | undefined) {
  return useQuery({
    queryKey: keys.catalog(role ?? ''),
    queryFn: () => unwrap(api.GET('/api/v1/permissions/catalog', { params: { query: { role: role! } } })),
    enabled: Boolean(role),
  });
}

export function useCreateUser() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['CreateUserRequest']) => unwrap(api.POST('/api/v1/users', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.all }),
  });
}

export function useUpdateUser(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['UpdateUserRequest']) =>
      unwrap(api.PATCH('/api/v1/users/{id}', { params: { path: { id } }, body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.all }),
  });
}

export function useSetPermissions(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (permissions: PermissionItem[]) =>
      unwrap(api.PUT('/api/v1/users/{id}/permissions', { params: { path: { id } }, body: { permissions } })),
    onSuccess: (data) => qc.setQueryData(keys.detail(id), data),
  });
}

export function useBulkPermissions() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas['BulkPermissionsRequest']) =>
      unwrap(api.POST('/api/v1/users/permissions/bulk', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.all }),
  });
}

export function useDeactivateUser(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => unwrap(api.POST('/api/v1/users/{id}/deactivate', { params: { path: { id } } })),
    onSuccess: () => qc.invalidateQueries({ queryKey: keys.all }),
  });
}
