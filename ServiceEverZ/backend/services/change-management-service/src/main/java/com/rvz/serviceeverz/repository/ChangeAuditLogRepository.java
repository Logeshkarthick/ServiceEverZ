package com.rvz.serviceeverz.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.rvz.serviceeverz.entity.ChangeAuditLog;

import java.util.List;

@Repository
public interface ChangeAuditLogRepository extends JpaRepository<ChangeAuditLog, Long> {
    List<ChangeAuditLog> findAllByChangePlanIdOrderByPerformedAtAsc(Long changePlanId);

    // Audit rows hold a foreign key to change_plans, so they must be removed before the plan itself.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ChangeAuditLog a where a.changePlan.id = :changePlanId")
    void deleteByChangePlanId(@Param("changePlanId") Long changePlanId);
}
