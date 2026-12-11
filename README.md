# 锤子很忙 · 旧改管理系统脚手架

基于 [RuoYi-Vue](https://gitee.com/y_project/RuoYi-Vue) v3.9.2 的前后端分离快速开发脚手架，已完成安全与依赖加固，作为旧改管理系统的业务开发底座。**当前仓库仍是通用后台框架，尚未包含旧改业务模块**（线索、报价、合同、施工、仓库、经营平台等），业务功能需在其上二次开发。

## 技术栈

| 层 | 技术 | 版本 |
| --- | --- | --- |
| 后端 | Spring Boot / JDK | 4.0.3 / 17 |
| 后端 | Spring Security + JJWT | 0.12.6 |
| 后端 | MyBatis / PageHelper / Druid | 4.0.1 / 6.1.1 / 1.2.28 |
| 后端 | MySQL / Redis / Quartz | 8 / — / — |
| 前端 | Vue / Vite / Element Plus | 3.5.26 / 6.4.1 / 2.13.1 |
| 前端 | Pinia / Vue Router / ECharts | 3.0.4 / 4.6.4 / 5.6.0 |

## 目录结构

```text
source_code/
├── pom.xml                     后端父工程：依赖版本统一管理（含加固后的版本锁定）
├── ruoyi-admin/                 Web 服务入口；application*.yml、logback.xml、启动类 RuoYiApplication
│   └── src/main/resources/     application.yml（公共）/ dev / prod 三份配置 + MyBatis 配置
├── ruoyi-framework/             框架核心：Security 配置、JWT 过滤器、切面（限流/幂等/数据权限）、拦截器
├── ruoyi-system/                系统模块：用户、角色、菜单、部门、字典、参数等业务实体与 Mapper
├── ruoyi-common/                通用工具：注解、枚举、Redis 封装、AjaxResult、异常处理、工具类
├── ruoyi-generator/             代码生成器（前后端 CRUD 代码一键生成）
├── ruoyi-quartz/                定时任务调度
├── ruoyi-ui/                    前端工程（Vue 3 + Vite）
│   ├── src/api/                接口请求封装
│   ├── src/views/              页面组件
│   ├── src/router/             路由与动态权限菜单
│   ├── src/store/              Pinia 状态
│   ├── src/utils/request.js    axios 封装（含防重、429/409 处理）
│   ├── vite.config.js          Vite 配置（端口 80、/dev-api 代理、构建插件）
│   └── .env.development        API 前缀 /dev-api；.env.production 为 /prod-api
├── sql/                        初始化脚本：ry_20260321.sql（系统表与种子数据）、quartz.sql（调度表）
├── bin/                        打包与部署辅助脚本
├── ry.sh                       Linux 服务启停脚本（PROFILE=dev|prod）
├── ry.bat                      Windows 启动脚本
├── ruoyi-app/                   历史遗留目录，当前不参与构建，可忽略
└── doc/                        文档目录
```

### 关键文件速查

| 文件 | 作用 |
| --- | --- |
| `pom.xml` | 父 POM，统一依赖版本（Spring Boot 4.0.3、JDK 17、jjwt 0.12.6、POI 5.2.5 等） |
| `ruoyi-admin/.../RuoYiApplication.java` | Spring Boot 启动类 |
| `ruoyi-admin/src/main/resources/application.yml` | 公共配置（端口、Redis、Token、XSS、安全配置 `security.*`） |
| `application-dev.yml` / `application-prod.yml` | 环境差异配置与生产必填环境变量 |
| `ruoyi-framework/.../config/SecurityConfig.java` | Spring Security 链、CORS 单一入口、安全响应头 |
| `ruoyi-framework/.../config/ResourcesConfig.java` | `CorsConfigurationSource`、生产白名单 fail-fast 校验 |
| `ruoyi-framework/.../config/properties/SecurityProperties.java` | CORS / 安全响应头配置属性 |
| `ruoyi-framework/.../aspectj/DataScopeAspect.java` | 数据权限切面（产出结构化条件，不拼 SQL） |
| `ruoyi-framework/.../aspectj/RateLimiterAspect.java` | 限流切面（USER/STORE 维度、429、Redis 降级） |
| `ruoyi-framework/.../aspectj/IdempotentAspect.java` | 幂等切面（`X-Idempotency-Key` + Redis SETNX） |
| `ruoyi-framework/.../web/exception/GlobalExceptionHandler.java` | 全局异常处理（含 429/409 映射） |
| `ruoyi-system/src/main/resources/mapper/system/*Mapper.xml` | 系统模块 SQL；含 `dataScopeFilter` 静态片段 |
| `ruoyi-ui/src/main.js` | 前端入口 |
| `ruoyi-ui/src/utils/request.js` | axios 封装：Token 注入、防重、429/409 提示 |

## 快速开始

### 环境要求

- JDK 17+（本项目基于 JDK 17 构建验证）、Maven 3.8+
- MySQL 8（数据库名 `ry-vue`，字符集 utf8mb4）
- Redis（本地默认 6379）

### 1. 初始化数据库

```bash
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS \`ry-vue\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
mysql -uroot -p ry-vue < sql/ry_20260321.sql
mysql -uroot -p ry-vue < sql/quartz.sql
```

### 2. 启动后端

```bash
mvn clean package -DskipTests
java -jar ruoyi-admin/target/ruoyi-admin.jar --spring.profiles.active=dev
```

后端默认监听 `8080`。`dev` 为默认 profile，可通过命令行参数或 `SPRING_PROFILES_ACTIVE` 切换。

### 3. 启动前端

```bash
cd ruoyi-ui
npm install
npm run dev
```

前端默认监听 `80`，`/dev-api` 代理到后端 `http://localhost:8080`。浏览器访问 `http://localhost`，默认账号 `admin / admin123`（来自初始化 SQL，生产请立即修改）。

### 4. 启动脚本

- Linux / macOS：`./ry.sh start|stop|restart|status`
- Windows：`ry.bat`
- 两者均通过环境变量 `PROFILE=dev|prod` 选择环境，默认 `dev`。

## 加固改造说明

> 详细分析、逐条定位与验收清单见项目根目录的《框架优化方案_v1.0.md》。

### 已完成

- **P0 安全阻断（6 项）**：JWT 密钥外部化与强度校验、Druid/Swagger 生产关闭、异常信息收敛 + traceId、SQL 堆叠与黑名单治理、生产 debug 日志关闭。
- **P1 依赖与兼容性（6 项）**：jjwt 0.12.6、POI 5.2.5、`CachingConfigurer`、pagehelper 核心包 6.1.1、dataScope 预编译参数化、删除死配置。
- **P1 追加（2 项，代码已改造）**：
  - P1-7 跨域与安全响应头：`CorsConfigurationSource` 单一入口、生产白名单 fail-fast、安全响应头基线；
  - P1-8 限流/防重/幂等：限流维度与 429/`Retry-After`、409 幂等冲突、防重参数规范化、前端提示。**框架层已完成，业务 Controller 尚未标注**。
- **P2-1 环境隔离（配置三分离，已全部落地）**：公共/dev/prod 三份配置、敏感项环境变量化、prod 缺必填项即启动失败，并提供 `.env.example` 模板与启动脚本 `.env` 自动加载。详见下方「配置与环境隔离（P2-1）变更点」。

### 配置与环境隔离（P2-1）变更点

原仓库仅 `application.yml` + `application-druid.yml` 两份配置，环境参数混写、敏感项明文。本次改造后的结构与规则：

| 变更点 | 改造前 | 改造后 |
| --- | --- | --- |
| 配置文件 | `application.yml` + `application-druid.yml` | `application.yml`（公共）+ `application-dev.yml` + `application-prod.yml`；`application-druid.yml` 已删除，数据源下沉到 dev/prod |
| 上传路径 | `D:/ruoyi/uploadPath` 硬编码 | dev `${RUOYI_PROFILE:./uploadPath}`（跨平台相对路径）；prod `${RUOYI_PROFILE}` **必填绝对路径** |
| Token 密钥 | 明文 | dev 内置默认值；prod `${TOKEN_SECRET}` **必填** |
| 数据库口令 | `root/password` 明文 | dev 有默认值；prod `${DB_USERNAME}` / `${DB_PASSWORD}` **必填** |
| Redis | `localhost:6379` 硬编码 | `${REDIS_HOST}` / `${REDIS_PORT}` / `${REDIS_PASSWORD}` 可覆盖 |
| 日志级别 | 全局 `debug` | dev `debug` / prod `info` |
| 环境切换 | 手改配置文件 | `--spring.profiles.active=prod` 或 `SPRING_PROFILES_ACTIVE=prod`，默认 dev |

- **prod 5 项必填**（未注入即启动失败）：`TOKEN_SECRET`、`DB_USERNAME`、`DB_PASSWORD`、`RUOYI_PROFILE`、`CORS_ALLOWED_ORIGINS`。
- **dev 零配置可启动**：全部保留本地默认值，直接 `mvn spring-boot:run` 即可。
- **环境变量模板**：根目录 `.env.example` 列出全部变量（必填/可选分组、示例值、生成密钥命令），可安全提交；复制为 `.env` 填写真实值后，`ry.sh` / `ry.bat` 会在启动时自动加载（`set -a` 导出给 java 子进程）。`.env` 已在 `.gitignore` 中排除，禁止提交。
- **配套脚本**：`ry.sh` / `ry.bat` 通过 `PROFILE` 环境变量选择 profile，也可由 `.env` 中的 `SPRING_PROFILES_ACTIVE` 注入；前端 `.env.development` / `.env.production` 控制 API 前缀，需与后端环境人工保持一致。
- **脚本变量修正**：`ry.sh` 原 `LOG_PATH` 局部变量已改名 `APP_LOG_FILE`，避免与 logback 读取的 `LOG_PATH` 环境变量同名造成歧义。

### 生产必填环境变量

prod profile 下无默认值，未注入即启动失败：

| 变量 | 说明 |
| --- | --- |
| `TOKEN_SECRET` | 令牌签名密钥，Base64 编码，解码后 ≥ 32 字节 |
| `DB_USERNAME` / `DB_PASSWORD` | 数据库账号密码 |
| `RUOYI_PROFILE` | 上传文件根目录（绝对路径） |
| `CORS_ALLOWED_ORIGINS` | 允许跨域的业务域名白名单，逗号分隔，**禁止通配符** |

生成密钥：

```powershell
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
```

可选：`DB_URL`、`REDIS_HOST/PORT/DATABASE/PASSWORD`、`DB_SLAVE_*`、`DRUID_ALLOW/USERNAME/PASSWORD`、`SERVER_PORT`、`HSTS_ENABLED`（默认 false）、`CSP_MODE`（默认 report-only）、`LOG_PATH`。完整清单与示例值见根目录 `.env.example`。

**使用 `.env` 模板（推荐）**：

```bash
# 1. 复制模板（.env.example 可提交，.env 已被 .gitignore 排除）
cp .env.example .env
# 2. 编辑 .env，填写 TOKEN_SECRET / DB_USERNAME / DB_PASSWORD /
#    RUOYI_PROFILE / CORS_ALLOWED_ORIGINS，并将 SPRING_PROFILES_ACTIVE 改为 prod
# 3. 启动脚本会自动加载 .env 并导出给 java 进程，无需手动 export
./ry.sh start          # Linux/macOS（Windows 用 ry.bat）
```

> 注意：`.env` 中含 `&` 的值（如 `DB_URL`）必须用引号包裹，否则 shell 加载时会被截断。生产也可用容器/CI Secrets 直接注入同名变量，优先级高于 `.env` 文件。

> 编码约定：`ry.bat` 与 `.env` / `.env.example` 均使用 **UTF-8 无 BOM** 保存；`ry.bat` 启动时通过 `chcp 65001` 切换控制台代码页。若用记事本另存，请选择 UTF-8（无 BOM），否则中文菜单或注释可能出现乱码/解析异常。

> 密钥已轮换，存量 Token 全部失效，升级后需重新登录。JWT 未设置 `exp`，会话有效性依赖 Redis TTL。

### 数据权限（DataScope）契约变更 — 二次开发必读

1. `DataScopeAspect` 只产出结构化条件 `List<DataScopeCondition>`，**不再拼接 SQL**；`Mapper XML` 中的 `<sql id="dataScopeFilter">` 以 `#{}` 预编译绑定；
2. `@DataScope(deptAlias, userAlias)` 的别名仅用于配置校验与判断是否含用户表；**新增带数据权限的查询必须同步维护对应 Mapper 的 `dataScopeFilter` 片段**，否则查询退化为不加过滤；
3. 未知 `data_scope` 值按「不匹配任何数据」处理（失败即关闭）。

## 许可证与致谢

本项目基于 [RuoYi-Vue](https://gitee.com/y_project/RuoYi-Vue) v3.9.2 开发，遵循 **MIT** 许可证（见 [LICENSE](LICENSE)，Copyright (c) 2018 RuoYi）。加固改造未修改上游许可证条款，二次分发请保留原作者版权声明。