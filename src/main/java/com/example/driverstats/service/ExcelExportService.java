package com.example.driverstats.service;

import com.example.driverstats.model.ActivityRecommendation;
import com.example.driverstats.model.DailyDriverStat;
import com.example.driverstats.model.StatsSummary;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Excel 导出服务：生成统计报表、生成导入模板
 */
@Service
public class ExcelExportService {

    private static final String[] TEMPLATE_HEADERS = {"司机ID", "司机姓名", "入网日期", "完成订单数", "补贴金额"};

    private static final DateTimeFormatter FILE_NAME_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter DISPLAY_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 报表文件名，例如：司机运营统计报表_20261218_153000.xlsx */
    public String buildReportFileName(LocalDateTime generatedAt) {
        return "司机运营统计报表_" + generatedAt.format(FILE_NAME_TIME_FORMATTER) + ".xlsx";
    }

    /**
     * 将汇总统计结果和活动建议生成 Excel 报表
     *
     * @param summary          统计结果
     * @param recommendations  活动建议，为空时不生成“活动建议”工作表
     * @param generatedAt      报表生成时间
     * @return xlsx 文件的字节内容
     */
    public byte[] exportSummary(StatsSummary summary, List<ActivityRecommendation> recommendations,
                                LocalDateTime generatedAt) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("运营统计");
            fillSummarySheet(workbook, sheet, summary, generatedAt);
            if (!recommendations.isEmpty()) {
                fillRecommendationSheet(workbook, workbook.createSheet("活动建议"), recommendations);
            }
            return toBytes(workbook);
        } catch (IOException e) {
            throw new IllegalStateException("生成统计报表失败", e);
        }
    }

    /** “运营统计”工作表：汇总指标 + 每日新增司机 */
    private void fillSummarySheet(XSSFWorkbook workbook, Sheet sheet, StatsSummary summary,
                                  LocalDateTime generatedAt) {
        CellStyle titleStyle = createTextStyle(workbook, true, (short) 16, HorizontalAlignment.CENTER, false);
        CellStyle boldStyle = createTextStyle(workbook, true, (short) 12, HorizontalAlignment.LEFT, false);
        CellStyle textStyle = createTextStyle(workbook, false, (short) 11, HorizontalAlignment.LEFT, true);
        CellStyle numberStyle = createNumberStyle(workbook, "0");
        CellStyle moneyStyle = createNumberStyle(workbook, "#,##0.00");
        CellStyle headerStyle = createHeaderStyle(workbook);

        int rowIndex = 0;

        // 标题与生成时间
        Cell titleCell = sheet.createRow(rowIndex).createCell(0);
        titleCell.setCellValue("网约车司机运营数据统计报表");
        titleCell.setCellStyle(titleStyle);
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 1));
        rowIndex++;

        Cell timeCell = sheet.createRow(rowIndex).createCell(0);
        timeCell.setCellValue("生成时间：" + generatedAt.format(DISPLAY_TIME_FORMATTER));
        timeCell.setCellStyle(textStyle);
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 1));
        rowIndex += 2; // 跳过一个空行

        // 汇总指标
        writeHeader(sheet, rowIndex++, headerStyle, "统计指标", "数值");
        writeRow(sheet, rowIndex++, textStyle, numberStyle, "总新增司机数量（人）", summary.totalDrivers());
        writeRow(sheet, rowIndex++, textStyle, numberStyle, "总订单量（单）", summary.totalOrders());
        writeRow(sheet, rowIndex++, textStyle, moneyStyle, "补贴总金额（元）", summary.totalSubsidy());
        rowIndex++;

        // 每日新增司机统计
        Cell dailyTitleCell = sheet.createRow(rowIndex).createCell(0);
        dailyTitleCell.setCellValue("每日新增司机统计");
        dailyTitleCell.setCellStyle(boldStyle);
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, 1));
        rowIndex++;

        writeHeader(sheet, rowIndex++, headerStyle, "入网日期", "新增司机数量（人）");
        if (summary.dailyStats().isEmpty()) {
            writeRow(sheet, rowIndex++, textStyle, numberStyle, "暂无数据", 0L);
        }
        for (DailyDriverStat dailyStat : summary.dailyStats()) {
            writeRow(sheet, rowIndex++, textStyle, numberStyle,
                    dailyStat.joinDate().toString(), dailyStat.driverCount());
        }

        sheet.setColumnWidth(0, 28 * 256);
        sheet.setColumnWidth(1, 24 * 256);
    }

    /** “活动建议”工作表：优先级 + 活动名称 + 推荐理由 + 建议做法 */
    private void fillRecommendationSheet(XSSFWorkbook workbook, Sheet sheet,
                                         List<ActivityRecommendation> recommendations) {
        CellStyle titleStyle = createTextStyle(workbook, true, (short) 14, HorizontalAlignment.LEFT, false);
        CellStyle textStyle = createTextStyle(workbook, false, (short) 11, HorizontalAlignment.LEFT, true);
        CellStyle headerStyle = createHeaderStyle(workbook);

        Cell titleCell = sheet.createRow(0).createCell(0);
        titleCell.setCellValue("活动建议（根据本次统计数据自动生成）");
        titleCell.setCellStyle(titleStyle);
        writeHeader(sheet, 2, headerStyle, "优先级", "活动名称", "推荐理由", "建议做法");

        int rowIndex = 3;
        for (ActivityRecommendation item : recommendations) {
            Row row = sheet.createRow(rowIndex++);
            String[] values = {item.priority().getLabel(), item.title(), item.reason(), item.action()};
            for (int i = 0; i < values.length; i++) {
                Cell cell = row.createCell(i);
                cell.setCellValue(values[i]);
                cell.setCellStyle(textStyle);
            }
        }

        sheet.setColumnWidth(0, 10 * 256);
        sheet.setColumnWidth(1, 24 * 256);
        sheet.setColumnWidth(2, 48 * 256);
        sheet.setColumnWidth(3, 56 * 256);
    }

    /** 生成导入模板：表头 + 3 行示例数据 */
    public byte[] buildTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("司机数据");
            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle textStyle = createTextStyle(workbook, false, (short) 11, HorizontalAlignment.LEFT, true);
            CellStyle dateStyle = createTextStyle(workbook, false, (short) 11, HorizontalAlignment.LEFT, true);
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(TEMPLATE_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            Object[][] sampleRows = {
                    {"D1001", "张三", LocalDate.of(2026, 1, 5), 120, 350.50},
                    {"D1002", "李四", LocalDate.of(2026, 1, 5), 86, 210.00},
                    {"D1003", "王五", LocalDate.of(2026, 1, 6), 45, 98.50}
            };
            for (int r = 0; r < sampleRows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < sampleRows[r].length; c++) {
                    Cell cell = row.createCell(c);
                    cell.setCellStyle(sampleRows[r][c] instanceof LocalDate ? dateStyle : textStyle);
                    writeCellValue(cell, sampleRows[r][c]);
                }
            }

            sheet.setColumnWidth(0, 14 * 256);
            sheet.setColumnWidth(1, 14 * 256);
            sheet.setColumnWidth(2, 14 * 256);
            sheet.setColumnWidth(3, 14 * 256);
            sheet.setColumnWidth(4, 14 * 256);

            return toBytes(workbook);
        } catch (IOException e) {
            throw new IllegalStateException("生成导入模板失败", e);
        }
    }

    // ------------------------------------------------------------------ 写行与样式

    private void writeHeader(Sheet sheet, int rowIndex, CellStyle headerStyle, String... titles) {
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < titles.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(titles[i]);
            cell.setCellStyle(headerStyle);
        }
    }

    /** 写一行“名称 + 数值”，value 可以是数字或字符串 */
    private void writeRow(Sheet sheet, int rowIndex, CellStyle labelStyle, CellStyle valueStyle,
                          String label, Object value) {
        Row row = sheet.createRow(rowIndex);
        Cell labelCell = row.createCell(0);
        labelCell.setCellValue(label);
        labelCell.setCellStyle(labelStyle);
        Cell valueCell = row.createCell(1);
        writeCellValue(valueCell, value);
        valueCell.setCellStyle(valueStyle);
    }

    private void writeCellValue(Cell cell, Object value) {
        if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof LocalDate date) {
            cell.setCellValue(date); // 写成真正的 Excel 日期单元格
        } else {
            cell.setCellValue(String.valueOf(value));
        }
    }

    private byte[] toBytes(XSSFWorkbook workbook) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        return out.toByteArray();
    }

    private CellStyle createTextStyle(XSSFWorkbook workbook, boolean bold, short fontSize,
                                      HorizontalAlignment alignment, boolean bordered) {
        CellStyle style = workbook.createCellStyle();
        style.setFont(createFont(workbook, bold, fontSize));
        style.setAlignment(alignment);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        if (bordered) {
            applyBorder(style);
        }
        return style;
    }

    private CellStyle createNumberStyle(XSSFWorkbook workbook, String dataFormat) {
        CellStyle style = createTextStyle(workbook, false, (short) 11, HorizontalAlignment.RIGHT, true);
        style.setDataFormat(workbook.createDataFormat().getFormat(dataFormat));
        return style;
    }

    private CellStyle createHeaderStyle(XSSFWorkbook workbook) {
        CellStyle style = createTextStyle(workbook, true, (short) 11, HorizontalAlignment.CENTER, true);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private Font createFont(XSSFWorkbook workbook, boolean bold, short fontSize) {
        Font font = workbook.createFont();
        font.setBold(bold);
        font.setFontHeightInPoints(fontSize);
        return font;
    }

    private void applyBorder(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }
}
