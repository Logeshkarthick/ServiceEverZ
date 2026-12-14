package com.rvz.emailticketservice.repository;

import com.rvz.emailticketservice.entity.InboundEmailLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InboundEmailLogRepository extends JpaRepository<InboundEmailLog, Long> {
    boolean existsByMessageId(String messageId);
    Optional<InboundEmailLog> findByMessageId(String messageId);
}