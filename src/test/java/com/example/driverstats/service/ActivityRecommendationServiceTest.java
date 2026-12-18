package com.example.driverstats.service;

import com.example.driverstats.config.RecommendationProperties;
import com.example.driverstats.model.ActivityRecommendation;
import com.example.driverstats.model.DriverRecord;
import com.example.driverstats.model.Priority;
import com.example.driverstats.model.RecommendationMetrics;
import com.example.driverstats.model.RecommendationReport;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动推荐规则的单元测试：构造不同特征的数据，核对命中的规则和关键指标
 */
class ActivityRecommendationServiceTest {

    private final ActivityRecommendationService service =
            new ActivityRecommendationService(null, new DriverStatsService(null), new RecommendationProperties());

    @Test
    void recommend_noRecords_returnsEmptyList() {
        RecommendationReport report = service.recommend(List.of());

        assertEquals(0, report.metrics().totalDrivers());
        assertTrue(report.recommendations().isEmpty());
    }

    @Test
    void recommend_manyZeroOrderDrivers_suggestsFirstOrderCampaign() {
        // 10 名司机分布在 6 天里，前后两半的新增人数相同；其中 2 名零单（20%，达到 15% 的阈值）
        List<DriverRecord> records = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String date = i < 5 ? "2026-01-0" + (i / 2 + 1) : "2026-01-0" + ((i - 5) / 2 + 4);
            records.add(record("D" + i, date, i < 2 ? 0 : 100, i < 2 ? "0" : "100"));
        }

        RecommendationReport report = service.recommend(records);

        assertEquals(1, report.recommendations().size());
        ActivityRecommendation item = report.recommendations().get(0);
        assertEquals("first-order", item.code());
        assertEquals(Priority.HIGH, item.priority());
        assertTrue(item.reason().contains("2 名司机"));
        assertTrue(item.reason().contains("20.0%"));
        assertEquals(0.2, report.metrics().zeroOrderRate(), 0.0001);
    }

    @Test
    void recommend_newDriversSlowingDown_suggestsAcquisitionBoost() {
        // 前 4 天每天 2 人，后 4 天共 2 人：日均新增从 2 人降到 0.5 人
        List<DriverRecord> records = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String date = i < 8 ? "2026-01-0" + (i / 2 + 1) : "2026-01-0" + (i - 1);
            records.add(record("D" + i, date, 100, "100"));
        }

        RecommendationReport report = service.recommend(records);

        assertEquals(1, report.recommendations().size());
        assertEquals("acquisition", report.recommendations().get(0).code());
        assertEquals(Priority.HIGH, report.recommendations().get(0).priority());
        assertTrue(report.recommendations().get(0).reason().contains("下降了 75.0%"));
        assertEquals(-0.75, report.metrics().growthRate(), 0.0001);
    }

    @Test
    void recommend_newDriversGrowing_suggestsRetentionCampaign() {
        // 与上一条相反：前 4 天共 2 人，后 4 天每天 2 人
        List<DriverRecord> records = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String date = i < 2 ? "2026-01-0" + (i + 1) : "2026-01-0" + ((i - 2) / 2 + 5);
            records.add(record("D" + i, date, 100, "100"));
        }

        RecommendationReport report = service.recommend(records);

        assertEquals(1, report.recommendations().size());
        assertEquals("retention", report.recommendations().get(0).code());
        assertEquals(Priority.MEDIUM, report.recommendations().get(0).priority());
        assertTrue(report.recommendations().get(0).reason().contains("增长了 300.0%"));
    }

    @Test
    void recommend_highSubsidyPerOrder_suggestsSubsidyOptimization() {
        // 每人 10 单、补贴 30 元：单均补贴 3 元，高于 2 元的阈值
        List<DriverRecord> records = List.of(
                record("D1", "2026-01-05", 10, "30"),
                record("D2", "2026-01-05", 10, "30"),
                record("D3", "2026-01-05", 10, "30"));

        RecommendationReport report = service.recommend(records);

        assertEquals(1, report.recommendations().size());
        assertEquals("subsidy", report.recommendations().get(0).code());
        assertTrue(report.recommendations().get(0).reason().contains("3.00 元"));
        assertEquals(0, new BigDecimal("3.00").compareTo(report.metrics().subsidyPerOrder()));
        // 只有一天的数据，不评估趋势
        assertNull(report.metrics().growthRate());
    }

    @Test
    void recommend_addsConcentratedInOneDay_addsPeakReviewAndSortsByPriority() {
        // 12 名司机：第 1 天 6 人（占 50%），其余两天各 3 人；同时后半段日均新增下滑
        List<DriverRecord> records = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            String date = i < 6 ? "2026-01-01" : i < 9 ? "2026-01-02" : "2026-01-03";
            records.add(record("D" + i, date, 100, "100"));
        }

        RecommendationReport report = service.recommend(records);

        List<String> codes = report.recommendations().stream().map(ActivityRecommendation::code).toList();
        assertTrue(codes.contains("acquisition"));
        assertTrue(codes.contains("peak-review"));
        // 高优先级排在前面
        assertEquals("acquisition", codes.get(0));
        assertEquals(Priority.HIGH, report.recommendations().get(0).priority());
        assertEquals(LocalDate.of(2026, 1, 1), report.metrics().peakDate());
        assertEquals(0.5, report.metrics().peakShare(), 0.0001);
    }

    @Test
    void recommend_everythingNormal_suggestsRoutine() {
        List<DriverRecord> records = List.of(
                record("D1", "2026-01-05", 100, "100"),
                record("D2", "2026-01-05", 120, "120"),
                record("D3", "2026-01-06", 80, "80"),
                record("D4", "2026-01-06", 100, "100"));

        RecommendationReport report = service.recommend(records);

        assertEquals(1, report.recommendations().size());
        assertEquals("routine", report.recommendations().get(0).code());
        assertEquals(Priority.LOW, report.recommendations().get(0).priority());
    }

    @Test
    void recommend_computesMetrics() {
        List<DriverRecord> records = List.of(
                record("D1", "2026-01-05", 100, "150.50"),
                record("D2", "2026-01-05", 50, "49.50"));

        RecommendationMetrics metrics = service.recommend(records).metrics();

        assertEquals(2, metrics.totalDrivers());
        assertEquals(1, metrics.activeDays());
        assertEquals(0, new BigDecimal("75.0").compareTo(metrics.avgOrdersPerDriver()));
        assertEquals(0, new BigDecimal("100.00").compareTo(metrics.avgSubsidyPerDriver()));
        assertEquals(0, new BigDecimal("1.33").compareTo(metrics.subsidyPerOrder()));
        assertEquals(0.0, metrics.zeroOrderRate(), 0.0001);
    }

    private static DriverRecord record(String driverId, String joinDate, int orderCount, String subsidyAmount) {
        DriverRecord record = new DriverRecord();
        record.setDriverId(driverId);
        record.setDriverName("测试司机");
        record.setJoinDate(LocalDate.parse(joinDate));
        record.setOrderCount(orderCount);
        record.setSubsidyAmount(new BigDecimal(subsidyAmount));
        return record;
    }
}
