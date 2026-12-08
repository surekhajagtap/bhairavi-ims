package in.bhairavi.app.cheque.application;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.cheque.domain.BankAccount;
import in.bhairavi.app.cheque.domain.ChequeLeaf;
import in.bhairavi.app.cheque.domain.LeafColour;
import in.bhairavi.app.cheque.domain.LeafStatus;
import in.bhairavi.app.cheque.infra.ChequeLeafRepository;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * CHQ-07: the register in the client's Excel format. One sheet per bank account; per cheque book a block titled with
 * its range ("6276-6325"), then the columns Cheque Date, Chq Maturity Date, Cheque No., Cheque Issue To, Amount,
 * Remark. A blank date of an issued cheque is written as BLANK. Rows are filled green / red as chosen (CHQ-05).
 */
@Component
public class ChequeExcelExport {

    static final String[] HEADERS = {"Cheque Date", "Chq Maturity Date", "Cheque No.", "Cheque Issue To", "Amount", "Remark"};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ChequeService service;
    private final ChequeLeafRepository leaves;

    ChequeExcelExport(ChequeService service, ChequeLeafRepository leaves) {
        this.service = service;
        this.leaves = leaves;
    }

    /** All books, or only those of one account. */
    @Transactional(readOnly = true)
    public byte[] export(UUID bankAccountId) {
        Map<UUID, List<ChequeService.BookView>> byAccount = new LinkedHashMap<>();
        for (ChequeService.BookView b : service.books(bankAccountId)) {
            byAccount.computeIfAbsent(b.account().getId(), k -> new java.util.ArrayList<>()).add(b);
        }
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles st = new Styles(wb);
            if (byAccount.isEmpty()) {
                wb.createSheet("Cheques").createRow(0).createCell(0).setCellValue("No cheque books yet.");
            }
            for (List<ChequeService.BookView> accountBooks : byAccount.values()) {
                BankAccount a = accountBooks.get(0).account();
                Sheet sheet = wb.createSheet(uniqueName(wb, a.label()));
                int r = 0;
                for (ChequeService.BookView b : accountBooks) {
                    r = block(sheet, r, b, st);
                    r++; // blank row between books
                }
                int[] widths = {14, 18, 12, 34, 16, 40};
                for (int c = 0; c < widths.length; c++) {
                    sheet.setColumnWidth(c, widths[c] * 256);
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private int block(Sheet sheet, int r, ChequeService.BookView b, Styles st) {
        Row title = sheet.createRow(r);
        Cell t = title.createCell(0);
        t.setCellValue(b.book().range());
        t.setCellStyle(st.title);
        for (int c = 1; c < HEADERS.length; c++) {
            title.createCell(c).setCellStyle(st.title);
        }
        sheet.addMergedRegion(new CellRangeAddress(r, r, 0, HEADERS.length - 1));
        r++;
        Row head = sheet.createRow(r++);
        for (int c = 0; c < HEADERS.length; c++) {
            Cell h = head.createCell(c);
            h.setCellValue(HEADERS[c]);
            h.setCellStyle(st.header);
        }
        for (ChequeLeaf l : leaves.findByBookIdOrderByChequeNo(b.book().getId())) {
            Row row = sheet.createRow(r++);
            boolean issued = l.getStatus() != LeafStatus.AVAILABLE && l.getPurpose() != null;
            CellStyle text = st.text(l.getColour());
            CellStyle money = st.money(l.getColour());
            cell(row, 0, issued ? date(l.getChequeDate()) : "", text);
            cell(row, 1, issued ? date(l.getMaturityDate()) : "", text);
            cell(row, 2, l.getChequeNo(), text);
            cell(row, 3, l.getIssuedTo() == null ? "" : l.getIssuedTo(), text);
            Cell amount = row.createCell(4);
            amount.setCellStyle(money);
            if (l.getAmount() != null) {
                amount.setCellValue(l.getAmount() / 100.0);
            }
            cell(row, 5, remark(l), text);
        }
        return r;
    }

    private static String date(java.time.LocalDate d) {
        return d == null ? "BLANK" : DATE.format(d);
    }

    /** The remark, with the status in front when it is not simply available or issued. */
    private static String remark(ChequeLeaf l) {
        String r = l.getRemark() == null ? "" : l.getRemark();
        if (l.getStatus() == LeafStatus.AVAILABLE || l.getStatus() == LeafStatus.ISSUED) {
            return r;
        }
        String status = ChequeService.label(l.getStatus()).toUpperCase(java.util.Locale.ROOT);
        return r.isEmpty() ? status : status + " – " + r;
    }

    private static void cell(Row row, int c, String value, CellStyle style) {
        Cell cell = row.createCell(c);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private static String uniqueName(XSSFWorkbook wb, String wanted) {
        String base = WorkbookUtil.createSafeSheetName(wanted.replace("·", "-"));
        String name = base;
        for (int i = 2; wb.getSheet(name) != null; i++) {
            name = WorkbookUtil.createSafeSheetName(base + " " + i);
        }
        return name;
    }

    /** Cell styles, created once per workbook (POI limits the number of styles). */
    private static final class Styles {
        final CellStyle title;
        final CellStyle header;
        private final Map<String, CellStyle> cache = new LinkedHashMap<>();
        private final XSSFWorkbook wb;

        Styles(XSSFWorkbook wb) {
            this.wb = wb;
            Font bold = wb.createFont();
            bold.setBold(true);
            title = wb.createCellStyle();
            title.setFont(bold);
            title.setAlignment(HorizontalAlignment.CENTER);
            border(title);
            header = wb.createCellStyle();
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            border(header);
        }

        CellStyle text(LeafColour colour) {
            return cache.computeIfAbsent("t" + colour, k -> fill(wb.createCellStyle(), colour));
        }

        CellStyle money(LeafColour colour) {
            return cache.computeIfAbsent("m" + colour, k -> {
                CellStyle s = fill(wb.createCellStyle(), colour);
                s.setDataFormat(wb.createDataFormat().getFormat("#,##,##0.00"));
                return s;
            });
        }

        private static CellStyle fill(CellStyle s, LeafColour colour) {
            border(s);
            if (colour != null) {
                s.setFillForegroundColor(colour == LeafColour.GREEN ? IndexedColors.LIGHT_GREEN.getIndex()
                        : IndexedColors.CORAL.getIndex());
                s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            return s;
        }

        private static void border(CellStyle s) {
            s.setBorderBottom(BorderStyle.THIN);
            s.setBorderTop(BorderStyle.THIN);
            s.setBorderLeft(BorderStyle.THIN);
            s.setBorderRight(BorderStyle.THIN);
        }
    }
}
