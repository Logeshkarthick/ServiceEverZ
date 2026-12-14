package com.relevantz.ticketservice.repository;
 
import java.util.List;
import java.util.Optional;
 
import org.springframework.data.jpa.repository.JpaRepository;
 
import com.relevantz.ticketservice.model.TicketTemplate;
 
public interface TicketTemplateRepository extends JpaRepository<TicketTemplate, Long> {
 
    // Only ever list a user's OWN templates — this is the single query the
    // "Select Template" dropdown uses, so ownership is enforced by construction.
    List<TicketTemplate> findByRequesterIdOrderByCreatedAtDesc(Long requesterId);
 
    // Ownership check for delete — a templateId alone is never enough.
    Optional<TicketTemplate> findByTemplateIdAndRequesterId(Long templateId, Long requesterId);
}
 