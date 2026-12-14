package com.serviceeverz.rmoservice.report.service;
 
import com.serviceeverz.rmoservice.report.dto.PagedResponse;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportFilter;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportRow;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusSummary;
 
import java.util.List;
 
public interface IProjectStatusReportService {
 
    PagedResponse<ProjectStatusReportRow> getReport(ProjectStatusReportFilter filter);
 
    List<ProjectStatusReportRow> getReportForExport(ProjectStatusReportFilter filter);
 
    ProjectStatusSummary getSummary(ProjectStatusReportFilter filter);
}
 