package com.example.driverstats.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 用于生成活动建议的关键指标（页面上的“数据洞察”也展示这组数据）
 *
 * @param totalDrivers         新增司机总数
 * @param activeDays           有新增司机的天数
 * @param avgOrdersPerDriver   人均完成订单数
 * @param avgSubsidyPerDriver  人均补贴金额（元）
 * @param subsidyPerOrder      单均补贴（元/单），没有订单时为 0
 * @param zeroOrderRate        零单司机占比（0~1）
 * @param growthRate           后半段日均新增相对前半段的增减比例（-1~1），数据不足两天时为 null
 * @param peakDate             新增人数最多的一天，没有数据时为 null
 * @param peakShare            新增最多那天的司机占总新增的比例（0~1）
 */
public record RecommendationMetrics(long totalDrivers, int activeDays,
                                    BigDecimal avgOrdersPerDriver, BigDecimal avgSubsidyPerDriver,
                                    BigDecimal subsidyPerOrder, double zeroOrderRate, Double growthRate,
                                    LocalDate peakDate, double peakShare) {

    /** 没有数据时返回的全零指标 */
    public static RecommendationMetrics empty() {
        BigDecimal zero = BigDecimal.ZERO;
        return new RecommendationMetrics(0, 0, zero, zero, zero, 0.0, null, null, 0.0);
    }
}
