package com.example.driverstats.service;

import com.example.driverstats.config.RecommendationProperties;
import com.example.driverstats.model.ActivityRecommendation;
import com.example.driverstats.model.DailyDriverStat;
import com.example.driverstats.model.DriverRecord;
import com.example.driverstats.model.Priority;
import com.example.driverstats.model.RecommendationMetrics;
import com.example.driverstats.model.RecommendationReport;
import com.example.driverstats.repository.DriverRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 活动推荐服务：根据统计结果里的关键指标，匹配运营规则，给出带优先级的活动建议。
 * <p>
 * 规则一览（阈值可在 application.yml 的 recommend 下调整）：
 * <ul>
 *   <li>零单司机占比偏高            -> 高：新手首单冲单奖</li>
 *   <li>后半段日均新增明显下滑      -> 高：拉新活动加码</li>
 *   <li>后半段日均新增明显上升      -> 中：新司机留存承接</li>
 *   <li>单均补贴偏高                -> 中：补贴结构优化</li>
 *   <li>新增集中在某一天            -> 低：高峰渠道复盘</li>
 *   <li>以上都不命中                -> 低：保持常规运营节奏</li>
 * </ul>
 */
@Service
public class ActivityRecommendationService {

    private final DriverRecordRepository driverRecordRepository;
    private final DriverStatsService driverStatsService;
    private final RecommendationProperties properties;

    public ActivityRecommendationService(DriverRecordRepository driverRecordRepository,
                                         DriverStatsService driverStatsService,
                                         RecommendationProperties properties) {
        this.driverRecordRepository = driverRecordRepository;
        this.driverStatsService = driverStatsService;
        this.properties = properties;
    }

    /** 基于数据库中当前数据生成活动建议 */
    @Transactional(readOnly = true)
    public RecommendationReport getCurrentRecommendations() {
        return recommend(driverRecordRepository.findAll());
    }

    /**
     * 基于一批司机记录生成活动建议（纯内存计算，不依赖数据库，方便单元测试）
     *
     * @param records 司机记录
     * @return 关键指标 + 按优先级排序的建议列表；没有数据时列表为空
     */
    public RecommendationReport recommend(List<DriverRecord> records) {
        int totalDrivers = records.size();
        if (totalDrivers == 0) {
            return new RecommendationReport(RecommendationMetrics.empty(), List.of());
        }

        // ---------- 1. 关键指标 ----------
        long totalOrders = records.stream().mapToLong(DriverRecord::getOrderCount).sum();
        BigDecimal totalSubsidy = records.stream()
                .map(DriverRecord::getSubsidyAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long zeroOrderDrivers = records.stream().filter(record -> record.getOrderCount() == 0).count();

        // 每日新增（按日期升序）
        List<DailyDriverStat> dailyStats = driverStatsService.summarize(records).dailyStats();
        LocalDate firstDate = dailyStats.get(0).joinDate();
        LocalDate lastDate = dailyStats.get(dailyStats.size() - 1).joinDate();
        long spanDays = ChronoUnit.DAYS.between(firstDate, lastDate) + 1;

        DailyDriverStat peak = dailyStats.stream()
                .max(Comparator.comparingLong(DailyDriverStat::driverCount))
                .orElseThrow();

        // 趋势：把统计区间对半分，比较前后两半的“日均新增人数”（天数按日历天数算，没有新增的日子也计入）
        Double growthRate = null;
        double earlierAverage = 0;
        double laterAverage = 0;
        long earlierDays = 0;
        long laterDays = 0;
        if (spanDays >= 2) {
            earlierDays = spanDays / 2;
            laterDays = spanDays - earlierDays;
            LocalDate middleDate = firstDate.plusDays(earlierDays);
            long earlierSum = dailyStats.stream()
                    .filter(stat -> stat.joinDate().isBefore(middleDate))
                    .mapToLong(DailyDriverStat::driverCount)
                    .sum();
            long laterSum = totalDrivers - earlierSum;
            earlierAverage = (double) earlierSum / earlierDays;
            laterAverage = (double) laterSum / laterDays;
            if (earlierAverage == 0) {
                // 前半段没有新增：后半段也没有则视为持平，否则视为明显增长
                growthRate = laterAverage == 0 ? 0.0 : 1.0;
            } else {
                growthRate = (laterAverage - earlierAverage) / earlierAverage;
            }
        }

        RecommendationMetrics metrics = new RecommendationMetrics(
                totalDrivers,
                dailyStats.size(),
                divide(totalOrders, totalDrivers, 1),
                divide(totalSubsidy, totalDrivers, 2),
                totalOrders == 0 ? BigDecimal.ZERO : divide(totalSubsidy, totalOrders, 2),
                (double) zeroOrderDrivers / totalDrivers,
                growthRate,
                peak.joinDate(),
                (double) peak.driverCount() / totalDrivers);

        // ---------- 2. 匹配规则 ----------
        List<ActivityRecommendation> recommendations = new ArrayList<>();

        if (metrics.zeroOrderRate() >= properties.getZeroOrderRate()) {
            recommendations.add(new ActivityRecommendation(
                    "first-order",
                    Priority.HIGH,
                    "新手首单冲单奖",
                    zeroOrderDrivers + " 名司机完成订单为 0，占新增司机的 " + percent(metrics.zeroOrderRate()),
                    "对入网 30 天内且尚未完成首单的司机发放首单奖，并设置前 10 单的阶梯冲单奖励"));
        }

        if (growthRate != null && growthRate <= -properties.getSlowdownRate()) {
            recommendations.add(new ActivityRecommendation(
                    "acquisition",
                    Priority.HIGH,
                    "拉新活动加码",
                    "后半段日均新增 " + round(laterAverage) + " 人，比前半段的 " + round(earlierAverage)
                            + " 人下降了 " + percent(-growthRate),
                    "提高老司机推荐新司机的奖励，并在新增下滑的渠道补充投放"));
        } else if (growthRate != null && growthRate >= properties.getGrowthRate()) {
            recommendations.add(new ActivityRecommendation(
                    "retention",
                    Priority.MEDIUM,
                    "新司机留存承接",
                    earlierAverage == 0
                            ? "前半段没有新增司机，后半段日均新增 " + round(laterAverage) + " 人"
                            : "后半段日均新增 " + round(laterAverage) + " 人，比前半段的 " + round(earlierAverage)
                            + " 人增长了 " + percent(growthRate),
                    "为近 7 天入网的司机提供首周完单保底奖励，把新增司机留下来"));
        }

        if (metrics.subsidyPerOrder().doubleValue() >= properties.getSubsidyPerOrder()) {
            recommendations.add(new ActivityRecommendation(
                    "subsidy",
                    Priority.MEDIUM,
                    "补贴结构优化",
                    "单均补贴 " + money(metrics.subsidyPerOrder()) + " 元，高于建议上限 "
                            + money(BigDecimal.valueOf(properties.getSubsidyPerOrder())) + " 元",
                    "把面向所有人的普惠补贴改为冲单阶梯奖，把预算集中给订单量靠前的司机"));
        }

        if (totalDrivers >= properties.getPeakMinDrivers() && metrics.peakShare() >= properties.getPeakShare()) {
            recommendations.add(new ActivityRecommendation(
                    "peak-review",
                    Priority.LOW,
                    "高峰渠道复盘",
                    peak.joinDate() + " 单日新增 " + peak.driverCount() + " 人，占总新增的 " + percent(metrics.peakShare()),
                    "复盘这一天的投放渠道和活动安排，把有效的做法固定下来"));
        }

        if (recommendations.isEmpty()) {
            recommendations.add(new ActivityRecommendation(
                    "routine",
                    Priority.LOW,
                    "保持常规运营节奏",
                    "各项指标均在正常区间",
                    "保持现有的补贴和拉新节奏，每周复盘一次数据"));
        }

        recommendations.sort(Comparator.comparingInt(item -> item.priority().getRank()));
        return new RecommendationReport(metrics, recommendations);
    }

    // ------------------------------------------------------------------ 数值格式化

    private BigDecimal divide(BigDecimal dividend, long divisor, int scale) {
        return dividend.divide(BigDecimal.valueOf(divisor), scale, RoundingMode.HALF_UP);
    }

    private BigDecimal divide(long dividend, long divisor, int scale) {
        return BigDecimal.valueOf(dividend).divide(BigDecimal.valueOf(divisor), scale, RoundingMode.HALF_UP);
    }

    /** 0.156 -> "15.6%"（固定小数点写法，不受运行环境语言设置影响） */
    private String percent(double rate) {
        return String.format(Locale.ROOT, "%.1f%%", rate * 100);
    }

    /** 2.5 -> "2.50" */
    private String money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** 12.5 -> "12.5"，整数则不带小数 */
    private String round(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
