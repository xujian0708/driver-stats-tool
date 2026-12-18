package com.example.driverstats.service;

import com.example.driverstats.model.DailyDriverStat;
import com.example.driverstats.model.DriverRecord;
import com.example.driverstats.model.StatsSummary;
import com.example.driverstats.repository.DriverRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 统计服务：核心统计逻辑 + 数据入库
 */
@Service
public class DriverStatsService {

    private final DriverRecordRepository driverRecordRepository;

    public DriverStatsService(DriverRecordRepository driverRecordRepository) {
        this.driverRecordRepository = driverRecordRepository;
    }

    /**
     * 保存本次导入的记录并返回统计结果
     * 小工具以“最近一次导入的文件”为统计口径，所以导入前先清空上次的数据
     */
    @Transactional
    public StatsSummary importRecords(List<DriverRecord> records) {
        driverRecordRepository.deleteAllInBatch();
        driverRecordRepository.saveAll(records);
        return summarize(records);
    }

    /** 从 H2 中查询全部记录并统计 */
    @Transactional(readOnly = true)
    public StatsSummary getCurrentStats() {
        return summarize(driverRecordRepository.findAll());
    }

    /**
     * 核心统计逻辑（纯内存计算，不依赖数据库，方便单元测试）
     * <p>
     * ① 总新增司机数量  ② 总订单量  ③ 补贴总金额  ④ 按入网日期分组的每日新增司机数
     */
    public StatsSummary summarize(List<DriverRecord> records) {
        long totalDrivers = records.size();
        long totalOrders = records.stream()
                .mapToLong(DriverRecord::getOrderCount)
                .sum();
        BigDecimal totalSubsidy = records.stream()
                .map(DriverRecord::getSubsidyAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        // TreeMap 保证按入网日期升序输出
        Map<LocalDate, Long> countByJoinDate = records.stream()
                .collect(Collectors.groupingBy(
                        DriverRecord::getJoinDate,
                        TreeMap::new,
                        Collectors.counting()));
        List<DailyDriverStat> dailyStats = countByJoinDate.entrySet().stream()
                .map(entry -> new DailyDriverStat(entry.getKey(), entry.getValue()))
                .toList();

        return new StatsSummary(totalDrivers, totalOrders, totalSubsidy, dailyStats);
    }
}
