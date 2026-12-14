package com.rvz.serviceeverz.knowledgebase.dto.response;

import java.util.Map;

public class ArticleRatingSummaryResponse {
    private Long articleId;
    private String kbNumber;
    private String title;
    private Double averageRating;
    private Long totalFeedbackCount;
    private Map<Integer, Long> ratingDistribution; // e.g. {1: 2, 2: 0, 3: 5, 4: 10, 5: 8}
    private String qualityLabel;  // "Low", "Medium", "High"

    public Long getArticleId() { return articleId; }
    public void setArticleId(Long articleId) { this.articleId = articleId; }

    public String getKbNumber() { return kbNumber; }
    public void setKbNumber(String kbNumber) { this.kbNumber = kbNumber; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public Double getAverageRating() { return averageRating; }
    public void setAverageRating(Double averageRating) { this.averageRating = averageRating; }

    public Long getTotalFeedbackCount() { return totalFeedbackCount; }
    public void setTotalFeedbackCount(Long totalFeedbackCount) { this.totalFeedbackCount = totalFeedbackCount; }

    public Map<Integer, Long> getRatingDistribution() { return ratingDistribution; }
    public void setRatingDistribution(Map<Integer, Long> ratingDistribution) { this.ratingDistribution = ratingDistribution; }

    public String getQualityLabel() { return qualityLabel; }
    public void setQualityLabel(String qualityLabel) { this.qualityLabel = qualityLabel; }
}
