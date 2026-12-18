# 网约车司机运营数据统计小工具

上传司机运营数据 Excel，自动完成汇总统计、生成活动建议，并支持把统计结果导出为 Excel 报表。

- 技术栈：Java 17、Spring Boot 3.5、Apache POI 5.5、Thymeleaf、Spring Data JPA、MySQL 8
- 数据保存在本地 MySQL（单元测试使用内存 H2，不依赖 MySQL），无需单独安装 Maven（项目自带 Maven Wrapper）
- 向领导汇报用的材料（目标、范围、验证结果、亮点、待确认项）见 [docs/交付说明.md](docs/交付说明.md)

## 1. 项目目录结构

```
driver-stats-tool/
├── pom.xml                                     Maven 依赖与构建配置
├── mvnw / mvnw.cmd                             Maven Wrapper（无需安装 Maven）
├── .mvn/wrapper/maven-wrapper.properties       Wrapper 指定的 Maven 版本
├── start.bat                                   Windows 一键启动脚本（start.bat 连 MySQL，start.bat h2 用内置数据库）
├── docs/交付说明.md                             汇报材料：目标、范围、验证结果、亮点、待确认项
├── sample/
│   ├── 司机运营数据导入模板.xlsx                 导入模板（含 3 行示例数据）
│   └── 演示数据-90名司机.xlsx                    演示用数据（90 名司机、两周，可触发 3 条活动建议）
├── config/application.yml                       本地 MySQL 账号密码（不提交到仓库，需自行创建）
└── src
    ├── main
    │   ├── java/com/example/driverstats
    │   │   ├── DriverStatsApplication.java     启动类
    │   │   ├── config
    │   │   │   └── RecommendationProperties.java 活动推荐规则的阈值
    │   │   ├── controller
    │   │   │   ├── DriverStatsController.java  统计相关接口（导入 / 查询 / 活动建议 / 导出 / 模板）
    │   │   │   └── PageController.java         首页
    │   │   ├── exception
    │   │   │   ├── BusinessException.java      业务异常
    │   │   │   └── GlobalExceptionHandler.java  统一异常转 JSON 提示
    │   │   ├── model
    │   │   │   ├── ApiResponse.java            统一返回结构
    │   │   │   ├── DailyDriverStat.java        每日新增司机统计
    │   │   │   ├── DriverRecord.java           司机记录（JPA 实体）
    │   │   │   ├── StatsSummary.java           汇总统计结果
    │   │   │   ├── ActivityRecommendation.java 一条活动建议
    │   │   │   ├── RecommendationMetrics.java  生成建议用到的关键指标
    │   │   │   ├── RecommendationReport.java   活动推荐结果
    │   │   │   └── Priority.java               建议的优先级
    │   │   ├── repository
    │   │   │   └── DriverRecordRepository.java  数据访问层
    │   │   └── service
    │   │       ├── ExcelImportService.java     Excel 解析 + 异常校验
    │   │       ├── DriverStatsService.java     核心统计逻辑 + 入库
    │   │       ├── ActivityRecommendationService.java 根据统计结果推荐运营活动
    │   │       └── ExcelExportService.java     导出报表 + 生成模板
    │   └── resources
    │       ├── application.yml                 端口、MySQL 连接、推荐阈值、上传大小等配置
    │       └── templates/index.html            前端页面（Thymeleaf）
    └── test
        ├── java/com/example/driverstats
        │   ├── DriverStatsIntegrationTest.java 接口全链路集成测试
        │   └── service
        │       ├── ExcelImportServiceTest.java 导入与边界用例
        │       ├── DriverStatsServiceTest.java 统计逻辑
        │       ├── ActivityRecommendationServiceTest.java 活动推荐规则
        │       └── ExcelExportServiceTest.java 导出内容
        └── resources/application-test.yml       测试环境使用内存 H2
```

## 2. 启动步骤

环境要求：

- JDK 17 及以上（命令行执行 `java -version` 确认）。
- 本机已安装并启动 MySQL 8（默认连接 `127.0.0.1:3306`）。

第一次启动前，先配置 MySQL 账号。账号密码**不要**写进 `src/main/resources/application.yml`（该文件会提交到仓库），在项目根目录下新建 `config/application.yml`：

```yaml
spring:
  datasource:
    username: 你的MySQL用户名
    password: "你的MySQL密码"
```

`config/` 目录已被 `.gitignore` 忽略。也可以改用环境变量 `DB_USERNAME`、`DB_PASSWORD` 代替这个文件。

账号需要有权在 MySQL 中创建数据库和表（首次启动会自动创建 `driver_stats` 库和 `driver_record` 表）。如果账号没有建库权限，请让管理员先执行 `CREATE DATABASE driver_stats DEFAULT CHARACTER SET utf8mb4;`。

在项目根目录（pom.xml 所在目录）执行以下任意一种方式：

```bat
:: 方式一：一键启动脚本（推荐）。连接 MySQL；如果本机暂时没有可用的 MySQL，改用 start.bat h2
start.bat

:: 方式二：使用自带的 Maven Wrapper（无需安装 Maven）
mvnw.cmd spring-boot:run

:: 方式三：本机已安装 Maven 时
mvn spring-boot:run

:: 方式四：先打包再运行 jar
mvnw.cmd clean package
java -jar target/driver-stats-tool-1.0.0.jar
```

macOS / Linux 把 `mvnw.cmd` 换成 `./mvnw`。请在项目根目录下启动，这样才能读取到 `config/application.yml` 里的 MySQL 账号。

`start.bat` 第一次运行时如果还没有 jar，会自动先打包；也可以把快捷方式发到桌面，双击启动。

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
- 启动时如果提示 `Access denied for user ...`，说明 MySQL 账号或密码不对，修改 `config/application.yml` 即可。
- 本机没有可用的 MySQL 时，可以改用内置的 H2 数据库启动（数据保存在项目目录的 `data/` 下，重启后仍在，功能与 MySQL 模式完全相同）：

```bat
start.bat h2
```

  等价的完整命令是 `java -jar target\driver-stats-tool-1.0.0.jar --spring.datasource.url=jdbc:h2:file:./data/driver-stats --spring.datasource.driver-class-name=org.h2.Driver --spring.datasource.username=sa --spring.datasource.password=`。注意 H2 和 MySQL 是两个独立的数据库，切换后需要重新导入数据。

## 3. 如何测试导入 / 导出

1. 打开 <http://localhost:8080>，点击「下载导入模板」，得到 `司机运营数据导入模板.xlsx`（项目 `sample/` 目录下也有一份）。
2. 模板表头共 5 列：司机ID、司机姓名、入网日期、完成订单数、补贴金额。可以继续补充数据，也可以直接使用模板里的示例数据。想看更完整的效果，可以直接上传 `sample/演示数据-90名司机.xlsx`。
3. 页面选择该文件，点击「开始统计」。页面会显示：
   - 总新增司机数量、总订单量、补贴总金额
   - 按入网日期分组的每日新增司机数量（柱状图）
   - 数据洞察（零单司机占比、单均补贴、新增趋势等）
   - 活动推荐：根据这些指标给出的运营活动建议，按优先级排序
4. 点击「下载统计报表」，得到 `司机运营统计报表_时间戳.xlsx`，包含「运营统计」和「活动建议」两个工作表。
5. 统计结果保存在 MySQL 中，刷新页面或重启服务后仍可查看和导出。每次导入会替换上一次导入的数据。

### 活动推荐规则

系统根据本次导入的数据计算关键指标，命中下表中的规则时给出对应的活动建议。阈值可在 `application.yml` 的 `recommend` 下调整。

| 规则 | 触发条件（默认值） | 建议的活动 | 优先级 |
| --- | --- | --- | --- |
| 零单司机占比偏高 | 完成订单为 0 的司机占比 ≥ 15% | 新手首单冲单奖 | 高 |
| 新增明显放缓 | 后半段日均新增比前半段下降 ≥ 20% | 拉新活动加码 | 高 |
| 新增明显加快 | 后半段日均新增比前半段增长 ≥ 20% | 新司机留存承接 | 中 |
| 单均补贴偏高 | 补贴总额 ÷ 总订单量 ≥ 2 元/单 | 补贴结构优化 | 中 |
| 新增集中在一天 | 司机 ≥ 10 人，且单日新增占比 ≥ 40% | 高峰渠道复盘 | 低 |
| 以上都不命中 | — | 保持常规运营节奏 | 低 |

这些规则是通用的运营经验，具体阈值和活动形式请结合实际业务调整。

异常场景验证（页面会弹出失败提示，不会导入任何数据）：

| 场景 | 做法示例 | 提示内容 |
| --- | --- | --- |
| 文件为空 | 新建一个 0 字节的 `.xlsx` 文件上传 | 上传的文件为空 |
| 非 Excel 文件 | 把 `.txt` / `.csv` 文件改名为 `.xlsx` 上传 | 文件内容不是有效的 Excel 文件 |
| 扩展名不对 | 上传 `.txt` 文件 | 仅支持 .xlsx / .xls 格式的 Excel 文件 |
| 司机ID 重复 | 第 2 行和第 4 行填同一个司机ID | 存在重复的司机ID —— 司机ID[D001] 出现在第2行、第4行 |
| 订单数不是数字 | 某行「完成订单数」填 `abc` | 第2行：[完成订单数] 不是有效的数字："abc" |
| 补贴金额不是数字 | 某行「补贴金额」填 `十二元` | 第2行：[补贴金额] 不是有效的数字："十二元" |

提示中的行号与 Excel 左侧显示的行号一致（第 1 行是表头）。

## 4. 接口列表

| 方法 | 地址 | 说明 |
| --- | --- | --- |
| GET | `/` | 首页 |
| POST | `/api/stats/import` | 上传 Excel（表单字段名 `file`），返回统计结果 |
| GET | `/api/stats` | 查询当前统计结果 |
| GET | `/api/stats/recommendations` | 查询关键指标和基于统计结果的活动建议 |
| GET | `/api/stats/export` | 下载统计报表（含活动建议） |
| GET | `/api/stats/template` | 下载导入模板 |

## 5. 单元测试

```bat
mvnw.cmd test
```

| 测试类 | 覆盖内容 |
| --- | --- |
| ExcelImportServiceTest | 空文件、非 Excel 文件、扩展名错误、只有表头、缺少列、重复ID（校验行号）、订单数/补贴金额非法数字、小数订单数、负数、非法日期、正常解析 |
| DriverStatsServiceTest | 空数据、总量与每日分组统计、导入时替换旧数据、从数据库查询统计 |
| ActivityRecommendationServiceTest | 无数据、零单占比、新增放缓、新增加快、补贴偏高、高峰集中、全部正常、关键指标计算 |
| ExcelExportServiceTest | 导出报表内容、活动建议工作表、报表文件名、导入模板内容 |
| DriverStatsIntegrationTest | 启动完整服务：导入 -> 查询 -> 活动建议 -> 导出全链路；空文件、非 Excel、重复ID、无数据导出、不带文件的请求；导入失败不覆盖已有数据；请求方式错误返回 405、接口不存在返回 404；首页渲染 |

单元测试使用内存 H2，不连接 MySQL。当前共 40 个用例，全部通过。

## 6. 配置说明

配置文件：`src/main/resources/application.yml`（MySQL 账号在 `config/application.yml`）

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `server.port` | `8080` | 服务端口 |
| `spring.datasource.url` | `jdbc:mysql://127.0.0.1:3306/driver_stats?...` | MySQL 连接地址，库名 `driver_stats` 不存在时自动创建 |
| `spring.datasource.username` / `password` | 从环境变量 `DB_USERNAME` / `DB_PASSWORD` 读取 | 建议写在 `config/application.yml` 中 |
| `recommend.*` | 见文件内注释 | 活动推荐规则的阈值 |
| `spring.servlet.multipart.max-file-size` | `20MB` | 上传文件大小上限 |
