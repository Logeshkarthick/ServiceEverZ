package com.rvz.serviceeverz.knowledgebase.repository;
 
import com.rvz.serviceeverz.knowledgebase.entity.KbFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
 
public interface KbFeedbackRepository extends JpaRepository<KbFeedback, Long> {
    // FIX (Bug): method names changed to use the underscore "Article_Id" notation
    // (nested property traversal article.id) to match what KnowledgeBaseServiceImpl
    // actually calls (findByArticle_Id / existsByArticle_IdAndUserId). The old
    // findByArticleId / existsByArticleIdAndUserId names did not match the calls
    // made in the service layer, which caused a compile failure.
    List<KbFeedback> findByArticle_Id(Long articleId);
    boolean existsByArticle_IdAndUserId(Long articleId, Long userId);
 
    @Query("SELECT AVG(f.rating) FROM KbFeedback f WHERE f.article.id = :id")
    Double findAverageRatingByArticleId(@Param("id") Long id);
 
    @Query("SELECT COUNT(f) FROM KbFeedback f WHERE f.article.id = :id")
    Long countByArticleId(@Param("id") Long id);

    // FIX (Bug): this method was missing entirely even though
    // KnowledgeBaseServiceImpl.buildRatingSummary() calls it to build the
    // 1-5 star rating distribution for the ratings-summary endpoints.
    @Query("SELECT f.rating, COUNT(f) FROM KbFeedback f WHERE f.article.id = :id GROUP BY f.rating")
    List<Object[]> findRatingDistributionByArticleId(@Param("id") Long id);
}
 