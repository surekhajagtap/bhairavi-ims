import { Alert } from '@mui/material';

import { PageHeader } from '../../components/PageHeader';

/** Menu entries whose screens arrive in later weeks of release 1. */
export function ComingSoonPage({ title, week }: { title: string; week: string }) {
  return (
    <>
      <PageHeader title={title} />
      <Alert severity="info">This screen is being built and will be ready in {week}.</Alert>
    </>
  );
}
