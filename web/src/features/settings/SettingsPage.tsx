import { Paper, Tab, Tabs } from '@mui/material';
import { useSearchParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { PageHeader } from '../../components/PageHeader';
import { FirmTab } from './FirmTab';
import { HolidaysTab } from './HolidaysTab';
import { ImportTab } from './ImportTab';
import { NoteWordingTab } from './NoteWordingTab';
import { OfficeTab } from './OfficeTab';
import { TrackingTab } from './TrackingTab';

const TABS = [
  { key: 'firm', label: 'Firm' },
  { key: 'office', label: 'Office and alerts' },
  { key: 'holidays', label: 'Holidays' },
  { key: 'note', label: 'Note wording' },
  { key: 'tracking', label: 'Location tracking' },
  { key: 'import', label: 'Import' },
] as const;

export function SettingsPage() {
  const { can } = useAuth();
  const editable = can('SETTINGS:EDIT');
  const [params, setParams] = useSearchParams();
  const tabs = TABS.filter((t) => t.key !== 'import' || can('IMPORT:RUN'));
  const tab = tabs.find((t) => t.key === params.get('tab'))?.key ?? 'firm';

  return (
    <>
      <PageHeader title="Settings" subtitle={editable ? undefined : 'You can see the settings but not change them.'} />
      <Tabs value={tab} onChange={(_, v: string) => setParams({ tab: v }, { replace: true })} sx={{ mb: 2 }}>
        {tabs.map((t) => (
          <Tab key={t.key} value={t.key} label={t.label} />
        ))}
      </Tabs>
      <Paper sx={{ p: { xs: 2, md: 3 } }}>
        {tab === 'firm' && <FirmTab editable={editable} />}
        {tab === 'office' && <OfficeTab editable={editable} />}
        {tab === 'holidays' && <HolidaysTab editable={editable} />}
        {tab === 'note' && <NoteWordingTab editable={editable} />}
        {tab === 'import' && <ImportTab />}
        {tab === 'tracking' && <TrackingTab editable={editable} />}
      </Paper>
    </>
  );
}
