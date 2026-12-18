package com.example.driverstats.service;

import com.example.driverstats.exception.BusinessException;
import com.example.driverstats.model.DriverRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Excel 导入服务：负责解析上传的 Excel，并完成所有异常校验
 * <p>
 * 校验规则：
 * 1. 文件为空、扩展名不是 .xlsx/.xls、内容不是 Excel -> 直接报错
 * 2. 缺少必需的表头列 -> 报错
 * 3. 司机ID重复 -> 提示所有重复的司机ID及其所在行号
 * 4. 订单数、补贴金额不是数字 -> 提示具体行号和原始内容
 * <p>
 * 行号说明：提示中的行号与 Excel 左侧显示的行号一致（第 1 行为表头）。
 */
@Service
public class ExcelImportService {

    /** 模板必需的表头，按表头名称匹配列，不要求列的先后顺序 */
    private static final List<String> REQUIRED_HEADERS =
            List.of("司机ID", "司机姓名", "入网日期", "完成订单数", "补贴金额");

    private static final Set<String> ALLOWED_SUFFIXES = Set.of(".xlsx", ".xls");

    /** 接受 2026-01-05 / 2026-1-5 两种写法（/ 年月日 写法会先被统一替换成 -） */
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-M-d");

    /** .xlsx 本质是 zip 压缩包，文件头为 PK */
    private static final byte[] ZIP_SIGNATURE = {0x50, 0x4B, 0x03, 0x04};

    /** .xls 是 OLE2 文档格式 */
    private static final byte[] OLE2_SIGNATURE =
            {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};

    /**
     * 解析 Excel 文件内容
     *
     * @param fileBytes 文件字节内容
     * @param fileName   上传的文件名（用于判断扩展名）
     * @return 解析出的司机记录列表（尚未入库）
     * @throws BusinessException 任一校验不通过时抛出，信息可直接展示给用户
     */
    public List<DriverRecord> parse(byte[] fileBytes, String fileName) {
        validateFileType(fileBytes, fileName);

        List<DriverRecord> records = new ArrayList<>();
        // 司机ID -> 出现过的行号，用于最后统一判断重复
        Map<String, List<Integer>> rowNumbersByDriverId = new LinkedHashMap<>();

        try (Workbook workbook = openWorkbook(fileBytes)) {
            Sheet sheet = getFirstSheet(workbook);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new BusinessException("导入失败：Excel 文件为空，没有表头和数据");
            }
            Map<String, Integer> columns = resolveColumns(headerRow);

            // 从第 2 行（下标 1）开始读取数据
            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (isBlankRow(row, columns)) {
                    continue; // 整行为空直接跳过
                }
                int excelRowNo = rowIndex + 1;

                DriverRecord record = new DriverRecord();
                record.setDriverId(readRequired(row, columns, "司机ID", excelRowNo));
                record.setDriverName(readCellAsString(row.getCell(columns.get("司机姓名"))));
                record.setJoinDate(readJoinDate(row.getCell(columns.get("入网日期")), excelRowNo));
                record.setOrderCount(readOrderCount(row.getCell(columns.get("完成订单数")), excelRowNo));
                record.setSubsidyAmount(readSubsidyAmount(row.getCell(columns.get("补贴金额")), excelRowNo));
                records.add(record);

                rowNumbersByDriverId
                        .computeIfAbsent(record.getDriverId(), key -> new ArrayList<>())
                        .add(excelRowNo);
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取 Excel 文件失败", e);
        }

        if (records.isEmpty()) {
            throw new BusinessException("导入失败：Excel 中没有司机数据，请填写数据后再上传");
        }
        assertNoDuplicateDriverId(rowNumbersByDriverId);
        return records;
    }

    // ------------------------------------------------------------------ 文件级校验

    /** 文件为空、扩展名不对、内容不是 Excel -> 直接报错 */
    private void validateFileType(byte[] fileBytes, String fileName) {
        if (fileBytes == null || fileBytes.length == 0) {
            throw new BusinessException("导入失败：上传的文件为空");
        }
        String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        boolean suffixAllowed = ALLOWED_SUFFIXES.stream().anyMatch(lowerName::endsWith);
        if (!suffixAllowed) {
            throw new BusinessException("导入失败：仅支持 .xlsx / .xls 格式的 Excel 文件，当前文件：" + fileName);
        }
        // 扩展名对了还要看文件头，防止把 txt/csv 等文件直接改成 .xlsx 后缀
        if (!startsWith(fileBytes, ZIP_SIGNATURE) && !startsWith(fileBytes, OLE2_SIGNATURE)) {
            throw new BusinessException("导入失败：文件内容不是有效的 Excel 文件");
        }
    }

    private boolean startsWith(byte[] bytes, byte[] signature) {
        if (bytes.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (bytes[i] != signature[i]) {
                return false;
            }
        }
        return true;
    }

    /** 用 POI 打开工作簿，打不开（内容损坏、加密等）时转为友好提示 */
    private Workbook openWorkbook(byte[] fileBytes) {
        try {
            return WorkbookFactory.create(new ByteArrayInputStream(fileBytes));
        } catch (Exception e) {
            throw new BusinessException("导入失败：文件不是有效的 Excel 文件或已损坏，无法解析");
        }
    }

    private Sheet getFirstSheet(Workbook workbook) {
        if (workbook.getNumberOfSheets() == 0) {
            throw new BusinessException("导入失败：Excel 中没有工作表");
        }
        return workbook.getSheetAt(0);
    }

    // ------------------------------------------------------------------ 表头与行读取

    /** 解析表头：表头名称 -> 列下标；缺少任一必需列时报错 */
    private Map<String, Integer> resolveColumns(Row headerRow) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < headerRow.getLastCellNum(); i++) {
            String header = readCellAsString(headerRow.getCell(i));
            if (!header.isEmpty()) {
                columns.put(header, i);
            }
        }
        List<String> missing = REQUIRED_HEADERS.stream()
                .filter(header -> !columns.containsKey(header))
                .toList();
        if (!missing.isEmpty()) {
            throw new BusinessException("导入失败：Excel 缺少必需的列：" + String.join("、", missing) + "，请使用导入模板");
        }
        return columns;
    }

    /** 整行 5 个必需字段都为空则视为空行 */
    private boolean isBlankRow(Row row, Map<String, Integer> columns) {
        if (row == null) {
            return true;
        }
        return REQUIRED_HEADERS.stream()
                .allMatch(header -> readCellAsString(row.getCell(columns.get(header))).isEmpty());
    }

    private String readRequired(Row row, Map<String, Integer> columns, String header, int excelRowNo) {
        String value = readCellAsString(row.getCell(columns.get(header)));
        if (value.isEmpty()) {
            throw new BusinessException("第" + excelRowNo + "行：[" + header + "] 不能为空");
        }
        return value;
    }

    // ------------------------------------------------------------------ 字段解析

    /** 入网日期：支持 Excel 日期格式单元格，也支持 2026-01-05 / 2026/1/5 / 2026年1月5日 文本 */
    private LocalDate readJoinDate(Cell cell, int excelRowNo) {
        if (cell != null && resolveCellType(cell) == CellType.NUMERIC) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        String text = readCellAsString(cell);
        if (text.isEmpty()) {
            throw new BusinessException("第" + excelRowNo + "行：[入网日期] 不能为空");
        }
        String normalized = text.replace('/', '-')
                .replace("年", "-")
                .replace("月", "-")
                .replace("日", "");
        int spaceIndex = normalized.indexOf(' ');
        if (spaceIndex > 0) {
            normalized = normalized.substring(0, spaceIndex); // 兼容 "2026-01-05 00:00:00"
        }
        try {
            return LocalDate.parse(normalized, DATE_FORMATTER);
        } catch (DateTimeParseException e) {
            throw new BusinessException(
                    "第" + excelRowNo + "行：[入网日期] 格式不正确（应为 yyyy-MM-dd）：\"" + text + "\"");
        }
    }

    /** 完成订单数：必须是大于等于 0 的整数 */
    private int readOrderCount(Cell cell, int excelRowNo) {
        String header = "完成订单数";
        BigDecimal value = readDecimal(cell, header, excelRowNo);
        if (value.stripTrailingZeros().scale() > 0) {
            throw new BusinessException(
                    "第" + excelRowNo + "行：[" + header + "] 必须为整数：\"" + readCellAsString(cell) + "\"");
        }
        if (value.signum() < 0) {
            throw new BusinessException("第" + excelRowNo + "行：[" + header + "] 不能为负数：" + value.toPlainString());
        }
        if (value.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
            throw new BusinessException("第" + excelRowNo + "行：[" + header + "] 数值超出范围：" + value.toPlainString());
        }
        return value.intValue();
    }

    /** 补贴金额：必须是大于等于 0 的数字 */
    private BigDecimal readSubsidyAmount(Cell cell, int excelRowNo) {
        String header = "补贴金额";
        BigDecimal value = readDecimal(cell, header, excelRowNo);
        if (value.signum() < 0) {
            throw new BusinessException("第" + excelRowNo + "行：[" + header + "] 不能为负数：" + value.toPlainString());
        }
        return value;
    }

    /** 把单元格转成数字，转换失败时提示行号、列名和原始内容 */
    private BigDecimal readDecimal(Cell cell, String header, int excelRowNo) {
        String text = readCellAsString(cell);
        if (text.isEmpty()) {
            throw new BusinessException("第" + excelRowNo + "行：[" + header + "] 不能为空");
        }
        try {
            return new BigDecimal(text.replace(",", "")); // 兼容 "1,280.00" 这种带千分位的写法
        } catch (NumberFormatException e) {
            throw new BusinessException(
                    "第" + excelRowNo + "行：[" + header + "] 不是有效的数字：\"" + text + "\"");
        }
    }

    // ------------------------------------------------------------------ 重复校验

    /** 司机ID重复时，列出每个重复的 ID 及其出现的所有行号 */
    private void assertNoDuplicateDriverId(Map<String, List<Integer>> rowNumbersByDriverId) {
        String duplicates = rowNumbersByDriverId.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .map(entry -> "司机ID[" + entry.getKey() + "] 出现在" + formatRowNumbers(entry.getValue()))
                .collect(Collectors.joining("；"));
        if (!duplicates.isEmpty()) {
            throw new BusinessException("导入失败：存在重复的司机ID —— " + duplicates);
        }
    }

    /** [2, 4, 5] -> "第2行、第4行、第5行" */
    private String formatRowNumbers(List<Integer> rowNumbers) {
        return rowNumbers.stream()
                .map(rowNo -> "第" + rowNo + "行")
                .collect(Collectors.joining("、"));
    }

    // ------------------------------------------------------------------ 单元格读取

    /**
     * 把单元格读成去掉首尾空白的字符串
     * 数字单元格按“去掉多余小数点”的规则转换（12.0 -> 12，1234.5 -> 1234.5），避免出现 "12.0" 这种文本
     */
    private String readCellAsString(Cell cell) {
        if (cell == null) {
            return "";
        }
        return switch (resolveCellType(cell)) {
            case STRING -> cell.getStringCellValue().strip();
            case NUMERIC -> formatNumericCell(cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            default -> "";
        };
    }

    /** 公式单元格按其计算结果类型处理 */
    private CellType resolveCellType(Cell cell) {
        if (cell.getCellType() == CellType.FORMULA) {
            return cell.getCachedFormulaResultType();
        }
        return cell.getCellType();
    }

    private String formatNumericCell(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "";
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
