# 箱包 MES 智能排产系统（mes-scheduler）

《JavaEE 框架应用开发》期末项目：基于 Spring Boot 的箱包制造执行系统，核心模块为智能排产，并打通“排产 → 派工 → 报工 → 质检 → 入库 → 计件薪资”的业务闭环。

## 技术栈

- JDK 21、Spring Boot 3.2.5、MyBatis-Plus 3.5.7、MySQL 8
- 原生 HTML/CSS/JS 工作台（无构建依赖，随 Spring Boot 静态资源发布）
- 统一返回结构、全局异常处理、traceId 日志、参数校验、事务

## 功能

| 模块 | 说明 |
|---|---|
| 智能排产 | 混合策略（优先级→CR→交期 + 最早完工选机）与纯 EDD 对照；工单选择、CR/粒度/换型/冻结边界配置；约束校验；按工单/设备/日期筛选明细；冲突说明 |
| 设备管理 | 6 台设备状态维护，停机参与排产过滤，演示“设备不可用 → 整单阻断” |
| 派工 | 由排产明细生成派工单，按工单+工序去重 |
| 报工 | 按工序报工：合格/不良/报废、工时、班次、异常标记与说明；报工记录多条件查询 |
| 质检入库 | 全检开单、成品入库、订单进度回写、已质检/已入库查询 |
| 计件薪资 | 报工时快照当时工价与金额；按人员/班次/时间段汇总与明细；工价维护只影响后续新报工 |
| 报表与审计 | 订单交付、质检合格率、工资总额、工单全链路追溯、操作审计 |
| 登录认证 | JWT（HS256）+ BCrypt；`/api/**` 除登录外统一拦截；工价修改仅 ADMIN |
| 缓存 | Caffeine + Spring Cache：设备列表、计件工价缓存 10 分钟；写操作主动失效；`/cache-stats` 查看命中率 |

## 快速启动

1. 建库并导入 SQL（按顺序）：
   - `sql/schema.sql`
   - `sql/exp3_chain.sql`
   - `sql/exp3_upgrade.sql`
   - `sql/auth_cache.sql`
   - `sql/worker_bind.sql`（worker 绑定 E001；全新库可直接用 auth_cache 已含 employee_no 字段）
   - `sql/price_snapshot.sql`（报工快照工价/金额，改价只影响之后的新报工）
   - `sql/worker_bind.sql`（worker 绑定 E001；全新库可直接用 auth_cache 已含 employee_no 字段）
   - `sql/price_snapshot.sql`（报工快照工价/金额，改价只影响之后的新报工）
2. 修改 `src/main/resources/application.yml` 的数据库账号密码（默认 `root/123456`、库 `tencent_mes`）
3. 启动：`mvn spring-boot:run` 或 `mvn -DskipTests package && java -jar target/mes-scheduler-1.0.0.jar`
4. 浏览器打开 `http://localhost:8080/`
5. 登录账号（首次启动自动初始化）：`admin / 123456`（管理员）、`planner / 123456`（排产员，不能改工价）、`worker / 123456`（工人张伟 E001：只看到本人 5 张派工单与本人薪资，报工只能报本人派工单）

演示顺序：排产（5 单 25 条）→ 派工 → 报工（填工时/异常）→ 质检 → 入库 → 薪资（按班次/日期筛选、改工价）→ 报表（链路追溯/审计）。

## 目录

```
src/main/java/com/mes/scheduler
├─ controller   排产、生产执行接口
├─ service      事务编排与查询
├─ strategy     策略工厂、规则/EDD、约束校验
├─ mapper       MyBatis-Plus Mapper 与 XML
├─ entity / dto / vo
└─ common       统一返回、异常、traceId 过滤器
src/main/resources
├─ static       前端工作台（index.html / css / js）
├─ mapper       SQL 映射
└─ application.yml
sql             建表、链路扩展、期末升级脚本
postman         接口测试集合
```

## 接口简表

- 排产：`POST /api/sched/task`、`POST /api/sched/task/{id}/execute`、`GET /api/sched/result/{id}/items|conflicts`、`GET /api/sched/equipments`、`POST /api/sched/equipment/{id}/status`
- 执行：`POST /api/production/dispatch/{taskId}`、`POST /api/production/report`、`GET /api/production/reports`
- 质检入库：`GET /pending-check`、`POST /check`、`GET /pending-inbound`、`POST /inbound`、`GET /checked`、`GET /inbound-list`
- 薪资：`GET /payroll`、`GET /payroll/details`、`GET /piece-rates`、`PUT /piece-rates/{processCode}`
- 报表：`GET /summary`、`GET /chain`、`GET /audit-logs`、`GET /cache-stats`
- 认证：`POST /api/auth/login`、`GET /api/auth/me`（其余接口需 `Authorization: Bearer <token>`）

## 数据库脚本说明

- `schema.sql`：基础 10 张表与样例数据
- `exp3_chain.sql`：订单、派工、报工、质检、入库、工价 6 张表
- `exp3_upgrade.sql`：报工工时/班次/异常字段、冲突说明表、操作审计表
