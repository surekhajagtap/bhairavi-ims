import ArrowBackIcon from '@mui/icons-material/ArrowBack';
import DeleteIcon from '@mui/icons-material/DeleteOutlined';
import EditIcon from '@mui/icons-material/Edit';
import UploadIcon from '@mui/icons-material/Upload';
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Grid,
  IconButton,
  Link as MuiLink,
  MenuItem,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material';
import { useRef, useState } from 'react';
import { Link, useParams } from 'react-router';

import { useAuth } from '../../app/auth';
import { ConfirmDialog } from '../../components/ConfirmDialog';
import { ErrorAlert } from '../../components/ErrorAlert';
import { useNotify } from '../../components/Notifier';
import { PageHeader } from '../../components/PageHeader';
import { errorMessage } from '../../lib/errors';
import { formatDate, formatDateTime } from '../../lib/format';
import {
  DOC_TYPES,
  openFile,
  useInvestor,
  useInvestorDocuments,
  useDeleteInvestorDocument,
  useUploadInvestorDocument,
  type Investor,
  type StoredFile,
  type SavedInvestor,
} from './api';
import { InvestorInvestments } from '../investments/InvestorInvestments';
import { formatAadhaar } from './format';
import { InvestorFormDialog } from './InvestorFormDialog';

export function InvestorDetailPage() {
  const { id = '' } = useParams();
  const investor = useInvestor(id);
  if (investor.isPending) return <CircularProgress />;
  if (investor.error || !investor.data) return <ErrorAlert error={investor.error ?? new Error('Investor not found')} />;
  return <InvestorDetail key={id} investor={investor.data} />;
}

function InvestorDetail({ investor }: { investor: Investor }) {
  const { can } = useAuth();
  const notify = useNotify();
  const [editing, setEditing] = useState(false);

  const saved = (s: SavedInvestor) => {
    setEditing(false);
    const dupes = s.duplicates ?? [];
    notify(
      dupes.length > 0 ? `Saved. Possible duplicate of ${dupes.map((d) => d.customerNo).join(', ')}.` : 'Saved.',
      dupes.length > 0 ? 'warning' : 'success',
    );
  };

  return (
    <>
      <Button component={Link} to="/investors" startIcon={<ArrowBackIcon />} sx={{ mb: 1 }}>
        Investors
      </Button>
      <PageHeader
        title={investor.nameEn ?? ''}
        subtitle={[investor.nameMr, `Customer no. ${investor.customerNo}`, `added ${formatDateTime(investor.createdAt)}`]
          .filter(Boolean)
          .join(' · ')}
        actions={
          can('INVESTOR:EDIT') && (
            <Button variant="outlined" startIcon={<EditIcon />} onClick={() => setEditing(true)}>
              Edit
            </Button>
          )
        }
      />
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 2 }}>
            <Typography variant="subtitle1" gutterBottom>
              Details
            </Typography>
            <Fields
              rows={[
                ['Mobile', investor.mobile],
                ['Email', investor.email],
                ['Address', investor.address],
                ['Date of birth', formatDate(investor.dob)],
                ['Wedding anniversary', formatDate(investor.anniversary)],
              ]}
            />
          </Paper>
          <Paper sx={{ p: 2, mt: 2 }}>
            <Box sx={{ display: 'flex', alignItems: 'center', mb: 1 }}>
              <Typography variant="subtitle1" sx={{ flex: 1 }}>
                Identity and payout bank
              </Typography>
              <Chip size="small" label={investor.piiVisible ? 'Full numbers' : 'Masked'} />
            </Box>
            <Fields
              rows={[
                ['Aadhaar', investor.piiVisible ? formatAadhaar(investor.aadhaar ?? '') : investor.aadhaar],
                ['PAN', investor.pan],
                ['Bank account', investor.bankAccount],
                ['IFSC', investor.ifsc],
                ['UPI id', investor.upiId],
              ]}
            />
            {investor.piiVisible && (
              <Typography variant="caption" color="text.secondary">
                Opening this page with full numbers is recorded in the activity log.
              </Typography>
            )}
          </Paper>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 2 }}>
            <Typography variant="subtitle1" gutterBottom>
              Nominees
            </Typography>
            {(investor.nominees ?? []).length === 0 ? (
              <Typography color="text.secondary">No nominees.</Typography>
            ) : (
              <Table size="small">
                <TableHead>
                  <TableRow>
                    <TableCell>Name</TableCell>
                    <TableCell>Relation</TableCell>
                    <TableCell>Mobile</TableCell>
                    <TableCell align="right">Share</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {investor.nominees!.map((n, i) => (
                    <TableRow key={i}>
                      <TableCell>{n.name}</TableCell>
                      <TableCell>{n.relation}</TableCell>
                      <TableCell>{n.mobile}</TableCell>
                      <TableCell align="right">{n.sharePercent} %</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </Paper>
          <Documents investorId={investor.id!} canUpload={can('INVESTOR:EDIT') && can('FILE:UPLOAD')} canOpen={can('FILE:VIEW')} />
          <InvestorInvestments investorId={investor.id!} />
          <Alert severity="info" sx={{ mt: 2 }}>
            Payouts of this investor appear here once the payout module is built (week 3).
          </Alert>
        </Grid>
      </Grid>
      {editing && <InvestorFormDialog investor={investor} onClose={() => setEditing(false)} onSaved={saved} />}
    </>
  );
}

function Fields({ rows }: { rows: [string, string | undefined][] }) {
  return (
    <Box component="dl" sx={{ display: 'grid', gridTemplateColumns: '160px 1fr', rowGap: 1, m: 0 }}>
      {rows.map(([label, value]) => (
        <Box key={label} sx={{ display: 'contents' }}>
          <Typography component="dt" color="text.secondary" variant="body2">
            {label}
          </Typography>
          <Typography component="dd" variant="body2" sx={{ m: 0, wordBreak: 'break-word' }}>
            {value || '—'}
          </Typography>
        </Box>
      ))}
    </Box>
  );
}

/** INVR-03: documents tagged by type; a new upload of the same type becomes the next version. */
function Documents({ investorId, canUpload, canOpen }: { investorId: string; canUpload: boolean; canOpen: boolean }) {
  const docs = useInvestorDocuments(investorId);
  const upload = useUploadInvestorDocument(investorId);
  const remove = useDeleteInvestorDocument(investorId);
  const notify = useNotify();
  const [deleting, setDeleting] = useState<StoredFile | null>(null);
  const [docType, setDocType] = useState('AADHAAR');
  const input = useRef<HTMLInputElement>(null);

  const pick = async (file: File | undefined) => {
    if (!file) return;
    try {
      const info = await upload.mutateAsync({ file, docType });
      notify(`${DOC_TYPES[docType]} uploaded (version ${info.docVersion}).`);
    } catch (e) {
      notify(errorMessage(e), 'error');
    } finally {
      if (input.current) input.current.value = '';
    }
  };

  const open = async (fileId: string) => {
    try {
      await openFile(fileId);
    } catch (e) {
      notify(errorMessage(e), 'error');
    }
  };

  const confirmDelete = async () => {
    if (!deleting) return;
    try {
      await remove.mutateAsync(deleting.id!);
      notify(`${DOC_TYPES[deleting.docType ?? ''] ?? deleting.docType} v${deleting.docVersion} deleted.`);
    } catch (e) {
      notify(errorMessage(e), 'error');
    } finally {
      setDeleting(null);
    }
  };

  return (
    <Paper sx={{ p: 2, mt: 2 }}>
      <Typography variant="subtitle1" gutterBottom>
        Documents
      </Typography>
      {canUpload && (
        <Box sx={{ display: 'flex', gap: 1, mb: 2, flexWrap: 'wrap' }}>
          <TextField select size="small" label="Document type" value={docType} onChange={(e) => setDocType(e.target.value)} sx={{ minWidth: 180 }}>
            {Object.entries(DOC_TYPES).map(([k, label]) => (
              <MenuItem key={k} value={k}>
                {label}
              </MenuItem>
            ))}
          </TextField>
          <Button variant="outlined" startIcon={upload.isPending ? <CircularProgress size={16} /> : <UploadIcon />} component="label" disabled={upload.isPending}>
            Upload PDF / JPG / PNG
            <input ref={input} hidden type="file" accept="application/pdf,image/jpeg,image/png" aria-label="Document file" onChange={(e) => void pick(e.target.files?.[0])} />
          </Button>
        </Box>
      )}
      <ErrorAlert error={docs.error} />
      {docs.data && docs.data.length === 0 && (
        <Typography color="text.secondary">
          {canUpload ? 'No documents yet. Choose the type, then upload Aadhaar, PAN and a photo.' : 'No documents yet.'}
        </Typography>
      )}
      {docs.data && docs.data.length > 0 && (
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>Type</TableCell>
              <TableCell>Version</TableCell>
              <TableCell>File</TableCell>
              <TableCell>Uploaded</TableCell>
              {canUpload && <TableCell />}
            </TableRow>
          </TableHead>
          <TableBody>
            {docs.data.map((d) => (
              <TableRow key={d.id}>
                <TableCell>{DOC_TYPES[d.docType ?? ''] ?? d.docType}</TableCell>
                <TableCell>v{d.docVersion}</TableCell>
                <TableCell>
                  {canOpen ? (
                    <MuiLink component="button" type="button" onClick={() => void open(d.id!)}>
                      {d.fileName}
                    </MuiLink>
                  ) : (
                    d.fileName
                  )}
                </TableCell>
                <TableCell>{formatDateTime(d.createdAt)}</TableCell>
                {canUpload && (
                  <TableCell padding="checkbox">
                    <Tooltip title="Delete">
                      <IconButton
                        size="small"
                        aria-label={`Delete ${DOC_TYPES[d.docType ?? ''] ?? d.docType} v${d.docVersion}`}
                        onClick={() => setDeleting(d)}
                      >
                        <DeleteIcon fontSize="small" />
                      </IconButton>
                    </Tooltip>
                  </TableCell>
                )}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      <ConfirmDialog
        open={Boolean(deleting)}
        title="Delete this document?"
        message={
          deleting
            ? `${DOC_TYPES[deleting.docType ?? ''] ?? deleting.docType} v${deleting.docVersion} (${deleting.fileName}) will be removed from this list. ` +
              'If there is an older version, that one stays. The activity log keeps a record of the deletion.'
            : ''
        }
        confirmLabel="Delete"
        danger
        busy={remove.isPending}
        onConfirm={() => void confirmDelete()}
        onClose={() => setDeleting(null)}
      />
    </Paper>
  );
}
