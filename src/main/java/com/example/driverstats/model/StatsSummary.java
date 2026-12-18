package com.example.driverstats.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 汇总统计结果
 *
 * @param totalDrivers 新增司机总数
 * @param totalOrders  完成订单总数
 * @param totalSubsidy 补贴总金额（保留 2 位小数）
 * @param dailyStats   每日新增司机统计（按入网日期升序）
 */
public record StatsSummary(long totalDrivers, long totalOrders, BigDecimal totalSubsidy,
                           List<DailyDriverStat> dailyStats) {
}
