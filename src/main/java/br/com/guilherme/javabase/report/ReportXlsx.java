package br.com.guilherme.javabase.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import br.com.guilherme.javabase.report.ReportDefinition.Granularity;

/**
 * {@code .xlsx} do resultado, so' os dados. Numeros e datas saem como celulas tipadas, enum com o rotulo, sim/nao como
 * {@code Yes}/{@code No} e valor ausente como celula vazia. Texto e' sempre celula de texto (nunca formula), e o que
 * comeca como uma ganha o {@code quotePrefix}, para continuar texto tambem depois de editado na planilha.
 */
final class ReportXlsx {

    private static final int MIN_WIDTH = 10;
    private static final int MAX_WIDTH = 60;

    private ReportXlsx() {
    }

    static byte[] write(final ReportSubject subject, final ReportDtos.Result result) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            new Writer(workbook, subject, result).write();
            workbook.write(out);
            return out.toByteArray();
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final class Writer {

        private final ReportSubject subject;
        private final ReportDtos.Result result;
        private final Sheet sheet;
        private final CellStyle header;
        private final CellStyle quoted;
        private final CellStyle day;
        private final CellStyle month;
        private final CellStyle dateTime;
        // Largura pelo texto: autoSizeColumn precisa de fontes instaladas, que a imagem do servico pode nao ter.
        private final int[] widths;

        private Writer(final Workbook workbook, final ReportSubject subject, final ReportDtos.Result result) {
            this.subject = subject;
            this.result = result;
            sheet = workbook.createSheet("Report");
            widths = new int[result.columns().size()];
            final Font bold = workbook.createFont();
            bold.setBold(true);
            header = workbook.createCellStyle();
            header.setFont(bold);
            quoted = workbook.createCellStyle();
            quoted.setQuotePrefixed(true);
            day = format(workbook, "yyyy-mm-dd");
            month = format(workbook, "mmm yyyy");
            dateTime = format(workbook, "yyyy-mm-dd hh:mm:ss");
        }

        private static CellStyle format(final Workbook workbook, final String pattern) {
            final CellStyle style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat(pattern));
            return style;
        }

        private void write() {
            final Row titles = sheet.createRow(0);
            for (int i = 0; i < widths.length; i++) {
                final Cell cell = text(titles, i, result.columns().get(i).label());
                cell.setCellStyle(header);
            }
            int number = 1;
            for (final List<Object> values : result.rows()) {
                final Row row = sheet.createRow(number++);
                for (int i = 0; i < values.size(); i++)
                    cell(row, i, result.columns().get(i), values.get(i));
            }
            sheet.createFreezePane(0, 1);
            for (int i = 0; i < widths.length; i++)
                sheet.setColumnWidth(i, Math.clamp(widths[i] + 2L, MIN_WIDTH, MAX_WIDTH) * 256);
        }

        private void cell(final Row row, final int index, final ReportDtos.Column column, final Object value) {
            if (value == null)
                return;
            if (value instanceof final Number number) {
                row.createCell(index).setCellValue(number.doubleValue());
                fit(index, value.toString().length());
            } else if (value instanceof final Boolean flag) {
                text(row, index, flag ? "Yes" : "No");
            } else if (!column.type().isDate() || !date(row, index, column.granularity(), value.toString())) {
                text(row, index, column.type() == ReportFieldType.ENUM
                        ? subject.field(column.key()).optionLabel(value.toString())
                        : value.toString());
            }
        }

        // Falso para o que o Excel nao representa como data (antes de 1900): sai como texto.
        private boolean date(final Row row, final int index, final Granularity granularity, final String value) {
            try {
                if (granularity == Granularity.YEAR) {
                    row.createCell(index).setCellValue(Integer.parseInt(value));
                    fit(index, value.length());
                    return true;
                }
                final boolean time = value.indexOf('T') >= 0;
                final LocalDateTime moment = time ? LocalDateTime.parse(value)
                        : LocalDate.parse(granularity == Granularity.MONTH ? value + "-01" : value).atStartOfDay();
                if (moment.getYear() < 1900)
                    return false;
                final Cell cell = row.createCell(index);
                cell.setCellValue(moment);
                cell.setCellStyle(time ? dateTime : granularity == Granularity.MONTH ? month : day);
                fit(index, time ? 19 : 10);
                return true;
            } catch (final DateTimeParseException | NumberFormatException e) {
                return false;
            }
        }

        private Cell text(final Row row, final int index, final String value) {
            final int max = SpreadsheetVersion.EXCEL2007.getMaxTextLength();
            final String safe = value.length() > max ? value.substring(0, max) : value;
            final Cell cell = row.createCell(index);
            cell.setCellValue(safe);
            if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0)
                cell.setCellStyle(quoted);
            fit(index, safe.length());
            return cell;
        }

        private void fit(final int index, final int length) {
            widths[index] = Math.max(widths[index], length);
        }
    }
}
