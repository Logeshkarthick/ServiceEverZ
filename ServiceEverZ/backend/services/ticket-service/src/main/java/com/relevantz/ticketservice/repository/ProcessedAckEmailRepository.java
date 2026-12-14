package com.relevantz.ticketservice.repository;

import com.relevantz.ticketservice.model.ProcessedAckEmail;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedAckEmailRepository extends JpaRepository<ProcessedAckEmail, Long> {
    boolean existsByMessageId(String messageId);
}
