package com.example.driverstats.model;

import java.util.List;

/**
 * 活动推荐结果：关键指标 + 按优先级排序的活动建议
 */
public record RecommendationReport(RecommendationMetrics metrics, List<ActivityRecommendation> recommendations) {
}
