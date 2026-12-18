package com.example.driverstats;

import com.example.driverstats.repository.DriverRecordRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集成测试：启动完整 Spring 上下文（内存 H2），走真实的 接口 -> 解析 -> 入库 -> 统计 -> 推荐 -> 导出 链路
 * <p>
 * 数据源用内联属性固定为内存 H2：内联属性的优先级最高，不会被项目目录下 config/ 中的本地 MySQL 账号影响
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:driver-stats-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DriverStatsIntegrationTest {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DriverRecordRepository driverRecordRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void clearDatabase() {
        driverRecordRepository.deleteAllInBatch();
    }

    @Test
    void importThenQueryThenExport_shouldWorkEndToEnd() throws Exception {
        byte[] xlsx = buildXlsx(new Object[][]{
                {"D001", "张三", "2026-01-05", 120, 350.5},
                {"D002", "李四", "2026-01-05", 86, 210},
                {"D003", "王五", "2026-01-06", 45, 98.5}});

        MvcResult importResult = mockMvc.perform(multipart("/api/stats/import")
                        .file(new MockMultipartFile("file", "司机数据.xlsx", XLSX_CONTENT_TYPE, xlsx)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.totalDrivers").value(3))
                .andExpect(jsonPath("$.data.totalOrders").value(251))
                .andExpect(jsonPath("$.data.dailyStats.length()").value(2))
                .andExpect(jsonPath("$.data.dailyStats[0].joinDate").value("2026-01-05"))
                .andExpect(jsonPath("$.data.dailyStats[0].driverCount").value(2))
                .andReturn();
        JsonNode data = objectMapper.readTree(importResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("data");
        assertEquals(0, new BigDecimal("659.00").compareTo(new BigDecimal(data.get("totalSubsidy").asText())));

        // 统计结果已存入数据库，单独查询也能拿到
        mockMvc.perform(get("/api/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDrivers").value(3));

        // 基于统计结果的活动建议
        mockMvc.perform(get("/api/stats/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.metrics.totalDrivers").value(3))
                .andExpect(jsonPath("$.data.recommendations[0].title").exists())
                .andExpect(jsonPath("$.data.recommendations[0].reason").exists());

        // 导出报表：包含“运营统计”和“活动建议”两个工作表
        byte[] exported = mockMvc.perform(get("/api/stats/export"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX_CONTENT_TYPE))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(exported))) {
            assertEquals("网约车司机运营数据统计报表", workbook.getSheetAt(0).getRow(0).getCell(0).toString());
            assertEquals("活动建议", workbook.getSheetAt(1).getSheetName());
            assertEquals("优先级", workbook.getSheetAt(1).getRow(2).getCell(0).toString());
        }
    }

    @Test
    void recommendationsWithoutData_returnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/stats/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.metrics.totalDrivers").value(0))
                .andExpect(jsonPath("$.data.recommendations").isEmpty());
    }

    @Test
    void uploadEmptyFile_returnsBadRequestWithMessage() throws Exception {
        mockMvc.perform(multipart("/api/stats/import")
                        .file(new MockMultipartFile("file", "empty.xlsx", XLSX_CONTENT_TYPE, new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", containsString("为空")));
    }

    @Test
    void uploadNonExcelFile_returnsBadRequestWithMessage() throws Exception {
        byte[] text = "司机ID,司机姓名".getBytes(StandardCharsets.UTF_8);
        mockMvc.perform(multipart("/api/stats/import")
                        .file(new MockMultipartFile("file", "司机数据.xlsx", XLSX_CONTENT_TYPE, text)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("不是有效的 Excel")));
    }

    @Test
    void uploadWithoutMultipart_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/stats/import"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", containsString("请选择")));
    }

    @Test
    void requestWithWrongHttpMethod_returns405InsteadOf500() throws Exception {
        // /api/stats 只支持 GET：用 POST 请求应返回 405，而不是被兜底成 500“服务器处理失败”
        mockMvc.perform(post("/api/stats"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value(405));
    }

    @Test
    void requestUnknownApiPath_returns404InsteadOf500() throws Exception {
        mockMvc.perform(get("/api/not-exists"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void failedImport_keepsPreviousDataUntouched() throws Exception {
        byte[] valid = buildXlsx(new Object[][]{
                {"D001", "张三", "2026-01-05", 120, 350.5},
                {"D002", "李四", "2026-01-06", 86, 210}});
        mockMvc.perform(multipart("/api/stats/import")
                        .file(new MockMultipartFile("file", "正常数据.xlsx", XLSX_CONTENT_TYPE, valid)))
                .andExpect(status().isOk());

        // 第二次导入的文件里司机ID重复，校验不通过
        byte[] duplicated = buildXlsx(new Object[][]{
                {"D001", "王五", "2026-01-07", 30, 50},
                {"D001", "赵六", "2026-01-07", 40, 60}});
        mockMvc.perform(multipart("/api/stats/import")
                        .file(new MockMultipartFile("file", "重复ID.xlsx", XLSX_CONTENT_TYPE, duplicated)))
                .andExpect(status().isBadRequest());

        // 上一次导入成功的统计结果仍然保留
        mockMvc.perform(get("/api/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDrivers").value(2))
                .andExpect(jsonPath("$.data.totalOrders").value(206));
    }

    @Test
    void uploadDuplicateDriverId_returnsRowNumbers() throws Exception {
        byte[] xlsx = buildXlsx(new Object[][]{
                {"D001", "张三", "2026-01-05", 120, 350.5},
                {"D001", "李四", "2026-01-05", 86, 210}});

        mockMvc.perform(multipart("/api/stats/import")
                        .file(new MockMultipartFile("file", "司机数据.xlsx", XLSX_CONTENT_TYPE, xlsx)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("第2行")))
                .andExpect(jsonPath("$.message", containsString("第3行")));
    }

    @Test
    void exportWithoutData_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/stats/export"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("暂无统计数据")));
    }

    @Test
    void indexPage_rendersThymeleafTemplate() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("网约车司机运营统计")));
    }

    /** 生成一份带表头的测试用 xlsx */
    private byte[] buildXlsx(Object[][] rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("司机数据");
            String[] headers = {"司机ID", "司机姓名", "入网日期", "完成订单数", "补贴金额"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    Object value = rows[r][c];
                    if (value instanceof Number number) {
                        row.createCell(c).setCellValue(number.doubleValue());
                    } else {
                        row.createCell(c).setCellValue(String.valueOf(value));
                    }
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        }
    }
}
