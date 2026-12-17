import { api, unwrap, type Schemas } from '../../api/client';
import { currentPosition, type Reading } from '../attendance/location';
import { fileStore } from './fileStore';

type Config = Schemas['Config'];
type Point = Schemas['PointRequest'];

/** Where queued points wait until they are sent (on the phone's storage – see fileStore.ts; in memory for tests). */
export interface PointStore {
  load(): Promise<Point[]>;
  save(points: Point[]): Promise<void>;
}

export class MemoryStore implements PointStore {
  private points: Point[] = [];
  async load() {
    return [...this.points];
  }
  async save(points: Point[]) {
    this.points = [...points];
  }
}

const MAX_QUEUE = 2000; // about 3 weeks at 15 minutes – the oldest go first if the phone is offline that long

/**
 * Location sharing (ADR-005). Every few minutes: ask the server whether tracking is on right now (working time, and
 * only after check-in or during an outside-office to-do), read the GPS, add the point to the queue and send the queue.
 * A failed send keeps the points for the next try. Stops on logout.
 *
 * Two ways in: {@link background} (the Android background task gives the fixes – works with the app closed) or
 * {@link start} (a timer while the app is open – used in Expo Go or when "Allow all the time" was not given).
 */
export class Tracker {
  private timer: ReturnType<typeof setInterval> | null = null;
  private running = false;
  /** Time of the last background point (the queue may already be sent and empty). */
  private lastSentAt: number | null = null;

  private lastBackground(queue: Point[]): number | null {
    const inQueue = queue.filter((p) => p.source === 'BACKGROUND').map((p) => Date.parse(p.recordedAt!));
    const all = this.lastSentAt == null ? inQueue : [...inQueue, this.lastSentAt];
    return all.length ? Math.max(...all) : null;
  }

  constructor(
    private readonly store: PointStore = new MemoryStore(),
    private readonly read: () => Promise<Reading | null> = async () => {
      const p = await currentPosition();
      return p.ok ? p.reading : null;
    },
    private readonly now: () => Date = () => new Date(),
  ) {}

  /** One round: returns what happened (for tests and the status line). */
  async tick(): Promise<'off' | 'no-location' | 'sent' | 'queued'> {
    if (this.running) return 'queued';
    this.running = true;
    try {
      let config: Config;
      try {
        config = await unwrap(api.GET('/api/v1/tracking/config'));
      } catch {
        return (await this.flush()) ? 'sent' : 'queued';
      }
      if (!config.enabled || config.consentNeeded || !config.activeNow) return 'off';
      const reading = await this.read();
      if (!reading) return 'no-location';
      await this.add({ recordedAt: this.now().toISOString(), lat: reading.lat, lng: reading.lng, accuracyM: reading.accuracyM, mocked: reading.mocked, source: 'BACKGROUND' });
      return (await this.flush()) ? 'sent' : 'queued';
    } finally {
      this.running = false;
    }
  }

  /**
   * Fixes from the Android background task. Points closer than the interval to the last one are dropped (the phone
   * can give more than asked). If the server says "not now" they are dropped; with no network they are kept and the
   * server checks the time window when they arrive.
   */
  async background(fixes: { at: Date; reading: Reading }[], intervalMin: number): Promise<'off' | 'sent' | 'queued' | 'none'> {
    if (!fixes.length) return 'none';
    let config: Config | null = null;
    try {
      config = await unwrap(api.GET('/api/v1/tracking/config'));
    } catch {
      config = null; // offline: keep the points, the server filters them later
    }
    if (config && (!config.enabled || config.consentNeeded || !config.activeNow)) return 'off';
    const gapMs = Math.max(1, (config?.intervalMin ?? intervalMin) - 1) * 60_000;
    const queue = await this.store.load();
    let last = this.lastBackground(queue);
    let added = 0;
    for (const f of [...fixes].sort((a, b) => a.at.getTime() - b.at.getTime())) {
      if (last && f.at.getTime() - last < gapMs) continue;
      queue.push({ recordedAt: f.at.toISOString(), lat: f.reading.lat, lng: f.reading.lng, accuracyM: f.reading.accuracyM, mocked: f.reading.mocked, source: 'BACKGROUND' });
      last = f.at.getTime();
      added++;
    }
    if (added) {
      this.lastSentAt = last;
      await this.store.save(queue.slice(-MAX_QUEUE));
    }
    return (await this.flush()) ? 'sent' : 'queued';
  }

  /** A point for an outside-office to-do (start / reached / done). Sent at once, or queued without network. */
  async taskPoint(taskId: string, source: 'TASK_START' | 'TASK_REACHED' | 'TASK_DONE') {
    const reading = await this.read();
    if (!reading) return;
    await this.add({ recordedAt: this.now().toISOString(), lat: reading.lat, lng: reading.lng, accuracyM: reading.accuracyM, mocked: reading.mocked, source, taskId });
    await this.flush();
  }

  start(intervalMin: number) {
    this.stop();
    void this.tick();
    this.timer = setInterval(() => void this.tick(), Math.max(1, intervalMin) * 60_000);
  }

  /** On logout: stop and forget the queue (points belong to the person who was logged in). */
  async stop(clear = false) {
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
    if (clear) {
      this.lastSentAt = null;
      await this.store.save([]);
    }
  }

  async queued(): Promise<number> {
    return (await this.store.load()).length;
  }

  private async add(p: Point) {
    const all = [...(await this.store.load()), p];
    await this.store.save(all.slice(-MAX_QUEUE));
  }

  /** Sends the queue in parts of 500; true if everything went. */
  async flush(): Promise<boolean> {
    let all = await this.store.load();
    while (all.length) {
      const part = all.slice(0, 500);
      try {
        await unwrap(api.POST('/api/v1/tracking/points', { body: { points: part } }));
      } catch {
        return false;
      }
      all = all.slice(part.length);
      await this.store.save(all);
    }
    return true;
  }
}

// The queue is kept on the phone's storage, so points taken without network survive an app restart.
export const tracker = new Tracker(fileStore());
