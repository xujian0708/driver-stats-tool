# 网约车司机运营数据统计小工具

上传司机运营数据 Excel，自动完成汇总统计，并支持把统计结果导出为 Excel 报表。

- 技术栈：Java 17、Spring Boot 3.5、Apache POI 5.5、Thymeleaf、Spring Data JPA、H2（内嵌数据库）
- 无需安装数据库，也无需单独安装 Maven（项目自带 Maven Wrapper）

## 1. 项目目录结构

```
driver-stats-tool/
├── pom.xml                                     Maven 依赖与构建配置
├── mvnw / mvnw.cmd                             Maven Wrapper（无需安装 Maven）
├── .mvn/wrapper/maven-wrapper.properties       Wrapper 指定的 Maven 版本
├── sample/
│   └── 司机运营数据导入模板.xlsx                 导入模板（含示例数据，可直接用来测试）
└── src
    ├── main
    │   ├── java/com/example/driverstats
    │   │   ├── DriverStatsApplication.java     启动类
    │   │   ├── controller
    │   │   │   ├── DriverStatsController.java  统计相关接口（导入 / 查询 / 导出 / 模板）
    │   │   │   └── PageController.java         首页
    │   │   ├── exception
    │   │   │   ├── BusinessException.java      业务异常
    │   │   │   └── GlobalExceptionHandler.java  统一异常转 JSON 提示
    │   │   ├── model
    │   │   │   ├── ApiResponse.java            统一返回结构
    │   │   │   ├── DailyDriverStat.java        每日新增司机统计
    │   │   │   ├── DriverRecord.java           司机记录（JPA 实体）
    │   │   │   └── StatsSummary.java           汇总统计结果
    │   │   ├── repository
    │   │   │   └── DriverRecordRepository.java  数据访问层
    │   │   └── service
    │   │       ├── ExcelImportService.java     Excel 解析 + 异常校验
    │   │       ├── DriverStatsService.java     核心统计逻辑 + 入库
    │   │       └── ExcelExportService.java     导出报表 + 生成模板
    │   └── resources
    │       ├── application.yml                 端口、H2、上传大小等配置
    │       └── templates/index.html            前端页面（Thymeleaf）
    └── test
        ├── java/com/example/driverstats
        │   ├── DriverStatsIntegrationTest.java 接口全链路集成测试
        │   └── service
        │       ├── ExcelImportServiceTest.java 导入与边界用例
        │       ├── DriverStatsServiceTest.java 统计逻辑
        │       └── ExcelExportServiceTest.java 导出内容
        └── resources/application-test.yml       测试环境使用内存 H2
```

## 2. 启动步骤

环境要求：JDK 17 及以上（命令行执行 `java -version` 确认）。

在项目根目录（pom.xml 所在目录）执行以下任意一种方式：

```bat
:: 方式一：使用自带的 Maven Wrapper（推荐，无需安装 Maven）
mvnw.cmd spring-boot:run

:: 方式二：本机已安装 Maven 时
mvn spring-boot:run

:: 方式三：先打包再运行 jar
mvnw.cmd clean package
java -jar target/driver-stats-tool-1.0.0.jar
```

macOS / Linux 把 `mvnw.cmd` 换成 `./mvnw`。

启动成功后浏览器访问：<http://localhost:8080>

说明：

- 首次启动需要下载依赖，耗时较长，之后会快很多。
- 如果依赖下载很慢，可以在 `~/.m2/settings.xml` 的 `<mirrors>` 中加入国内镜像：

```xml
<mirror>
    <id>aliyunmaven</id>
    <mirrorOf>*</mirrorOf>
    <name>阿里云公共仓库</name>
    <url>https://maven.aliyun.com/repository/public</url>
</mirror>
```

- 端口被占用时，可改 `src/main/resources/application.yml` 中的 `server.port`，或启动时追加 `--server.port=8081`。

## 3. 如何测试导入 / 导出

1. 打开 <http://localhost:8080>，点击「下载导入模板」，得到 `司机运营数据导入模板.xlsx`（项目 `sample/` 目录下也有一份）。
2. 模板表头共 5 列：司机ID、司机姓名、入网日期、完成订单数、补贴金额。可以继续补充数据，也可以直接使用模板里的示例数据。
3. 页面选择该文件，点击「开始统计」。页面会显示：
   - 总新增司机数量、总订单量、补贴总金额
   - 按入网日期分组的每日新增司机数量
4. 点击「下载统计报表」，得到 `司机运营统计报表_时间戳.xlsx`。
5. 统计结果保存在 H2 中，刷新页面或重启服务后仍可查看和导出。每次导入会替换上一次导入的数据。

异常场景验证（页面会给出红色提示，不会导入任何数据）：

| 场景 | 做法示例 | 提示内容 |
| --- | --- | --- |
| 文件为空 | 新建一个 0 字节的 `.xlsx` 文件上传 | 上传的文件为空 |
| 非 Excel 文件 | 把 `.txt` / `.csv` 文件改名为 `.xlsx` 上传 | 文件内容不是有效的 Excel 文件 |
| 扩展名不对 | 上传 `.txt` 文件 | 仅支持 .xlsx / .xls 格式的 Excel 文件 |
| 司机ID 重复 | 第 2 行和第 4 行填同一个司机ID | 存在重复的司机ID —— 司机ID[D001] 出现在第2行、第4行 |
| 订单数不是数字 | 某行「完成订单数」填 `abc` | 第2行：[完成订单数] 不是有效的数字："abc" |
| 补贴金额不是数字 | 某行「补贴金额」填 `十二元` | 第2行：[补贴金额] 不是有效的数字："十二元" |

提示中的行号与 Excel 左侧显示的行号一致（第 1 行是表头）。

查看数据库：浏览器打开 <http://localhost:8080/h2-console>，JDBC URL 填 `jdbc:h2:file:./data/driver-stats`，用户名 `sa`，密码留空。

## 4. 接口列表

| 方法 | 地址 | 说明 |
| --- | --- | --- |
| GET | `/` | 首页 |
| POST | `/api/stats/import` | 上传 Excel（表单字段名 `file`），返回统计结果 |
| GET | `/api/stats` | 查询当前统计结果 |
| GET | `/api/stats/export` | 下载统计报表 |
| GET | `/api/stats/template` | 下载导入模板 |

## 5. 单元测试

```bat
mvnw.cmd test
```

| 测试类 | 覆盖内容 |
| --- | --- |
| ExcelImportServiceTest | 空文件、非 Excel 文件、扩展名错误、只有表头、缺少列、重复ID（校验行号）、订单数/补贴金额非法数字、小数订单数、负数、非法日期、正常解析 |
| DriverStatsServiceTest | 空数据、总量与每日分组统计、导入时替换旧数据、从数据库查询统计 |
| ExcelExportServiceTest | 导出报表内容、报表文件名、导入模板内容 |
| DriverStatsIntegrationTest | 启动完整服务：导入 -> 查询 -> 导出全链路，以及空文件、非 Excel、重复ID、无数据导出、不带文件的请求、首页渲染 |

## 6. 配置说明

配置文件：`src/main/resources/application.yml`

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `server.port` | `8080` | 服务端口 |
| `spring.datasource.url` | `jdbc:h2:file:./data/driver-stats` | H2 数据文件位置（项目目录下 `data/`）。改为 `jdbc:h2:mem:driver-stats` 则使用内存库，重启后数据清空 |
| `spring.servlet.multipart.max-file-size` | `20MB` | 上传文件大小上限 |
