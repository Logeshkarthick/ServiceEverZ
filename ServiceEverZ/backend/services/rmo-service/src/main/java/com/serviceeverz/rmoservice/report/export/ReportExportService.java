package com.serviceeverz.rmoservice.report.export;
 
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportRow;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
 
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;
 
@Service
public class ReportExportService {
 
    private static final String[] HEADERS = {
            "Project Code", "Project Name", "Client", "Resource Owner",
            "L1 Manager", "L2 Manager", "Status", "Business Unit", "Department",
            "Start Date", "End Date", "Duration (days)", "Total Members",
            "Primary Members", "Secondary Members", "Created Date", "Updated Date"
    };
 
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
 
    public byte[] toCsv(List<ProjectStatusReportRow> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", quoteAll(HEADERS))).append("\n");
 
        for (ProjectStatusReportRow r : rows) {
            String[] values = {
                    n(r.getProjectCode()), n(r.getProjectName()), n(r.getClient()),
                    n(r.getResourceOwnerName()), n(r.getL1ManagerName()), n(r.getL2ManagerName()),
                    n(r.getStatus()), n(r.getBusinessUnit()), n(r.getDepartment()),
                    r.getStartDate() != null ? r.getStartDate().format(DATE_FMT) : "",
                    r.getEndDate() != null ? r.getEndDate().format(DATE_FMT) : "",
                    r.getDurationDays() != null ? String.valueOf(r.getDurationDays()) : "",
                    String.valueOf(r.getTotalMembers()),
                    String.valueOf(r.getPrimaryMembers()),
                    String.valueOf(r.getSecondaryMembers()),
                    r.getCreatedDate() != null ? r.getCreatedDate().format(DATETIME_FMT) : "",
                    r.getUpdatedDate() != null ? r.getUpdatedDate().format(DATETIME_FMT) : "",
            };
            sb.append(String.join(",", quoteAll(values))).append("\n");
        }
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
 
    private String[] quoteAll(String[] values) {
        String[] out = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = "\"" + values[i].replace("\"", "\"\"") + "\"";
        }
        return out;
    }
 
    private String n(String s) { return s == null ? "" : s; }
 
    public byte[] toExcel(List<ProjectStatusReportRow> rows) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Project Status Report");
 
            CellStyle headerStyle = wb.createCellStyle();
            Font headerFont = wb.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
 
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }
 
            int rowIdx = 1;
            for (ProjectStatusReportRow r : rows) {
                Row row = sheet.createRow(rowIdx++);
                int c = 0;
                row.createCell(c++).setCellValue(n(r.getProjectCode()));
                row.createCell(c++).setCellValue(n(r.getProjectName()));
                row.createCell(c++).setCellValue(n(r.getClient()));
                row.createCell(c++).setCellValue(n(r.getResourceOwnerName()));
                row.createCell(c++).setCellValue(n(r.getL1ManagerName()));
                row.createCell(c++).setCellValue(n(r.getL2ManagerName()));
                row.createCell(c++).setCellValue(n(r.getStatus()));
                row.createCell(c++).setCellValue(n(r.getBusinessUnit()));
                row.createCell(c++).setCellValue(n(r.getDepartment()));
                row.createCell(c++).setCellValue(r.getStartDate() != null ? r.getStartDate().format(DATE_FMT) : "");
                row.createCell(c++).setCellValue(r.getEndDate() != null ? r.getEndDate().format(DATE_FMT) : "");
                row.createCell(c++).setCellValue(r.getDurationDays() != null ? r.getDurationDays() : 0);
                row.createCell(c++).setCellValue(r.getTotalMembers());
                row.createCell(c++).setCellValue(r.getPrimaryMembers());
                row.createCell(c++).setCellValue(r.getSecondaryMembers());
                row.createCell(c++).setCellValue(r.getCreatedDate() != null ? r.getCreatedDate().format(DATETIME_FMT) : "");
                row.createCell(c).setCellValue(r.getUpdatedDate() != null ? r.getUpdatedDate().format(DATETIME_FMT) : "");
            }
 
            for (int i = 0; i < HEADERS.length; i++) sheet.autoSizeColumn(i);
 
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate Excel report", e);
        }
    }
 
    public byte[] toPdf(List<ProjectStatusReportRow> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            com.lowagie.text.Document document = new com.lowagie.text.Document(
                    com.lowagie.text.PageSize.A4.rotate(), 24, 24, 30, 30);
            com.lowagie.text.pdf.PdfWriter.getInstance(document, out);
            document.open();
 
            com.lowagie.text.Font titleFont = new com.lowagie.text.Font(
                    com.lowagie.text.Font.HELVETICA, 16, com.lowagie.text.Font.BOLD);
            com.lowagie.text.Paragraph title = new com.lowagie.text.Paragraph("Project Status Report", titleFont);
            title.setSpacingAfter(12);
            document.add(title);
 
            com.lowagie.text.pdf.PdfPTable table = new com.lowagie.text.pdf.PdfPTable(HEADERS.length);
            table.setWidthPercentage(100);
 
            com.lowagie.text.Font headFont = new com.lowagie.text.Font(
                    com.lowagie.text.Font.HELVETICA, 8, com.lowagie.text.Font.BOLD, java.awt.Color.WHITE);
            for (String h : HEADERS) {
                com.lowagie.text.pdf.PdfPCell cell = new com.lowagie.text.pdf.PdfPCell(new com.lowagie.text.Phrase(h, headFont));
                cell.setBackgroundColor(new java.awt.Color(0x27, 0x23, 0x5C));
                cell.setPadding(4);
                table.addCell(cell);
            }
 
            com.lowagie.text.Font cellFont = new com.lowagie.text.Font(com.lowagie.text.Font.HELVETICA, 7.5f);
            for (ProjectStatusReportRow r : rows) {
                String[] values = {
                        n(r.getProjectCode()), n(r.getProjectName()), n(r.getClient()),
                        n(r.getResourceOwnerName()), n(r.getL1ManagerName()), n(r.getL2ManagerName()),
                        n(r.getStatus()), n(r.getBusinessUnit()), n(r.getDepartment()),
                        r.getStartDate() != null ? r.getStartDate().format(DATE_FMT) : "",
                        r.getEndDate() != null ? r.getEndDate().format(DATE_FMT) : "",
                        r.getDurationDays() != null ? String.valueOf(r.getDurationDays()) : "",
                        String.valueOf(r.getTotalMembers()),
                        String.valueOf(r.getPrimaryMembers()),
                        String.valueOf(r.getSecondaryMembers()),
                        r.getCreatedDate() != null ? r.getCreatedDate().format(DATETIME_FMT) : "",
                        r.getUpdatedDate() != null ? r.getUpdatedDate().format(DATETIME_FMT) : "",
                };
                for (String v : values) {
                    com.lowagie.text.pdf.PdfPCell cell = new com.lowagie.text.pdf.PdfPCell(new com.lowagie.text.Phrase(v, cellFont));
                    cell.setPadding(3);
                    table.addCell(cell);
                }
            }
 
            document.add(table);
            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate PDF report", e);
        }
    }
}
 