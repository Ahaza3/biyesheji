# 校园二手循环交易系统

前后端独立启动。前端为拾集校园布告栏，使用静态示例数据。后端暂无业务接口和数据库表。

## 后端 · IntelliJ IDEA

使用 JDK 17、Maven 3.9。打开 `backend`，加载 `pom.xml` 作为 Maven 项目，在 IDEA 中运行 `CampusMarketApplication`。也可以在该目录执行以下命令。

```powershell
mvn spring-boot:run
```

Spring Boot 3.5.7 监听 8080，统一路径为 `/api`。在控制器中直接声明业务路径即可。MyBatis 3.0.5 的接口放在 `com.hzx.market.mapper` 并使用 `@Mapper`，XML 放在 `src/main/resources/mapper`。空项目启动时提示未找到 Mapper 属于预期情况。

## 前端 · VS Code

打开 `frontend`，使用 Node.js 24。在新环境首次安装执行 `npm ci`，本机已安装依赖，可直接启动。

```powershell
npm.cmd run dev
```

访问 [本地首页](http://localhost:5173/) 预览 A 版校园布告栏，使用 Vue 2.7.16 和 Element UI 2.15.14，支持分类切换和商品详情预览。Vue 2 已停止维护，选用该版本是为了兼容报告指定的 Element UI。

开发时请求相对路径 `/api/...`，Vite 会将路径原样转发到 `http://127.0.0.1:8080`。未定义的接口返回 404。

## MySQL

启动空框架无需建库。开发数据访问功能前，请准备 MySQL 数据库和用户，在 IDEA 后端运行配置的环境变量中填写以下值。不要将密码写入源码。

| 变量 | 用途 |
| --- | --- |
| DB_URL | JDBC 地址，默认连接 localhost:3306 的 campus_market 库 |
| DB_USERNAME | 用户名，默认 campus_market |
| DB_PASSWORD | 数据库密码，默认空 |

配置文件为 `backend/src/main/resources/application.yml`。项目不会自动创建表或导入数据。

## 构建检查

在 `frontend` 执行 `npm.cmd run build`，输出到 `dist`。在 `backend` 执行 `mvn package`，运行 Spring 和 MyBatis 加载测试并打包到 `target`。该测试不校验 MySQL 连接。


