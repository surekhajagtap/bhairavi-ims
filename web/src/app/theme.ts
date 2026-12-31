import { createTheme } from '@mui/material/styles';
import type {} from '@mui/x-data-grid/themeAugmentation';

const v = (name: string) => `var(--bh-${name})`;

const status = (name: 'good' | 'bad' | 'soon' | 'calm') => ({
  main: v(name),
  light: v(name),
  dark: v(name),
  contrastText: v('surface'),
});

const tag = (name: 'good' | 'bad' | 'soon' | 'calm') => ({ backgroundColor: v(`${name}-bg`), color: v(name) });

/**
 * Material UI theme. It holds no colours of its own: everything points to the variables in styles/tokens.css,
 * so changing a colour there changes every screen.
 */
export const theme = createTheme({
  cssVariables: { nativeColor: true },
  palette: {
    primary: { main: v('brand'), light: v('brand-hover'), dark: v('brand-hover'), contrastText: v('on-brand') },
    secondary: { main: v('action'), light: v('action'), dark: v('action-hover'), contrastText: v('on-action') },
    success: status('good'),
    error: status('bad'),
    warning: status('soon'),
    info: status('calm'),
    text: { primary: v('text'), secondary: v('text-soft'), disabled: v('text-disabled') },
    background: { default: v('page'), paper: v('surface') },
    divider: v('line'),
  },
  typography: {
    fontFamily: v('font'),
    fontSize: 15,
    body1: { fontSize: 15 },
    body2: { fontSize: 14 },
    caption: { fontSize: 14 },
    h4: { fontSize: 32, fontWeight: 300, letterSpacing: '-0.02em', lineHeight: 1.15 },
    h5: { fontSize: 32, fontWeight: 300, letterSpacing: '-0.02em', lineHeight: 1.15 },
    h6: { fontSize: 18, fontWeight: 500, lineHeight: 1.25 },
    subtitle1: { fontSize: 18, fontWeight: 500, lineHeight: 1.25 },
    subtitle2: { fontSize: 15, fontWeight: 600 },
    button: { fontSize: 15, fontWeight: 500, textTransform: 'none' },
  },
  shape: { borderRadius: 10 },
  components: {
    MuiButton: {
      defaultProps: { disableElevation: true },
      styleOverrides: {
        root: {
          borderRadius: v('radius-button'),
          minHeight: 44,
          padding: '6px 18px',
          whiteSpace: 'nowrap',
          variants: [
            // The main action is yellow on every screen. Delete and similar buttons keep their own colour.
            {
              props: { variant: 'contained', color: 'primary' },
              style: {
                backgroundColor: v('action'),
                color: v('on-action'),
                fontWeight: 600,
                '&:hover': { backgroundColor: v('action-hover') },
              },
            },
            {
              props: { variant: 'outlined', color: 'primary' },
              style: {
                borderColor: v('line-button'),
                backgroundColor: v('surface'),
                '&:hover': { borderColor: v('line-button'), backgroundColor: v('surface-soft') },
              },
            },
            { props: { size: 'small' }, style: { minHeight: 36, padding: '4px 12px', fontSize: 14 } },
            { props: { variant: 'text' }, style: { paddingLeft: 12, paddingRight: 12 } },
          ],
        },
      },
    },
    MuiPaper: { defaultProps: { variant: 'outlined' }, styleOverrides: { rounded: { borderRadius: v('radius-card') } } },
    MuiAlert: {
      styleOverrides: {
        root: {
          borderRadius: v('radius-input'),
          variants: (['success', 'error', 'warning', 'info'] as const).map((severity) => ({
            props: { severity, variant: 'standard' as const },
            style: {
              ...tag(({ success: 'good', error: 'bad', warning: 'soon', info: 'calm' } as const)[severity]),
              '& .MuiAlert-icon': { color: 'inherit' },
            },
          })),
        },
      },
    },
    // Most screens write color="text.secondary", which Material UI 9 no longer understands by itself.
    MuiTypography: { styleOverrides: { root: { variants: [{ props: { color: 'text.secondary' }, style: { color: v('text-soft') } }] } } },
    MuiPopover: { styleOverrides: { paper: { boxShadow: v('shadow') } } },
    MuiTab: { styleOverrides: { root: { fontSize: 15, minHeight: 48 } } },
    MuiTabs: { styleOverrides: { indicator: { height: 3 } } },
    MuiLink: { styleOverrides: { root: { color: v('link'), fontWeight: 500, textUnderlineOffset: 3 } } },
    MuiChip: {
      styleOverrides: {
        root: {
          borderRadius: v('radius-tag'),
          fontWeight: 600,
          fontSize: 14,
          variants: [
            { props: { variant: 'filled', color: 'success' }, style: tag('good') },
            { props: { variant: 'filled', color: 'error' }, style: tag('bad') },
            { props: { variant: 'filled', color: 'warning' }, style: tag('soon') },
            { props: { variant: 'filled', color: 'info' }, style: tag('calm') },
            { props: { variant: 'filled', color: 'default' }, style: tag('calm') },
          ],
        },
      },
    },
    MuiToggleButtonGroup: { styleOverrides: { root: { borderRadius: v('radius-button') } } },
    MuiToggleButton: {
      styleOverrides: {
        root: {
          textTransform: 'none',
          fontSize: 15,
          minHeight: 44,
          padding: '6px 16px',
          borderRadius: v('radius-button'),
          borderColor: v('line-input'),
          color: v('text'),
          '&.Mui-selected, &.Mui-selected:hover': { backgroundColor: v('brand'), color: v('on-brand'), fontWeight: 600 },
        },
      },
    },

    // Form fields: a bold label above the box instead of a label inside its border.
    MuiTextField: { defaultProps: { size: 'small', fullWidth: true } },
    MuiSelect: { defaultProps: { displayEmpty: true } }, // the label is above, so show choices such as "All accounts"
    MuiInputLabel: {
      defaultProps: { shrink: true },
      styleOverrides: {
        root: {
          variants: [
            {
              props: { variant: 'outlined' },
              style: {
                position: 'static',
                transform: 'none',
                maxWidth: 'none',
                marginBottom: 6,
                fontSize: 15,
                fontWeight: 600,
                lineHeight: 1.5,
                whiteSpace: 'normal',
                color: v('text'),
                '&.Mui-focused': { color: v('text') },
                '&.Mui-error': { color: v('bad') },
              },
            },
          ],
        },
      },
    },
    MuiOutlinedInput: {
      defaultProps: { notched: false },
      styleOverrides: {
        root: {
          minHeight: 46,
          backgroundColor: v('surface'),
          '&:hover:not(.Mui-disabled):not(.Mui-error) .MuiOutlinedInput-notchedOutline': { borderColor: v('brand') },
        },
        notchedOutline: { borderColor: v('line-input'), top: 0, '& legend': { display: 'none' } },
      },
    },
    MuiFormHelperText: { styleOverrides: { root: { fontSize: 14, marginLeft: 0 } } },

    MuiTableCell: {
      styleOverrides: {
        root: { borderBottomColor: v('line-soft') },
        head: { backgroundColor: v('table-head'), color: v('text-soft'), fontWeight: 600 },
      },
    },
    MuiDataGrid: {
      defaultProps: { rowHeight: 48, columnHeaderHeight: 42 },
      styleOverrides: {
        root: {
          '& .MuiDataGrid-columnHeaders [role="row"], & .MuiDataGrid-columnHeader': { backgroundColor: v('table-head') },
          '& .MuiDataGrid-cell': { borderTop: `1px solid ${v('line-soft')}` },
          borderRadius: v('radius-card'),
          fontSize: 15,
        },
        columnHeaderTitle: { fontWeight: 600, color: v('text-soft') },
        row: { '&:hover': { backgroundColor: v('row-hover') } },
      },
    },
  },
});
