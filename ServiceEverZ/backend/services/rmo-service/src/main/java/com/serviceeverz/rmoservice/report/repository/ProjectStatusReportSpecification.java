package com.serviceeverz.rmoservice.report.repository;
 
import com.serviceeverz.rmoservice.project.entity.Project;
import com.serviceeverz.rmoservice.report.dto.ProjectStatusReportFilter;
import com.serviceeverz.rmoservice.shared.enums.ProjectStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
 
import java.util.ArrayList;
import java.util.List;
 
public final class ProjectStatusReportSpecification {
 
    private ProjectStatusReportSpecification() {}
 
    public static Specification<Project> fromFilter(ProjectStatusReportFilter f) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
 
            if (f.getStatus() != null && !f.getStatus().isBlank()) {
                try {
                    predicates.add(cb.equal(root.get("status"), ProjectStatus.valueOf(f.getStatus().toUpperCase())));
                } catch (IllegalArgumentException ignored) {
                    predicates.add(cb.disjunction());
                }
            }
            if (f.getClient() != null && !f.getClient().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("client")), "%" + f.getClient().toLowerCase() + "%"));
            }
            if (f.getResourceOwnerId() != null) {
                predicates.add(cb.equal(root.get("resourceOwnerId"), f.getResourceOwnerId()));
            }
            if (f.getL1ManagerId() != null) {
                predicates.add(cb.equal(root.get("l1ManagerId"), f.getL1ManagerId()));
            }
            if (f.getL2ManagerId() != null) {
                predicates.add(cb.equal(root.get("l2ManagerId"), f.getL2ManagerId()));
            }
            if (f.getDepartment() != null && !f.getDepartment().isBlank()) {
                predicates.add(cb.equal(root.get("department"), f.getDepartment()));
            }
            if (f.getBusinessUnit() != null && !f.getBusinessUnit().isBlank()) {
                predicates.add(cb.equal(root.get("businessUnit"), f.getBusinessUnit()));
            }
            if (f.getProjectName() != null && !f.getProjectName().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("projectName")), "%" + f.getProjectName().toLowerCase() + "%"));
            }
            if (f.getStartDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("projectStartDate"), f.getStartDate()));
            }
            if (f.getEndDate() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("projectEndDate"), f.getEndDate()));
            }
 
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
 