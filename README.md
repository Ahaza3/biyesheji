# 拾集 · 校园二手循环交易系统

前端 Vue 2.7、Element UI 2、Vite 7，后端 Java 17、Spring Boot 3.5、MyBatis，数据库 MySQL 8。当前可演示模拟校园认证、商品管理、筛选、收藏、预约、取消重约、订单留言、交接和模拟结算。P1 已加入争议举证与裁定、双盲评价、举报复核、处罚申诉、消息中心、个性化推荐和管理统计。

## 本机运行

本机已有初始化后的 campus_market 库时直接从第 2 步开始。服务不会在启动时自动建表或覆盖数据。

1. **仅新环境** 使用 MySQL 8.0.16 以上版本，在仓库根目录打开 MySQL 命令行客户端，选择专用空库后依次执行以下命令。遇到错误先停止，已存在业务表时不要重复导入。data.sql 包含公开的虚构账号，限隔离演示环境。

```sql
CREATE DATABASE campus_market CHARACTER SET utf8mb4;
USE campus_market;
SOURCE database/schema.sql
SOURCE database/data.sql
```

2. 在 backend 工作目录启动后端。使用 JDK 17、Maven 3.9，设置环境变量 DB_USERNAME、DB_PASSWORD，或写入本地 backend/config/application.properties（已忽略）。DB_URL 默认指向 localhost:3306/campus_market。新环境建议使用仅有本库业务读写权限的账号。上传文件默认保存在 backend/uploads，可通过 MARKET_UPLOAD_DIR 单独指定。

```powershell
cd backend
mvn spring-boot:run
```

3. 在另一终端使用 Node.js 24 启动前端。已有依赖时可跳过 npm ci。

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

打开 [拾集首页](http://localhost:5173/)。Vite 将 /api 转发至 127.0.0.1:8080，保留原 Host 供后端验证同源请求。IDEA 运行 CampusMarketApplication 时工作目录应设为 backend。

## 本地演示

演示密码为 `ShijiDemo!26`，与数据库连接密码无关。请勿将这套账号用于公开环境。

| 用户名 | 用途 |
|---|---|
| seller | 已认证卖家，发布教材等示例商品 |
| buyer1、buyer2 | 已认证买家，使用不同浏览器会话测试同时预约 |
| student | 未认证用户，可用周禾 / DEMO004 模拟认证 |
| admin | 预置管理员，可进入商品巡查和管理工作台 |

另有方圆 / DEMO005、李可 / DEMO006 可用于新注册用户。每条虚构学籍只能绑定一次。

教材带两个时段，初始化后的第 1、2 天生效。时段已过时，卖家可从“我的发布”编辑并补充未来时段。建议先演示取消重约，再操作双方交接确认。订单完成后商品售出，不会自动重新上架。争议中的商品保持锁定，由管理员领取并裁定。

## P1 演示入口

- 首页切换「为你推荐」「最新发布」「热门好物」。个人主页可按买家、卖家身份查看信用与公开评价。
- 我的订单中，单方确认后申请争议并追加证据。管理员从「管理工作台 → 争议」领取、查阅和裁定。成交后 7 天内可在订单中互评，只选星级即可提交。提交后可核对回执编号。断网时先重新加载查询结果，当前页面会保留未提交的评价。
- 商品详情和订单内可举报。管理员处理举报后可执行处罚，用户在「我的审核」申诉。违规商品通过「我的发布」修改保存，再单独提交复核。
- 消息中心支持分类、仅未读、全部已读和业务跳转。管理工作台中点击统计指标可核对明细。

本轮结果与截图见 [P1 验证记录](docs/p1-verification.md)。

## P0 联调说明

- 点击商品详情中的卖家昵称可查看公开主页。商品链接使用 `/?product=商品编号`，每次打开重新校验可见性。
- 预约时可刷新面交时段。价格或商品信息变动后需重新选择。断网后先点「查询预约结果」，查不到订单时可手动重试。离开详情后请到「我的订单」核对。
- `POST /api/orders` 首次创建返回 201，相同预约重试返回 200。`GET /api/orders/booking` 用原有的 productId、slotId、version、requestNo 查询当前买家的预约，只返回 found 和命中时的 orderId。
- 编辑页使用 `PATCH /api/products/{id}`，只修改文案或价格时保留原时段。单独更新时段可使用 `PUT /api/products/{id}/slots`，提交 version 与完整 slots 数组。原有整体 PUT 接口仍可用。
- 在我的订单中按身份、状态筛选，展开预约快照查看当时的描述和图片。历史订单不授予新买家访问权。
- admin 的商品巡查只覆盖交易安全所需的下架路径。下架后不自动复售。争议裁定和违规商品修改复核属于 P1，请用隔离的测试数据演示这些不可自行撤回的动作。

本轮环境、结果及证据见 [P0 验证记录](docs/p0-verification.md)。

## 核心交易回归

[P2-01 本地回归记录](docs/core-regression.md) 包含订单倒计时、评价截止与公开、管理员巡查、账号隔离及并发冲突验证。单方评价满 7 天即可公开读取，通知仍按定时任务发送。

## 构建与隔离测试

- frontend 下执行 `npm.cmd run build`。backend 下执行 `mvn package`。未显式指定隔离测试库时，只执行基础加载测试。
- 完整测试要求新建独立的测试库，名称为 campus_market_test_ 加数字，例如 campus_market_test_001。在该库依次导入上述两个脚本。不要复用开发或演示库。并发测试会在测试库保留订单，便于检查。
- 在 backend 目录运行下列 PowerShell 命令。测试完成后清除本终端的测试库覆盖值。

```powershell
$env:DB_URL='jdbc:mysql://localhost:3306/campus_market_test_001?serverTimezone=Asia/Shanghai&characterEncoding=UTF-8'
try { mvn test } finally { Remove-Item Env:DB_URL }
```

测试涵盖学籍唯一、公开资料、订单唯一、联合外键、结算与申诉防重、跨时段并发抢约、旧取消重放、留言隔离、预约回滚及到期分支。完整异常复测和论文对照实验尚未完成。


