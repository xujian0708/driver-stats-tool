package com.example.driverstats.service;

import com.example.driverstats.exception.BusinessException;
import com.example.driverstats.model.DriverRecord;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Excel 导入解析与异常校验的单元测试（不依赖 Spring 容器）
 */
class ExcelImportServiceTest {

    private static final String FILE_NAME = "司机运营数据.xlsx";

    private final ExcelImportService excelImportService = new ExcelImportService();

    // ------------------------------------------------------------------ 边界用例：文件本身

    @Test
    void parse_emptyFile_throwsFriendlyError() {
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(new byte[0], FILE_NAME));
        assertTrue(exception.getMessage().contains("为空"), exception.getMessage());
    }

    @Test
    void parse_nonExcelFile_throwsFriendlyError() {
        // 一个改了扩展名的 csv 文本
        byte[] csvContent = "司机ID,司机姓名\nD001,张三".getBytes(StandardCharsets.UTF_8);
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(csvContent, FILE_NAME));
        assertTrue(exception.getMessage().contains("不是有效的 Excel"), exception.getMessage());
    }

    @Test
    void parse_wrongExtension_throwsFriendlyError() {
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(new byte[]{1, 2, 3}, "司机数据.txt"));
        assertTrue(exception.getMessage().contains("仅支持"), exception.getMessage());
    }

    @Test
    void parse_headerOnly_throwsFriendlyError() throws IOException {
        byte[] bytes = buildXlsx(sheet -> { });
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        assertTrue(exception.getMessage().contains("没有司机数据"), exception.getMessage());
    }

    @Test
    void parse_missingHeaderColumn_throwsFriendlyError() throws IOException {
        byte[] bytes = buildXlsx(sheet -> sheet.getRow(0).getCell(4).setCellValue("备注"));
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        assertTrue(exception.getMessage().contains("补贴金额"), exception.getMessage());
    }

    // ------------------------------------------------------------------ 边界用例：重复ID、非法数字

    @Test
    void parse_duplicateDriverId_reportsDuplicatedRowNumbers() throws IOException {
        byte[] bytes = buildXlsx(sheet -> {
            writeRow(sheet, 1, "D001", "张三", "2026-01-05", "10", "100");
            writeRow(sheet, 2, "D002", "李四", "2026-01-05", "20", "200");
            writeRow(sheet, 3, "D001", "王五", "2026-01-06", "30", "300");
        });
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        String message = exception.getMessage();
        assertTrue(message.contains("D001"), message);
        assertTrue(message.contains("第2行"), message);
        assertTrue(message.contains("第4行"), message);
    }

    @Test
    void parse_invalidOrderCount_throwsFriendlyError() throws IOException {
        byte[] bytes = buildXlsx(sheet -> writeRow(sheet, 1, "D001", "张三", "2026-01-05", "abc", "100"));
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        String message = exception.getMessage();
        assertTrue(message.contains("第2行"), message);
        assertTrue(message.contains("完成订单数"), message);
        assertTrue(message.contains("abc"), message);
    }

    @Test
    void parse_invalidSubsidyAmount_throwsFriendlyError() throws IOException {
        byte[] bytes = buildXlsx(sheet -> writeRow(sheet, 1, "D001", "张三", "2026-01-05", "10", "十二元"));
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        String message = exception.getMessage();
        assertTrue(message.contains("第2行"), message);
        assertTrue(message.contains("补贴金额"), message);
        assertTrue(message.contains("十二元"), message);
    }

    @Test
    void parse_decimalOrderCount_throwsFriendlyError() throws IOException {
        byte[] bytes = buildXlsx(sheet -> writeRow(sheet, 1, "D001", "张三", "2026-01-05", "1.5", "100"));
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        assertTrue(exception.getMessage().contains("必须为整数"), exception.getMessage());
    }

    @Test
    void parse_negativeNumber_throwsFriendlyError() throws IOException {
        byte[] bytes = buildXlsx(sheet -> writeRow(sheet, 1, "D001", "张三", "2026-01-05", "-5", "100"));
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        assertTrue(exception.getMessage().contains("不能为负数"), exception.getMessage());
    }

    @Test
    void parse_invalidDate_throwsFriendlyError() throws IOException {
        byte[] bytes = buildXlsx(sheet -> writeRow(sheet, 1, "D001", "张三", "2026年13月40日", "10", "100"));
        BusinessException exception = assertThrows(BusinessException.class,
                () -> excelImportService.parse(bytes, FILE_NAME));
        assertTrue(exception.getMessage().contains("入网日期"), exception.getMessage());
    }

    // ------------------------------------------------------------------ 正常用例

    @Test
    void parse_validFile_parsesAllFieldsAndSkipsBlankRows() throws IOException {
        byte[] bytes = buildXlsx(sheet -> {
            // 第 2 行：日期为 Excel 日期格式，数字为数值格式
            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue("D001");
            first.createCell(1).setCellValue("张三");
            first.createCell(2).setCellValue(LocalDate.of(2026, 1, 5));
            first.createCell(3).setCellValue(120);
            first.createCell(4).setCellValue(350.5);
            // 第 3 行整行留空，应被跳过
            writeRow(sheet, 3, "D002", "李四", "2026/1/5", "45", "1,280.00");
            writeRow(sheet, 4, "D003", "王五", "2026年1月6日", "15.0", "66");
        });

        List<DriverRecord> records = excelImportService.parse(bytes, FILE_NAME);

        assertEquals(3, records.size());
        DriverRecord first = records.get(0);
        assertEquals("D001", first.getDriverId());
        assertEquals("张三", first.getDriverName());
        assertEquals(LocalDate.of(2026, 1, 5), first.getJoinDate());
        assertEquals(120, first.getOrderCount());
        assertEquals(new BigDecimal("350.5"), first.getSubsidyAmount());

        assertEquals(LocalDate.of(2026, 1, 5), records.get(1).getJoinDate());
        assertEquals(45, records.get(1).getOrderCount());
        assertEquals(new BigDecimal("1280.00"), records.get(1).getSubsidyAmount());

        assertEquals(LocalDate.of(2026, 1, 6), records.get(2).getJoinDate());
        assertEquals(15, records.get(2).getOrderCount());
        assertEquals(new BigDecimal("66"), records.get(2).getSubsidyAmount());
    }

    // ------------------------------------------------------------------ 测试数据构造

    /** 在内存中生成一份带表头的 xlsx，数据行由调用方填充 */
    private byte[] buildXlsx(Consumer<Sheet> rowFiller) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("司机数据");
            String[] headers = {"司机ID", "司机姓名", "入网日期", "完成订单数", "补贴金额"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }
            rowFiller.accept(sheet);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        }
    }

    /** 按模板列顺序写入一行字符串 */
    private void writeRow(Sheet sheet, int rowIndex, String... values) {
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < values.length; i++) {
            row.createCell(i).setCellValue(values[i]);
        }
    }
}
