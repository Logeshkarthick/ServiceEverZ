package com.relevantz.ticketservice.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.relevantz.ticketservice.model.ResourceStatus;
import com.relevantz.ticketservice.model.SupportResource;

public interface SupportResourceRepository extends JpaRepository<SupportResource, Long> {

    List<SupportResource> findAllByOrderByResourceNameAsc();

    List<SupportResource> findByStatus(ResourceStatus status);

    Optional<SupportResource> findByEmployeeId(String employeeId);

    Optional<SupportResource> findByUserId(Long userId);

    @Query("SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END " +
           "FROM SupportResource r WHERE r.userId = :userId AND r.status = 'AVAILABLE'")
    boolean isUserAvailable(@Param("userId") Long userId);

    @Query("SELECT r.userId FROM SupportResource r WHERE r.status = 'ON_LEAVE' AND r.userId IS NOT NULL")
    List<Long> findUserIdsOnLeave();
}
