import ArrowBackIcon from '@mui/icons-material/ArrowBack';
import EditIcon from '@mui/icons-material/Edit';
import RuleIcon from '@mui/icons-material/Rule';
import UploadIcon from '@mui/icons-material/Upload';
import {
  Avatar,
  Box,
  Button,
  Chip,
  CircularProgress,
  Grid,
  Link as MuiLink,
  MenuItem,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import { useRef, useState } from 'react';
import { Link, useParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { errorMessage } from '../../lib/errors';
import { formatDate, formatDateTime, ROLE_LABELS } from '../../lib/format';
import { formatRupees } from '../../lib/money';
import { openFile } from '../investors/api';
import { useFileUrl } from '../settings/api';
import { EMPLOYEE_DOC_TYPES, useEmployee, useEmployeeDocuments, useEmployees, useUploadEmployeeDocument, type Employee } from './api';
import { EmployeeDialog } from './EmployeeDialog';

export function EmployeeDetailPage() {
  const { id = '' } = useParams();
  const q = useEmployee(id);
  if (q.isPending) return <CircularProgress />;
  if (q.error || !q.data) return <ErrorAlert error={q.error ?? new Error('Employee not found')} />;
  return <EmployeeDetail key={id} e={q.data} />;
}

function EmployeeDetail({ e }: { e: Employee }) {
  const { me, can } = useAuth();
  const notify = useNotify();
  const all = useEmployees();
  const photo = useFileUrl(e.photoFileId);
  const [editing, setEditing] = useState(false);
  const rows: [string, React.ReactNode][] = [
    ['Role', ROLE_LABELS[e.role ?? ''] ?? e.role],
    ['Mobile', e.mobile],
    ['Email', e.email],
    ['Reports to', (all.data ?? []).find((x) => x.id === e.reportsTo)?.name ?? (e.reportsTo ? '—' : 'Owner')],
    ['Joining date', formatDate(e.joiningDate) || '—'],
    ['Monthly salary', e.salaryVisible ? (e.salary == null ? 'Not set' : formatRupees(e.salary)) : 'Hidden'],
    ['Address', e.address || '—'],
    ['Last login', formatDateTime(e.lastLoginAt) || 'Never'],
  ];
  return (
    <>
      <Button component={Link} to="/employees" startIcon={<ArrowBackIcon />} sx={{ mb: 1 }}>
        Employees
      </Button>
      <PageHeader
        title={e.name ?? ''}
        subtitle={ROLE_LABELS[e.role ?? ''] ?? e.role}
        actions={
          <>
            {can('USER:VIEW') && (
              <Button startIcon={<RuleIcon />} component={Link} to={`/users/${e.id}`}>
                Rights
              </Button>
            )}
            {can('EMPLOYEE:EDIT') && (
              <Button variant="outlined" startIcon={<EditIcon />} onClick={() => setEditing(true)}>
                Edit
              </Button>
            )}
          </>
        }
      />
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 2 }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, mb: 2 }}>
              <Avatar src={photo.data?.url} sx={{ width: 72, height: 72 }}>
                {e.name?.slice(0, 1)}
              </Avatar>
              <Chip label={e.active ? 'Active' : 'Inactive'} color={e.active ? 'success' : 'default'} />
            </Box>
            <Box component="dl" sx={{ display: 'grid', gridTemplateColumns: '140px 1fr', rowGap: 1, m: 0 }}>
              {rows.map(([label, value]) => (
                <Box key={label} sx={{ display: 'contents' }}>
                  <Typography component="dt" variant="body2" color="text.secondary">
                    {label}
                  </Typography>
                  <Typography component="dd" variant="body2" sx={{ m: 0 }}>
                    {value}
                  </Typography>
                </Box>
              ))}
            </Box>
          </Paper>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Documents id={e.id!} canUpload={can('EMPLOYEE:EDIT') && can('FILE:UPLOAD')} canOpen={can('FILE:VIEW')} />
        </Grid>
      </Grid>
      {editing && (
        <EmployeeDialog
          employee={e}
          myRole={me?.role}
          bosses={(all.data ?? []).filter((r) => r.active && (r.role === 'MANAGER' || r.role === 'ADMIN'))}
          onClose={() => setEditing(false)}
          onSaved={() => {
            setEditing(false);
            notify('Saved.');
          }}
        />
      )}
    </>
  );
}

function Documents({ id, canUpload, canOpen }: { id: string; canUpload: boolean; canOpen: boolean }) {
  const docs = useEmployeeDocuments(id);
  const upload = useUploadEmployeeDocument(id);
  const notify = useNotify();
  const [docType, setDocType] = useState('PHOTO');
  const input = useRef<HTMLInputElement>(null);
  const pick = async (file: File | undefined) => {
    if (!file) return;
    try {
      const info = await upload.mutateAsync({ file, docType });
      notify(`${EMPLOYEE_DOC_TYPES[docType]} uploaded (version ${info.docVersion}).`);
    } catch (err) {
      notify(errorMessage(err), 'error');
    } finally {
      if (input.current) input.current.value = '';
    }
  };
  return (
    <Paper sx={{ p: 2 }}>
      <Typography variant="subtitle1" gutterBottom>
        Documents
      </Typography>
      {canUpload && (
        <Box sx={{ display: 'flex', gap: 1, mb: 2, flexWrap: 'wrap' }}>
          <TextField select size="small" label="Document type" value={docType} onChange={(ev) => setDocType(ev.target.value)} sx={{ minWidth: 160 }}>
            {Object.entries(EMPLOYEE_DOC_TYPES).map(([k, l]) => (
              <MenuItem key={k} value={k}>
                {l}
              </MenuItem>
            ))}
          </TextField>
          <Button variant="outlined" component="label" startIcon={upload.isPending ? <CircularProgress size={16} /> : <UploadIcon />} disabled={upload.isPending}>
            Upload PDF / JPG / PNG
            <input ref={input} hidden type="file" accept="application/pdf,image/jpeg,image/png" aria-label="Document file" onChange={(ev) => void pick(ev.target.files?.[0])} />
          </Button>
        </Box>
      )}
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        A photo uploaded here becomes the profile photo.
      </Typography>
      <ErrorAlert error={docs.error} />
      {docs.data && docs.data.length === 0 && <Typography color="text.secondary">No documents yet.</Typography>}
      {docs.data && docs.data.length > 0 && (
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>Type</TableCell>
              <TableCell>Version</TableCell>
              <TableCell>File</TableCell>
              <TableCell>Uploaded</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {docs.data.map((d) => (
              <TableRow key={d.id}>
                <TableCell>{EMPLOYEE_DOC_TYPES[d.docType ?? ''] ?? d.docType}</TableCell>
                <TableCell>v{d.docVersion}</TableCell>
                <TableCell>
                  {canOpen ? (
                    <MuiLink component="button" type="button" onClick={() => void openFile(d.id!).catch((err) => notify(errorMessage(err), 'error'))}>
                      {d.fileName}
                    </MuiLink>
                  ) : (
                    d.fileName
                  )}
                </TableCell>
                <TableCell>{formatDateTime(d.createdAt)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </Paper>
  );
}
