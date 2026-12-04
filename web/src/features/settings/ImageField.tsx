import UploadIcon from '@mui/icons-material/Upload';
import { Box, Button, CircularProgress, Typography } from '@mui/material';
import { useState } from 'react';

import { uploadFile } from '../../api/client';
import { errorMessage } from '../../lib/errors';
import { useFileUrl } from './api';

/** Upload of a firm image (PNG/JPEG, up to 5 MB on the server) with a preview. */
export function ImageField(props: { label: string; fileId?: string; disabled?: boolean; onChange(fileId: string): void }) {
  const link = useFileUrl(props.fileId);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const pick = async (file: File | undefined) => {
    if (!file) return;
    setBusy(true);
    setError(null);
    try {
      const info = await uploadFile(file);
      props.onChange(info.id!);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Box>
      <Typography variant="body2" gutterBottom>
        {props.label}
      </Typography>
      <Box
        sx={{
          height: 96,
          border: 1,
          borderColor: 'divider',
          borderRadius: 1,
          display: 'grid',
          placeItems: 'center',
          bgcolor: 'background.default',
          mb: 1,
        }}
      >
        {busy || link.isFetching ? (
          <CircularProgress size={24} />
        ) : link.data?.url ? (
          <img src={link.data.url} alt={props.label} style={{ maxHeight: 88, maxWidth: '100%' }} />
        ) : (
          <Typography variant="caption" color="text.secondary">
            Not uploaded
          </Typography>
        )}
      </Box>
      {!props.disabled && (
        <Button component="label" size="small" startIcon={<UploadIcon />} disabled={busy}>
          {props.fileId ? 'Replace' : 'Upload'}
          <input
            hidden
            type="file"
            accept="image/png,image/jpeg"
            aria-label={`Upload ${props.label}`}
            onChange={(e) => void pick(e.target.files?.[0])}
          />
        </Button>
      )}
      {error && (
        <Typography variant="caption" color="error" sx={{ display: 'block' }}>
          {error}
        </Typography>
      )}
    </Box>
  );
}
