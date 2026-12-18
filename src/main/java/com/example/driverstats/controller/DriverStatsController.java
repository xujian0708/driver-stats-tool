package com.example.driverstats.controller;

import com.example.driverstats.exception.BusinessException;
import com.example.driverstats.model.ApiResponse;
import com.example.driverstats.model.DriverRecord;
import com.example.driverstats.model.StatsSummary;
import com.example.driverstats.service.DriverStatsService;
import com.example.driverstats.service.ExcelExportService;
import com.example.driverstats.service.ExcelImportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 统计接口：
 * POST /api/stats/import    导入 Excel 并返回统计结果
 * GET  /api/stats           查询当前统计结果
 * GET  /api/stats/export    下载统计报表（Excel）
 * GET  /api/stats/template  下载导入模板（Excel）
 */
@RestController
@RequestMapping("/api/stats")
public class DriverStatsController {

    /** .xlsx 文件的 Content-Type */
    private static final MediaType XLSX_MEDIA_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private static final String TEMPLATE_FILE_NAME = "司机运营数据导入模板.xlsx";

    private final ExcelImportService excelImportService;
    private final DriverStatsService driverStatsService;
    private final ExcelExportService excelExportService;

    public DriverStatsController(ExcelImportService excelImportService,
                                 DriverStatsService driverStatsService,
                                 ExcelExportService excelExportService) {
        this.excelImportService = excelImportService;
        this.driverStatsService = driverStatsService;
        this.excelExportService = excelExportService;
    }

    /** 导入 Excel：解析校验 -> 存入 H2（替换上次导入的数据） -> 返回统计结果 */
    @PostMapping("/import")
    public ApiResponse<StatsSummary> importExcel(@RequestParam("file") MultipartFile file) {
        List<DriverRecord> records = excelImportService.parse(readBytes(file), file.getOriginalFilename());
        StatsSummary summary = driverStatsService.importRecords(records);
        return ApiResponse.ok("成功导入 " + records.size() + " 条司机记录", summary);
    }

    /** 查询当前统计结果（数据来自 H2，刷新页面或重启服务后仍可查看） */
    @GetMapping
    public ApiResponse<StatsSummary> getStats() {
        return ApiResponse.ok("查询成功", driverStatsService.getCurrentStats());
    }

    /** 导出统计报表 */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportReport() {
        StatsSummary summary = driverStatsService.getCurrentStats();
        if (summary.totalDrivers() == 0) {
            throw new BusinessException("暂无统计数据，请先导入 Excel 文件");
        }
        LocalDateTime generatedAt = LocalDateTime.now();
        byte[] content = excelExportService.exportSummary(summary, generatedAt);
        return attachment(excelExportService.buildReportFileName(generatedAt), content);
    }

    /** 下载导入模板（含表头和示例数据） */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        return attachment(TEMPLATE_FILE_NAME, excelExportService.buildTemplate());
    }

    /** 读取上传文件内容；空文件直接给出友好提示 */
    private byte[] readBytes(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0) {
                throw new BusinessException("导入失败：上传的文件为空，请选择 Excel 文件后再上传");
            }
            return bytes;
        } catch (IOException e) {
            throw new IllegalStateException("读取上传文件失败", e);
        }
    }

    /** 构造附件下载响应（文件名按 UTF-8 编码，避免中文乱码） */
    private ResponseEntity<byte[]> attachment(String fileName, byte[] content) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(fileName, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(content);
    }
}
