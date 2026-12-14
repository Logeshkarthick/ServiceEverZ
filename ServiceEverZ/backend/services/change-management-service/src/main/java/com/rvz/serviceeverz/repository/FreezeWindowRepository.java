package com.rvz.serviceeverz.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.rvz.serviceeverz.entity.FreezeWindow;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface FreezeWindowRepository extends JpaRepository<FreezeWindow, Long> {
    @Query("SELECT f FROM FreezeWindow f WHERE f.freezeStart <= :now AND f.freezeEnd >= :now ORDER BY f.freezeStart ASC")
    List<FreezeWindow> findActiveFreezeWindows(@Param("now") LocalDateTime now);

    /**
     * Any freeze window that overlaps the given [start, end] range.
     * Used by the jBPM CAB process's "FreezeConflictCheck" decision node (see
     * FreezeConflictCheckHandler) to auto-detect whether a change plan's planned
     * execution window collides with a declared freeze window.
     */
    @Query("SELECT f FROM FreezeWindow f WHERE f.freezeStart <= :end AND f.freezeEnd >= :start ORDER BY f.freezeStart ASC")
    List<FreezeWindow> findOverlapping(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
