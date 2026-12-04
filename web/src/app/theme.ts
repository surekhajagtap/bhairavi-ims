import { createTheme } from '@mui/material/styles';

// Marathi text (investment notes, templates) needs a Devanagari-capable font; Noto Sans covers both.
export const theme = createTheme({
  palette: {
    primary: { main: '#7b1f2b' },
    secondary: { main: '#b8860b' },
    background: { default: '#f6f5f3' },
  },
  typography: {
    fontFamily: '"Noto Sans", "Noto Sans Devanagari", "Segoe UI", Roboto, Arial, sans-serif',
    h5: { fontWeight: 600 },
  },
  shape: { borderRadius: 8 },
  components: {
    MuiButton: { defaultProps: { disableElevation: true }, styleOverrides: { root: { textTransform: 'none' } } },
    MuiTextField: { defaultProps: { size: 'small', fullWidth: true } },
    MuiPaper: { defaultProps: { variant: 'outlined' } },
    MuiTab: { styleOverrides: { root: { textTransform: 'none' } } },
  },
});
