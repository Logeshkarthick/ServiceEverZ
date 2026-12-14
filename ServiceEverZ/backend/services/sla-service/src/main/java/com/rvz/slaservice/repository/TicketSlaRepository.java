package com.rvz.slaservice.repository;

import com.rvz.slaservice.entity.TicketSla;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TicketSlaRepository extends JpaRepository<TicketSla, Integer> {
    Optional<TicketSla> findByTicketId(Long ticketId);

    /** RUNNING SLAs that are due at/after the given instant and haven't been warned yet. */
    List<TicketSla> findByStatusAndDueAtBeforeAndWarningNotifiedAtIsNull(String status, LocalDateTime dueAtBefore);

    /** RUNNING SLAs whose due date has already passed — timer "breach" boundary event. */
    List<TicketSla> findByStatusAndDueAtBefore(String status, LocalDateTime dueAtBefore);

    /** BREACHED SLAs whose last escalation happened before the given instant — for repeat escalation. */
    List<TicketSla> findByStatusAndEscalatedAtBefore(String status, LocalDateTime escalatedAtBefore);
}
