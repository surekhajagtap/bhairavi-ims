import { ApiError } from '@bhairavi/api-client';

import { refreshAccessToken } from './client';
import { API_URL } from './config';
import { session } from './session';

/** Multipart upload of a photo from the phone (e.g. a to-do's proof photo), with one token refresh on 401. */
export async function uploadPhoto(path: string, uri: string, fields: Record<string, string> = {}): Promise<void> {
  const send = () => {
    const form = new FormData();
    form.append('file', { uri, name: 'photo.jpg', type: 'image/jpeg' } as unknown as Blob);
    Object.entries(fields).forEach(([k, v]) => form.append(k, v));
    return fetch(`${API_URL}${path}`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${session.getAccessToken() ?? ''}` },
      body: form,
    });
  };
  let res = await send();
  if (res.status === 401 && (await refreshAccessToken()) === 'ok') {
    res = await send();
  }
  if (!res.ok) {
    const problem = await res.json().catch(() => ({ code: 'UPLOAD_FAILED', status: res.status }));
    throw new ApiError({ ...problem, status: res.status });
  }
}
