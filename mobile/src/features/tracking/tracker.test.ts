import { session as memorySession } from '../../api/session';
import { mockApi } from '../../test/mockApi';
import { MemoryStore, Tracker } from './tracker';

const config = (over: Record<string, unknown> = {}) => ({ enabled: true, mode: 'WORK_HOURS', intervalMin: 15, consentNeeded: false, activeNow: true, ...over });
const reading = { lat: 20.548, lng: 74.228, accuracyM: 9, mocked: false };

beforeEach(() => memorySession.setAccessToken('access-1'));
afterEach(() => memorySession.setAccessToken(null));

describe('location sharing on the phone (ADR-005)', () => {
  it('sends nothing outside working time, without consent, or when switched off', async () => {
    const read = jest.fn(async () => reading);
    for (const c of [config({ activeNow: false }), config({ consentNeeded: true }), config({ enabled: false })]) {
      const calls = mockApi({ 'GET /api/v1/tracking/config': { body: c } });
      expect(await new Tracker(new MemoryStore(), read).tick()).toBe('off');
      expect(calls.some((x) => x.path === '/api/v1/tracking/points')).toBe(false);
    }
    expect(read).not.toHaveBeenCalled(); // the GPS is not even read
  });

  it('keeps points without network and sends them later, in order', async () => {
    const store = new MemoryStore();
    const sent: unknown[] = [];
    let clock = new Date('2027-01-11T04:00:00Z');
    const t = new Tracker(store, async () => reading, () => clock);
    mockApiOffline(); // round 1: the position is read, but sending fails
    expect(await t.tick()).toBe('queued');
    expect(await t.queued()).toBe(1);
    clock = new Date('2027-01-11T04:15:00Z');
    restoreOnline();
    expect(await t.tick()).toBe('sent');
    expect(await t.queued()).toBe(0);
    expect(sent.map((p) => (p as { recordedAt: string }).recordedAt)).toEqual(['2027-01-11T04:00:00.000Z', '2027-01-11T04:15:00.000Z']);

    function mockApiOffline() {
      mockApi({
        'GET /api/v1/tracking/config': { body: config() },
        'POST /api/v1/tracking/points': { status: 503, body: { code: 'DOWN' } },
      });
    }
    function restoreOnline() {
      mockApi({
        'GET /api/v1/tracking/config': { body: config() },
        'POST /api/v1/tracking/points': ({ body }) => {
          sent.push(...(body as { points: unknown[] }).points);
          return { body: { saved: 2, skipped: 0 } };
        },
      });
    }
  });

  it('logout stops sharing and forgets queued points', async () => {
    jest.useFakeTimers();
    const store = new MemoryStore();
    await store.save([{ recordedAt: '2027-01-11T04:00:00Z', lat: 1, lng: 1, source: 'BACKGROUND' }]);
    const calls = mockApi({ 'GET /api/v1/tracking/config': { body: config({ activeNow: false }) } });
    const t = new Tracker(store, async () => reading);
    t.start(15);
    await t.stop(true);
    expect(await t.queued()).toBe(0);
    const before = calls.length;
    jest.advanceTimersByTime(60 * 60_000);
    expect(calls.length).toBe(before); // no more rounds after logout
    jest.useRealTimers();
  });

  it('outside-office to-do points carry the to-do', async () => {
    const calls = mockApi({ 'POST /api/v1/tracking/points': { body: { saved: 1, skipped: 0 } } });
    await new Tracker(new MemoryStore(), async () => reading, () => new Date('2027-01-11T08:00:00Z')).taskPoint('t1', 'TASK_START');
    expect(calls[0].body).toEqual({ points: [{ recordedAt: '2027-01-11T08:00:00.000Z', ...reading, source: 'TASK_START', taskId: 't1' }] });
  });

  it('background fixes: one point per interval, dropped when not in working time, kept when offline', async () => {
    const store = new MemoryStore();
    const t = new Tracker(store, async () => reading);
    const fix = (iso: string) => ({ at: new Date(iso), reading });
    const sent: { recordedAt: string }[] = [];
    mockApi({
      'GET /api/v1/tracking/config': { body: config() },
      'POST /api/v1/tracking/points': ({ body }) => {
        sent.push(...(body as { points: { recordedAt: string }[] }).points);
        return { body: { saved: 1, skipped: 0 } };
      },
    });
    // Android gave 3 fixes within 16 minutes: only 04:00 and 04:16 are kept (15-minute interval).
    expect(await t.background([fix('2027-01-11T04:05:00Z'), fix('2027-01-11T04:00:00Z'), fix('2027-01-11T04:16:00Z')], 15)).toBe('sent');
    expect(sent.map((p) => p.recordedAt)).toEqual(['2027-01-11T04:00:00.000Z', '2027-01-11T04:16:00.000Z']);
    // Remembers the last point even after the queue was sent: 04:20 is too soon.
    expect(await t.background([fix('2027-01-11T04:20:00Z')], 15)).toBe('sent');
    expect(sent).toHaveLength(2);

    mockApi({ 'GET /api/v1/tracking/config': { body: config({ activeNow: false }) } });
    expect(await t.background([fix('2027-01-11T14:00:00Z')], 15)).toBe('off');
    expect(await t.queued()).toBe(0);

    mockApi({}); // no network: kept for later, the server checks the time when they arrive
    expect(await t.background([fix('2027-01-11T05:00:00Z')], 15)).toBe('queued');
    expect(await t.queued()).toBe(1);
  });
});
