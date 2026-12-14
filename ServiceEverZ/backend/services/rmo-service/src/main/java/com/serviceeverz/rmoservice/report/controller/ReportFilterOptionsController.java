package com.serviceeverz.rmoservice.report.controller;
 
import com.serviceeverz.rmoservice.project.repository.ProjectRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
 
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
 
@RestController
@RequestMapping("/api/v1/rmo/reports/project-status/filter-options")
@PreAuthorize("hasAuthority('RMO')")
public class ReportFilterOptionsController {
 
    private final ProjectRepository projectRepository;
 
    public ReportFilterOptionsController(ProjectRepository projectRepository) {
        this.projectRepository = projectRepository;
    }
 
    @GetMapping
    public ResponseEntity<Map<String, List<String>>> getFilterOptions() {
        List<String> clients = distinct(projectRepository.findAll().stream()
                .map(p -> p.getClient()));
        List<String> businessUnits = distinct(projectRepository.findAll().stream()
                .map(p -> p.getBusinessUnit()));
        List<String> departments = distinct(projectRepository.findAll().stream()
                .map(p -> p.getDepartment()));
 
        return ResponseEntity.ok(Map.of(
                "clients", clients,
                "businessUnits", businessUnits,
                "departments", departments
        ));
    }
 
    private List<String> distinct(java.util.stream.Stream<String> stream) {
        return stream.filter(s -> s != null && !s.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }
}
 