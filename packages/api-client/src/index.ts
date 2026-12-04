import createClient, { type Client, type Middleware } from 'openapi-fetch';

export type { Middleware };

import type { components, paths } from './schema';

export type { components, paths };
export type Schemas = components['schemas'];

/** RFC 7807 error body returned by the API, with the stable `code`. */
export interface ApiProblem {
  status: number;
  code: string;
  title?: string;
  detail?: string;
  fieldErrors?: { field: string; message: string }[];
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly problem: ApiProblem;

  constructor(problem: ApiProblem) {
    super(problem.detail ?? problem.title ?? problem.code);
    this.status = problem.status;
    this.code = problem.code;
    this.problem = problem;
  }
}

export type ApiClient = Client<paths>;

export function createApiClient(options: { baseUrl?: string; middleware?: Middleware[] } = {}): ApiClient {
  const client = createClient<paths>({
    baseUrl: options.baseUrl ?? '',
    credentials: 'include',
    // Looked up on each call (not captured once), so test doubles and polyfills of fetch are used.
    fetch: (request: Request) => globalThis.fetch(request),
  });
  for (const m of options.middleware ?? []) {
    client.use(m);
  }
  return client;
}

/** Unwraps an openapi-fetch result: returns data or throws {@link ApiError}. */
export async function unwrap<T>(
  promise: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<T> {
  const { data, error, response } = await promise;
  if (error !== undefined || !response.ok) {
    const body = (error ?? {}) as Partial<ApiProblem>;
    throw new ApiError({
      status: response.status,
      code: body.code ?? `HTTP_${response.status}`,
      title: body.title,
      detail: body.detail,
      fieldErrors: body.fieldErrors,
    });
  }
  return data as T;
}
