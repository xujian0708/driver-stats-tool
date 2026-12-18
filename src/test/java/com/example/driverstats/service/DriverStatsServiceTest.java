package com.example.driverstats.service;

import com.example.driverstats.model.DailyDriverStat;
import com.example.driverstats.model.DriverRecord;
import com.example.driverstats.model.StatsSummary;
import com.example.driverstats.repository.DriverRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 核心统计逻辑的单元测试（Repository 使用 Mock，不连接数据库）
 */
@ExtendWith(MockitoExtension.class)
class DriverStatsServiceTest {

    @Mock
    private DriverRecordRepository driverRecordRepository;

    @InjectMocks
    private DriverStatsService driverStatsService;

    @Test
    void summarize_emptyRecords_returnsZeroSummary() {
        StatsSummary summary = driverStatsService.summarize(List.of());

        assertEquals(0L, summary.totalDrivers());
        assertEquals(0L, summary.totalOrders());
        assertEquals(0, BigDecimal.ZERO.compareTo(summary.totalSubsidy()));
        assertTrue(summary.dailyStats().isEmpty());
    }

    @Test
    void summarize_calculatesTotalsAndGroupsByJoinDate() {
        List<DriverRecord> records = List.of(
                record("D001", "2026-01-06", 10, "100.50"),
                record("D002", "2026-01-05", 20, "200.25"),
                record("D003", "2026-01-06", 30, "300"));

        StatsSummary summary = driverStatsService.summarize(records);

        // ① 总新增司机数量 ② 总订单量 ③ 补贴总金额
        assertEquals(3L, summary.totalDrivers());
        assertEquals(60L, summary.totalOrders());
        assertEquals(0, new BigDecimal("600.75").compareTo(summary.totalSubsidy()));
        assertEquals(2, summary.totalSubsidy().scale());

        // ④ 按入网日期分组，且按日期升序
        assertEquals(2, summary.dailyStats().size());
        assertEquals(new DailyDriverStat(LocalDate.of(2026, 1, 5), 1L), summary.dailyStats().get(0));
        assertEquals(new DailyDriverStat(LocalDate.of(2026, 1, 6), 2L), summary.dailyStats().get(1));
    }

    @Test
    void importRecords_clearsPreviousDataThenSaves() {
        List<DriverRecord> records = List.of(record("D001", "2026-01-05", 10, "100"));

        StatsSummary summary = driverStatsService.importRecords(records);

        verify(driverRecordRepository).deleteAllInBatch();
        verify(driverRecordRepository).saveAll(records);
        assertEquals(1L, summary.totalDrivers());
    }

    @Test
    void getCurrentStats_summarizesDataFromRepository() {
        List<DriverRecord> records = List.of(record("D001", "2026-01-05", 10, "100"));
        when(driverRecordRepository.findAll()).thenReturn(records);

        StatsSummary summary = driverStatsService.getCurrentStats();

        assertEquals(1L, summary.totalDrivers());
        assertEquals(10L, summary.totalOrders());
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
