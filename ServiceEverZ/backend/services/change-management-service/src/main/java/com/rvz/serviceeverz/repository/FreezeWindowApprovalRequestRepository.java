package com.rvz.serviceeverz.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.rvz.serviceeverz.entity.FreezeWindowApprovalRequest;
import com.rvz.serviceeverz.enums.FreezeApprovalStatus;

import java.util.List;

@Repository
public interface FreezeWindowApprovalRequestRepository extends JpaRepository<FreezeWindowApprovalRequest, Long> {
    List<FreezeWindowApprovalRequest> findAllByStatus(FreezeApprovalStatus status);
    List<FreezeWindowApprovalRequest> findAllByRequestedByManagerId(Long managerId);
}
