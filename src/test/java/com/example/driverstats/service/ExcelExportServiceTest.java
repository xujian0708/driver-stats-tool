package com.example.driverstats.service;

import com.example.driverstats.model.ActivityRecommendation;
import com.example.driverstats.model.DailyDriverStat;
import com.example.driverstats.model.Priority;
import com.example.driverstats.model.StatsSummary;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Excel 导出的单元测试：把导出的字节再读回来，核对内容
 */
class ExcelExportServiceTest {

    private final ExcelExportService excelExportService = new ExcelExportService();

    @Test
    void exportSummary_withRecommendations_addsRecommendationSheet() throws IOException {
        StatsSummary summary = new StatsSummary(3, 30, new BigDecimal("90.00"), List.of(
                new DailyDriverStat(LocalDate.of(2026, 1, 5), 3L)));
        List<ActivityRecommendation> recommendations = List.of(new ActivityRecommendation(
                "subsidy", Priority.MEDIUM, "补贴结构优化", "单均补贴 3.00 元", "改为冲单阶梯奖"));

        byte[] bytes = excelExportService.exportSummary(summary, recommendations, LocalDateTime.of(2026, 12, 18, 15, 30, 0));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals(2, workbook.getNumberOfSheets());
            Sheet sheet = workbook.getSheet("活动建议");
            assertEquals("优先级", sheet.getRow(2).getCell(0).getStringCellValue());
            Row row = sheet.getRow(3);
            assertEquals("中", row.getCell(0).getStringCellValue());
            assertEquals("补贴结构优化", row.getCell(1).getStringCellValue());
            assertEquals("单均补贴 3.00 元", row.getCell(2).getStringCellValue());
            assertEquals("改为冲单阶梯奖", row.getCell(3).getStringCellValue());
        }
    }

    @Test
    void exportSummary_withoutRecommendations_hasSingleSheet() throws IOException {
        StatsSummary summary = new StatsSummary(3, 30, new BigDecimal("90.00"), List.of(
                new DailyDriverStat(LocalDate.of(2026, 1, 5), 3L)));

        byte[] bytes = excelExportService.exportSummary(summary, List.of(), LocalDateTime.of(2026, 12, 18, 15, 30, 0));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals(1, workbook.getNumberOfSheets());
        }
    }

    @Test
    void exportSummary_writesTotalsAndDailyStats() throws IOException {
        StatsSummary summary = new StatsSummary(3, 251, new BigDecimal("659.00"), List.of(
                new DailyDriverStat(LocalDate.of(2026, 1, 5), 2L),
                new DailyDriverStat(LocalDate.of(2026, 1, 6), 1L)));

        byte[] bytes = excelExportService.exportSummary(summary, List.of(), LocalDateTime.of(2026, 12, 18, 15, 30, 0));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals("网约车司机运营数据统计报表", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals(3D, findNumericValue(sheet, "总新增司机数量（人）"), 0.0001);
            assertEquals(251D, findNumericValue(sheet, "总订单量（单）"), 0.0001);
            assertEquals(659.00D, findNumericValue(sheet, "补贴总金额（元）"), 0.0001);
            assertEquals(2D, findNumericValue(sheet, "2026-01-05"), 0.0001);
            assertEquals(1D, findNumericValue(sheet, "2026-01-06"), 0.0001);
        }
    }

    @Test
    void buildReportFileName_containsTimeStamp() {
        String fileName = excelExportService.buildReportFileName(LocalDateTime.of(2026, 12, 18, 15, 30, 0));
        assertEquals("司机运营统计报表_20261218_153000.xlsx", fileName);
    }

    @Test
    void buildTemplate_containsHeaderAndSampleRows() throws IOException {
        byte[] bytes = excelExportService.buildTemplate();

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            assertEquals("司机ID", headerRow.getCell(0).getStringCellValue());
            assertEquals("补贴金额", headerRow.getCell(4).getStringCellValue());
            assertEquals(3, sheet.getLastRowNum()); // 3 行示例数据
            assertTrue(sheet.getRow(1).getCell(0).getStringCellValue().startsWith("D"));
            // 示例数据中的入网日期应为真正的 Excel 日期单元格
            assertEquals(CellType.NUMERIC, sheet.getRow(1).getCell(2).getCellType());
            assertTrue(DateUtil.isCellDateFormatted(sheet.getRow(1).getCell(2)));
        }
    }

    /** 在第 1 列找到指定名称的行，返回其第 2 列的数值 */
    private double findNumericValue(Sheet sheet, String label) {
        for (Row row : sheet) {
            Cell labelCell = row.getCell(0);
            if (labelCell != null && label.equals(labelCell.toString())) {
                return row.getCell(1).getNumericCellValue();
            }
        }
        fail("报表中未找到指标：" + label);
        return 0D;
    }
}
