package com.example.driverstats.model;

import java.time.LocalDate;

/**
 * 每日新增司机统计（按入网日期分组）
 *
 * @param joinDate    入网日期
 * @param driverCount 当日新增司机数量
 */
public record DailyDriverStat(LocalDate joinDate, long driverCount) {
}
