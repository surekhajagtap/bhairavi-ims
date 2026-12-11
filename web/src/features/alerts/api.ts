import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api, unwrap, type Schemas } from '../../api/client';

export type Alert = Schemas['AlertItem'];
export type Pref = Schemas['PrefDto'];
export type Channel = 'EMAIL' | 'WEB' | 'PUSH';

export const CHANNEL: Record<Channel, string> = { EMAIL: 'Email', WEB: 'Desktop pop-up', PUSH: 'Phone' };

/** The bell: unread count, refreshed every minute and when the window gets focus. */
export function useUnreadCount(enabled = true) {
  return useQuery({
    queryKey: ['alerts', 'unread'],
    queryFn: () => unwrap(api.GET('/api/v1/notifications/unread-count')),
    refetchInterval: 60_000,
    enabled,
  });
}

export function useAlerts(enabled = true, limit = 30) {
  return useQuery({
    queryKey: ['alerts', 'list', limit],
    queryFn: () => unwrap(api.GET('/api/v1/notifications', { params: { query: { limit } } })),
    enabled,
  });
}

export function useMarkRead() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (ids: string[]) => unwrap(api.POST('/api/v1/notifications/read', { body: { ids } })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['alerts'] }),
  });
}

export function usePrefs() {
  return useQuery({ queryKey: ['alerts', 'prefs'], queryFn: () => unwrap(api.GET('/api/v1/notification-prefs')) });
}

export function useSetPref() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (p: { event: NonNullable<Pref['event']>; channels: Record<string, boolean> }) =>
      unwrap(api.PUT('/api/v1/notification-prefs', { body: { prefs: [p] } })),
    onSuccess: (data) => qc.setQueryData(['alerts', 'prefs'], data),
  });
}

export function useEmailEvents(enabled: boolean) {
  return useQuery({
    queryKey: ['alerts', 'email-events'],
    queryFn: () => unwrap(api.GET('/api/v1/notification-settings/email-events')),
    enabled,
  });
}

export function useSetEmailEvent() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (events: Record<string, boolean>) =>
      unwrap(api.PUT('/api/v1/notification-settings/email-events', { body: { events } as never })),
    onSuccess: (data) => qc.setQueryData(['alerts', 'email-events'], data),
  });
}

/** Desktop pop-ups work only on HTTPS or localhost, in browsers with service workers and push. */
export function desktopPopupsSupported(): boolean {
  return window.isSecureContext && 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;
}

function base64UrlToBytes(s: string): Uint8Array<ArrayBuffer> {
  const pad = '='.repeat((4 - (s.length % 4)) % 4);
  const raw = atob((s + pad).replace(/-/g, '+').replace(/_/g, '/'));
  const out = new Uint8Array(new ArrayBuffer(raw.length));
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
  return out;
}

/** Asks the browser for permission, subscribes with the server's VAPID key and saves the subscription. */
export async function turnOnDesktopPopups(): Promise<void> {
  const { publicKey } = await unwrap(api.GET('/api/v1/web-push/key'));
  const permission = await Notification.requestPermission();
  if (permission !== 'granted') throw new Error('Pop-ups were blocked in the browser. Allow notifications for this site and try again.');
  const reg = await navigator.serviceWorker.register('/sw.js');
  await navigator.serviceWorker.ready;
  const sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: base64UrlToBytes(publicKey!) });
  const json = sub.toJSON();
  await unwrap(
    api.POST('/api/v1/web-push/subscribe', { body: { endpoint: json.endpoint!, keys: { p256dh: json.keys!.p256dh, auth: json.keys!.auth } } }),
  );
}
