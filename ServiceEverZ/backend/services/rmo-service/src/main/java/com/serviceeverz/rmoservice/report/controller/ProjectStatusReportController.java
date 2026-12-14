package com.serviceeverz.rmoservice.report.controller;
 
import com.serviceeverz.rmoservice.report.dto.PagedResponse;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportFilter;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportRow;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusSummary;
import com.serviceeverz.rmoservice.report.export.ReportExportService;
import com.serviceeverz.rmoservice.report.service.IProjectStatusReportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
 
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
 
@RestController
@RequestMapping("/api/v1/rmo/reports/project-status")
@PreAuthorize("hasAuthority('RMO')")
public class ProjectStatusReportController {
 
    private final IProjectStatusReportService reportService;
    private final ReportExportService exportService;
 
    public ProjectStatusReportController(IProjectStatusReportService reportService,
                                          ReportExportService exportService) {
        this.reportService = reportService;
        this.exportService = exportService;
    }
 
    @GetMapping
    public ResponseEntity<PagedResponse<ProjectStatusReportRow>> getReport(ProjectStatusReportFilter filter) {
        return ResponseEntity.ok(reportService.getReport(filter));
    }
 
    @GetMapping("/summary")
    public ResponseEntity<ProjectStatusSummary> getSummary(ProjectStatusReportFilter filter) {
        return ResponseEntity.ok(reportService.getSummary(filter));
    }
 
    @GetMapping("/export/csv")
    public ResponseEntity<byte[]> exportCsv(ProjectStatusReportFilter filter) {
        List<ProjectStatusReportRow> rows = reportService.getReportForExport(filter);
        byte[] body = exportService.toCsv(rows);
        return fileResponse(body, "project-status-report.csv", "text/csv");
    }
 
    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(ProjectStatusReportFilter filter) {
        List<ProjectStatusReportRow> rows = reportService.getReportForExport(filter);
        byte[] body = exportService.toExcel(rows);
        return fileResponse(body, "project-status-report.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }
 
    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(ProjectStatusReportFilter filter) {
        List<ProjectStatusReportRow> rows = reportService.getReportForExport(filter);
        byte[] body = exportService.toPdf(rows);
        return fileResponse(body, "project-status-report.pdf", "application/pdf");
    }
 
    private ResponseEntity<byte[]> fileResponse(byte[] body, String filenamePrefix, String contentType) {
        String stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String filename = filenamePrefix.replace(".", "-" + stamp + ".");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(contentType))
                .body(body);
    }
}
 