import { File, Paths } from 'expo-file-system';

import type { Schemas } from '../../api/client';
import type { PointStore } from './tracker';

type Point = Schemas['PointRequest'];

/**
 * Location points waiting to be sent, kept in the app's own private folder (other apps cannot read it). The file
 * is emptied on logout. A broken file is treated as empty, so a bad write never stops tracking.
 */
export function fileStore(name = 'location-queue.json'): PointStore {
  const file = () => new File(Paths.document, name);
  return {
    async load(): Promise<Point[]> {
      try {
        const f = file();
        if (!f.exists) return [];
        const parsed: unknown = JSON.parse(await f.text());
        return Array.isArray(parsed) ? (parsed as Point[]) : [];
      } catch {
        return [];
      }
    },
    async save(points: Point[]) {
      const f = file();
      if (!points.length) {
        if (f.exists) f.delete();
        return;
      }
      if (!f.exists) f.create();
      await f.write(JSON.stringify(points));
    },
  };
}
