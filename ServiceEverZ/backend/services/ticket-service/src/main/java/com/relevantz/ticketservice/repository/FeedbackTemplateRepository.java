package com.relevantz.ticketservice.repository;

import com.relevantz.ticketservice.model.FeedbackTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FeedbackTemplateRepository extends JpaRepository<FeedbackTemplate, Long> {

    List<FeedbackTemplate> findByActiveTrue();

    /**
     * Best-match lookup: finds the most specific active template for a ticket's
     * service catalog combination. Specificity order:
     *   1. type + category + subcategory (most specific)
     *   2. type + category
     *   3. type only
     *   4. global (all nulls)
     */
    @Query("""
        SELECT t FROM FeedbackTemplate t
        WHERE t.active = true
          AND (t.serviceTypeId IS NULL OR t.serviceTypeId = :typeId)
          AND (t.categoryId IS NULL OR t.categoryId = :categoryId)
          AND (t.subcategoryId IS NULL OR t.subcategoryId = :subcategoryId)
        ORDER BY
          CASE WHEN t.serviceTypeId IS NOT NULL THEN 1 ELSE 0 END +
          CASE WHEN t.categoryId IS NOT NULL THEN 1 ELSE 0 END +
          CASE WHEN t.subcategoryId IS NOT NULL THEN 1 ELSE 0 END DESC
        """)
    List<FeedbackTemplate> findBestMatch(
            @Param("typeId") Long typeId,
            @Param("categoryId") Long categoryId,
            @Param("subcategoryId") Long subcategoryId);

    /** Find templates for a specific service type */
    List<FeedbackTemplate> findByServiceTypeIdAndActiveTrue(Long serviceTypeId);

    /** Find templates for a specific category */
    List<FeedbackTemplate> findByCategoryIdAndActiveTrue(Long categoryId);
}
