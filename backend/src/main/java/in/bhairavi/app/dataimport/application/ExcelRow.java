package in.bhairavi.app.dataimport.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;

/** One spreadsheet row read by column name, with plain-words errors for wrong values. */
final class ExcelRow {

    /** A value that cannot be used; the message says what to fix. */
    static final class BadValue extends RuntimeException {
        BadValue(String message) {
            super(message);
        }
    }

    private static final DataFormatter TEXT = new DataFormatter(java.util.Locale.ENGLISH);
    private static final DateTimeFormatter[] DATES = {DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ofPattern("d-M-uuuu"), DateTimeFormatter.ofPattern("d.M.uuuu"), DateTimeFormatter.ISO_LOCAL_DATE};

    final int number; // as Excel shows it (header = 1)
    private final Row row;
    private final Map<String, Integer> columns;

    ExcelRow(Row row, Map<String, Integer> columns) {
        this.row = row;
        this.number = row.getRowNum() + 1;
        this.columns = columns;
    }

    boolean blank() {
        for (int c : columns.values()) {
            if (!text(c).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private Cell cell(String column) {
        Integer c = columns.get(Sheets.key(column));
        return c == null ? null : row.getCell(c);
    }

    private String text(int c) {
        Cell cell = row.getCell(c);
        return cell == null ? "" : TEXT.formatCellValue(cell).strip();
    }

    /** Text as typed; numbers without ".0" (cheque and mobile numbers typed as numbers). */
    String text(String column) {
        Cell c = cell(column);
        if (c == null) {
            return "";
        }
        if (c.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(c)) {
            return new BigDecimal(String.valueOf(c.getNumericCellValue())).stripTrailingZeros().toPlainString();
        }
        return TEXT.formatCellValue(c).strip();
    }

    String required(String column) {
        String v = text(column);
        if (v.isEmpty()) {
            throw new BadValue("\"" + Sheets.key(column) + "\" is empty");
        }
        return v;
    }

    String optional(String column) {
        String v = text(column);
        return v.isEmpty() ? null : v;
    }

    LocalDate date(String column, boolean required) {
        Cell c = cell(column);
        if (c != null && c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().toLocalDate();
        }
        String v = text(column);
        if (v.isEmpty()) {
            if (required) {
                throw new BadValue("\"" + Sheets.key(column) + "\" is empty");
            }
            return null;
        }
        for (DateTimeFormatter f : DATES) {
            try {
                return LocalDate.parse(v, f);
            } catch (DateTimeParseException e) {
                // try the next way of writing a date
            }
        }
        throw new BadValue("\"" + Sheets.key(column) + "\": \"" + v + "\" is not a date (write it like 27/08/2025)");
    }

    /** Rupees ("10,00,000" or 1000000) → paise. */
    Long rupees(String column, boolean required) {
        BigDecimal d = decimal(column, required);
        if (d == null) {
            return null;
        }
        if (d.signum() <= 0) {
            throw new BadValue("\"" + Sheets.key(column) + "\" must be more than 0");
        }
        return d.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Percent ("2" or "1.5") → basis points. */
    Integer percent(String column) {
        BigDecimal d = decimal(column, false);
        return d == null ? null : d.movePointRight(2).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    Integer whole(String column) {
        BigDecimal d = decimal(column, false);
        if (d == null) {
            return null;
        }
        try {
            return d.intValueExact();
        } catch (ArithmeticException e) {
            throw new BadValue("\"" + Sheets.key(column) + "\" must be a whole number");
        }
    }

    private BigDecimal decimal(String column, boolean required) {
        String v = text(column).replace(",", "").replace("₹", "").replace("%", "").replace("/-", "").strip();
        if (v.isEmpty()) {
            if (required) {
                throw new BadValue("\"" + Sheets.key(column) + "\" is empty");
            }
            return null;
        }
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            throw new BadValue("\"" + Sheets.key(column) + "\": \"" + v + "\" is not a number");
        }
    }

    /** A choice from a short list, e.g. "Cash" → CASH. */
    String choice(String column, Map<String, String> words, boolean required, String fallback) {
        String v = text(column);
        if (v.isEmpty()) {
            if (required && fallback == null) {
                throw new BadValue("\"" + Sheets.key(column) + "\" is empty");
            }
            return fallback;
        }
        String found = words.get(v.toLowerCase(java.util.Locale.ROOT).replace(" ", ""));
        if (found == null) {
            throw new BadValue("\"" + Sheets.key(column) + "\": \"" + v + "\" is not one of the choices");
        }
        return found;
    }
}
