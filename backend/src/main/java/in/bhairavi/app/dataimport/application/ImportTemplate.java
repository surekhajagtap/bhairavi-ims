package in.bhairavi.app.dataimport.application;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** The Excel template: an instructions sheet in plain words and three empty sheets with the columns. */
@Component
public class ImportTemplate {

    private static final String[] INSTRUCTIONS = {
        "HOW TO FILL THIS FILE",
        "",
        "Use this file only once, before you start using the app, to bring in the records you already have.",
        "Fill the three sheets: \"Cheque books\", \"Investors\", \"Investments\". Columns with * must be filled.",
        "Do not change the sheet names or the first row (the column names). One record per row.",
        "",
        "Cheque books: one row per cheque book. Write cheque numbers exactly as printed, with the zeros in front",
        "  (for example 009661). The columns for cheque numbers, mobile and account numbers are set to Text.",
        "",
        "Investors: one row per investor. The mobile number is used to link the investments to the investor.",
        "  Dates like 27/08/1980. Aadhaar 12 digits, PAN like ABCDE1234F. Marathi name in Marathi letters.",
        "",
        "Investments: one row per running investment, from the paper note.",
        "  Ref. No.: exactly as on the paper note, for example MOIN027/2025. The app keeps it and continues after",
        "  the highest number (the next new one becomes MOIN028/2025, or MOIN001 of a new year).",
        "  Type: Monthly or Fixed. Amount in rupees, e.g. 1000000. Return rate in % (2 means 2%).",
        "  Rate per: month or year (empty = month). Paid every: month, 3 months, year (empty = month).",
        "  Months: empty = no fixed end (notice days, empty = 30). Fixed term: Months and Amount at maturity.",
        "  Money received by / Pay returns by: Cash, Cheque, UPI, NEFT or PhonePe.",
        "  Security cheque no: the firm's cheque given to the investor; it must be in a cheque book above",
        "  (or already in the app). Cheque account number: only if the same cheque number is in two books.",
        "  Returns paid up to: the last date until which all returns were already paid. Those payouts are",
        "  marked paid (\"Before the app\"); later ones show as due.",
        "",
        "Then in the app: Settings → Import → choose this file → Check. Every problem is listed with the sheet and",
        "row. Correct the file and check again. When there is no problem, press Import: everything is saved, or",
        "nothing if anything goes wrong.",
        "",
        "EXAMPLE (do not type examples into the sheets):",
        "  Cheque books: Bank of Maharashtra | Lohoner | 60312255675 | MAHB0001234 | 009651 | 009700",
        "  Investors: Ramesh Shankar Patil | रमेश शंकर पाटील | 9822012345 | | At Post Lohoner | 15/03/1980",
        "  Investments: 9822012345 | MOIN027/2025 | Monthly | 27/08/2025 | 1000000 | NEFT | 2 | month | month | 6 |",
        "               | | 30 | | PhonePe | 009661 | | 06/11/2026",
    };

    public byte[] build() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle head = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            head.setFont(bold);
            head.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            CellStyle text = wb.createCellStyle();
            text.setDataFormat(wb.createDataFormat().getFormat("@"));

            Sheet help = wb.createSheet("Instructions");
            for (int i = 0; i < INSTRUCTIONS.length; i++) {
                help.createRow(i).createCell(0).setCellValue(INSTRUCTIONS[i]);
            }
            help.getRow(0).getCell(0).setCellStyle(head);
            help.setColumnWidth(0, 120 * 256);

            sheet(wb, Sheets.BOOKS, Sheets.BOOK_COLS, head, text, new int[] {2, 4, 5});
            sheet(wb, Sheets.INVESTORS, Sheets.INVESTOR_COLS, head, text, new int[] {2, 7, 9});
            Sheet inv = sheet(wb, Sheets.INVESTMENTS, Sheets.INVESTMENT_COLS, head, text, new int[] {0, 1, 15, 16});
            choices(inv, 2, "Monthly", "Fixed");
            choices(inv, 5, "Cash", "Cheque", "UPI", "NEFT", "PhonePe");
            choices(inv, 7, "month", "year");
            choices(inv, 8, "month", "3 months", "year");
            choices(inv, 14, "Cash", "Cheque", "UPI", "NEFT", "PhonePe");
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Sheet sheet(XSSFWorkbook wb, String name, String[] cols, CellStyle head, CellStyle text, int[] textCols) {
        Sheet s = wb.createSheet(name);
        Row h = s.createRow(0);
        for (int i = 0; i < cols.length; i++) {
            h.createCell(i).setCellValue(cols[i]);
            h.getCell(i).setCellStyle(head);
            s.setColumnWidth(i, Math.max(14, cols[i].length() + 4) * 256);
        }
        for (int c : textCols) {
            s.setDefaultColumnStyle(c, text);
        }
        s.createFreezePane(0, 1);
        return s;
    }

    private static void choices(Sheet s, int col, String... values) {
        DataValidationHelper helper = s.getDataValidationHelper();
        DataValidation v = helper.createValidation(helper.createExplicitListConstraint(values),
                new CellRangeAddressList(1, 2000, col, col));
        v.setShowErrorBox(true);
        s.addValidationData(v);
    }
}
