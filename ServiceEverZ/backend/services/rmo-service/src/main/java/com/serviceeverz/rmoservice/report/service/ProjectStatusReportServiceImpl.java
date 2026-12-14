package com.serviceeverz.rmoservice.report.service;
 
import com.serviceeverz.rmoservice.assignment.entity.ProjectMember;
import com.serviceeverz.rmoservice.assignment.repository.ProjectMemberRepository;
import com.serviceeverz.rmoservice.client.UserServiceClient;
import com.serviceeverz.rmoservice.client.dto.UserResponse;
import com.serviceeverz.rmoservice.project.entity.Project;
import com.serviceeverz.rmoservice.project.repository.ProjectRepository;
import com.serviceeverz.rmoservice.report.dto.PagedResponse;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportFilter;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportRow;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusSummary;
import com.serviceeverz.rmoservice.report.repository.ProjectStatusReportSpecification;
import com.serviceeverz.rmoservice.shared.enums.MembershipType;
import com.serviceeverz.rmoservice.shared.enums.ProjectStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
 
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
 
@Service
@Transactional(readOnly = true)
public class ProjectStatusReportServiceImpl implements IProjectStatusReportService {
 
    private static final Logger LOG = Logger.getLogger(ProjectStatusReportServiceImpl.class.getName());
 
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserServiceClient userServiceClient;
 
    public ProjectStatusReportServiceImpl(ProjectRepository projectRepository,
                                           ProjectMemberRepository projectMemberRepository,
                                           UserServiceClient userServiceClient) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userServiceClient = userServiceClient;
    }
 
    @Override
    public PagedResponse<ProjectStatusReportRow> getReport(ProjectStatusReportFilter filter) {
        Specification<Project> spec = ProjectStatusReportSpecification.fromFilter(filter);
 
        Sort.Direction dir = "desc".equalsIgnoreCase(filter.getSortDir()) ? Sort.Direction.DESC : Sort.Direction.ASC;
        String sortBy = mapSortField(filter.getSortBy());
        Pageable pageable = PageRequest.of(
                Math.max(filter.getPage(), 0),
                filter.getSize() <= 0 ? 10 : filter.getSize(),
                Sort.by(dir, sortBy));
 
        Page<Project> page = projectRepository.findAll(spec, pageable);
        List<ProjectStatusReportRow> rows = buildRows(page.getContent());
 
        Page<ProjectStatusReportRow> mapped = page.map(mapProjectToRowLookup(rows));
        return PagedResponse.from(mapped);
    }
 
    @Override
    public List<ProjectStatusReportRow> getReportForExport(ProjectStatusReportFilter filter) {
        Specification<Project> spec = ProjectStatusReportSpecification.fromFilter(filter);
        Sort.Direction dir = "desc".equalsIgnoreCase(filter.getSortDir()) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Sort sort = Sort.by(dir, mapSortField(filter.getSortBy()));
 
        List<Project> projects = projectRepository.findAll(spec, sort);
        return buildRows(projects);
    }
 
    @Override
    public ProjectStatusSummary getSummary(ProjectStatusReportFilter filter) {
        Specification<Project> spec = ProjectStatusReportSpecification.fromFilter(filter);
        List<Project> projects = projectRepository.findAll(spec);
 
        long total = projects.size();
        long active = projects.stream().filter(p -> p.getStatus() == ProjectStatus.ACTIVE).count();
        long onHold = projects.stream().filter(p -> p.getStatus() == ProjectStatus.ON_HOLD).count();
        long completed = projects.stream().filter(p -> p.getStatus() == ProjectStatus.COMPLETED).count();
        long closed = projects.stream().filter(p -> p.getStatus() == ProjectStatus.CLOSED).count();
 
        List<Long> projectIds = projects.stream().map(Project::getId).collect(Collectors.toList());
        long totalMembers = projectIds.isEmpty() ? 0
                : projectMemberRepository.findAll().stream()
                    .filter(m -> m.isActive() && projectIds.contains(m.getProjectId()))
                    .count();
 
        return new ProjectStatusSummary(total, active, onHold, completed, closed, totalMembers);
    }
 
    private String mapSortField(String field) {
        if (field == null) return "projectName";
        switch (field) {
            case "startDate": return "projectStartDate";
            case "endDate": return "projectEndDate";
            case "createdDate": return "createdAt";
            case "updatedDate": return "updatedAt";
            case "projectCode":
            case "client":
            case "status":
            case "businessUnit":
            case "department":
                return field;
            default:
                return "projectName";
        }
    }
 
    private List<ProjectStatusReportRow> buildRows(List<Project> projects) {
        Map<Long, UserResponse> usersById = resolveUserLookup();
 
        return projects.stream().map(p -> {
            ProjectStatusReportRow row = new ProjectStatusReportRow();
            row.setProjectId(p.getId());
            row.setProjectCode(p.getProjectCode());
            row.setProjectName(p.getProjectName());
            row.setClient(p.getClient());
 
            row.setResourceOwnerId(p.getResourceOwnerId());
            row.setResourceOwnerName(displayName(usersById.get(p.getResourceOwnerId())));
 
            row.setL1ManagerId(p.getL1ManagerId());
            row.setL1ManagerName(displayName(usersById.get(p.getL1ManagerId())));
 
            row.setL2ManagerId(p.getL2ManagerId());
            row.setL2ManagerName(displayName(usersById.get(p.getL2ManagerId())));
 
            row.setStatus(p.getStatus() != null ? p.getStatus().name() : null);
            row.setBusinessUnit(p.getBusinessUnit());
            row.setDepartment(p.getDepartment());
            row.setStartDate(p.getProjectStartDate());
            row.setEndDate(p.getProjectEndDate());
 
            if (p.getProjectStartDate() != null && p.getProjectEndDate() != null) {
                row.setDurationDays(ChronoUnit.DAYS.between(p.getProjectStartDate(), p.getProjectEndDate()));
            }
 
            List<ProjectMember> members = projectMemberRepository.findAll().stream()
                    .filter(m -> m.isActive() && m.getProjectId().equals(p.getId()))
                    .collect(Collectors.toList());
            row.setTotalMembers(members.size());
            row.setPrimaryMembers((int) members.stream().filter(m -> m.getMembershipType() == MembershipType.PRIMARY).count());
            row.setSecondaryMembers((int) members.stream().filter(m -> m.getMembershipType() == MembershipType.SECONDARY).count());
 
            row.setCreatedDate(p.getCreatedAt());
            row.setUpdatedDate(p.getUpdatedAt());
 
            return row;
        }).collect(Collectors.toList());
    }
 
    private Map<Long, UserResponse> resolveUserLookup() {
        try {
            return userServiceClient.getAllUsers().stream()
                    .collect(Collectors.toMap(UserResponse::getId, Function.identity(), (a, b) -> a));
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Could not resolve user names for report: " + e.getMessage(), e);
            return Map.of();
        }
    }
 
    private String displayName(UserResponse u) {
        if (u == null) return null;
        String first = u.getFirstName() != null ? u.getFirstName() : "";
        String last = u.getLastName() != null ? u.getLastName() : "";
        String full = (first + " " + last).trim();
        return full.isEmpty() ? u.getEmail() : full;
    }
 
    private Function<Project, ProjectStatusReportRow> mapProjectToRowLookup(List<ProjectStatusReportRow> rows) {
        Map<Long, ProjectStatusReportRow> byId = rows.stream()
                .collect(Collectors.toMap(ProjectStatusReportRow::getProjectId, Function.identity()));
        return project -> byId.get(project.getId());
    }
}
 