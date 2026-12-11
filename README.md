<p align="center">
	<img alt="logo" src="https://oscimg.oschina.net/oscnet/up-d3d0a9303e11d522a06cd263f3079027715.png">
</p>
<h1 align="center" style="margin: 30px 0 30px; font-weight: bold;">锤子很忙 · 旧改管理系统（基于 RuoYi v3.9.2 加固版）</h1>
<h4 align="center">基于 Spring Boot 4 + Vue 3 前后端分离的 Java 快速开发框架</h4>
<p align="center">
	<a href="https://gitee.com/y_project/RuoYi-Vue/stargazers"><img src="https://gitee.com/y_project/RuoYi-Vue/badge/star.svg?theme=dark"></a>
	<a href="https://gitee.com/y_project/RuoYi-Vue"><img src="https://img.shields.io/badge/RuoYi-v3.9.2-brightgreen.svg"></a>
	<a href="https://gitee.com/y_project/RuoYi-Vue/blob/master/LICENSE"><img src="https://img.shields.io/github/license/mashape/apistatus.svg"></a>
	<img src="https://img.shields.io/badge/已改造-P0%2BP1%20安全加固-orange.svg">
</p>

> **本仓库已不是纯净的 RuoYi 上游版本。**
>
> 在 v3.9.2 基础上已完成 **P0 安全阻断项（6 项）+ P1 依赖与兼容性治理（6 项）**，共改动 22 个文件，
> 覆盖 JWT 密钥、配置拆分、异常收敛、SQL 硬化、数据权限参数化等方向。
> **部署、启动、二次开发前请先阅读 [0. 改造说明](#0-改造说明)。**

---

## 0. 改造说明

### 0.1 改造清单

| # | 项 | 状态 | 关键变更 |
| --- | --- | --- | --- |
| P0-1 | JWT 签名密钥公开硬编码，Token 可任意伪造 | ✅ | jjwt 0.9.1 → 0.12.6；密钥改为 Base64 解码并强制 ≥ 32 字节，启动时 fail-fast；移除 `javax.xml.bind:jaxb-api` |
| P0-2 | Druid 监控台无鉴权暴露 | ✅ | prod 关闭 `statViewServlet`；dev 限定 `allow: 127.0.0.1` |
| P0-3 | Swagger / OpenAPI 生产环境匿名可访问 | ✅ | prod 关闭 `springdoc.api-docs` 与 `swagger-ui` |
| P0-4 | 全局异常处理器把内部异常原文回吐前端 | ✅ | 系统异常只返回通用提示 + `traceId`，原始异常仅进日志；业务提示类异常（`BaseException` / `UtilException` / `GlobalException`）保留原文案 |
| P0-5 | Druid 允许堆叠查询 + 应用层 SQL 黑名单形同虚设 | ✅ | dev/prod 均关闭 `multi-statement-allow`；删除 `SqlUtil.filterKeyword`，改为结构化校验（`GenController` 只允许 CREATE TABLE） |
| P0-6 | 生产环境启用 debug 日志 | ✅ | prod 独立 `logging.level.com.ruoyi: info` |
| P1-1 | jjwt 0.9.1 依赖 javax.xml.bind，与 jakarta 并存 | ✅ | 随 P0-1 完成，产物中已无 `jaxb-api` |
| P1-2 | Apache POI 4.1.2 已 EOL | ✅ | POI 5.2.5 + `poi-ooxml-lite`；xmlbeans 5.2.0。导出/导入 A/B 对比 24 项断言完全一致 |
| P1-3 | `CachingConfigurerSupport` 已废弃 | ✅ | `RedisConfig` 改为 `implements CachingConfigurer`，启动日志无 deprecation 警告 |
| P1-4 | pagehelper 2.1.1 + MyBatis 4.0.1 运行时未验证 | ✅ | pagehelper 核心包显式锁定 6.1.1；已在隔离 MySQL 上实跑分页验证通过 |
| P1-5 | 数据权限 SQL 字符串拼接 | ✅ | 切面改为产出结构化条件，5 处 `${params.dataScope}` 全部改为 `<foreach>` + `#{}` 预编译绑定（**契约有变更，见 0.5**） |
| P1-6 | `maven-war-plugin` 死配置 | ✅ | 删除（项目 packaging 为 jar，该插件本就从不执行） |

配套完成（配置治理 P2-1）：`application.yml` 拆分为 `application.yml`（公共）/ `application-dev.yml` / `application-prod.yml`，删除 `application-druid.yml`；`logback.xml` 日志目录改为 `LOG_PATH` 环境变量。

> 完整分析、逐条定位与验收清单见项目根目录的《框架优化方案_v1.0.md》。

### 0.2 配置结构变化

| 文件 | 用途 | 关键点 |
| --- | --- | --- |
| `application.yml` | 公共配置 | 端口、MyBatis、Redis、Token 有效期、XSS 过滤等；数据源与敏感项已移出 |
| `application-dev.yml` | 开发环境 | 日志 debug、devtools 热部署开、Swagger 开、Druid 面板开（仅 127.0.0.1）、连接池小规格 |
| `application-prod.yml` | 生产环境 | 日志 info、devtools 关、Swagger 关、Druid 面板关、多语句关、连接池生产规格 |

### 0.3 环境变量（生产必填）

下列变量在 prod profile 下**无默认值**，未注入时应用启动即失败（fail-fast）：

| 变量 | 说明 | 必填 |
| --- | --- | --- |
| `TOKEN_SECRET` | 令牌签名密钥，Base64 编码，解码后须 ≥ 32 字节 | ✅ |
| `DB_USERNAME` | 数据库用户名 | ✅ |
| `DB_PASSWORD` | 数据库密码 | ✅ |
| `RUOYI_PROFILE` | 上传文件根目录（绝对路径） | ✅ |
| `DB_URL` | 数据库连接串 | ⭕ 有默认值 |
| `DB_SLAVE_*` | 从库连接信息（从库默认关闭） | ⭕ |
| `DRUID_ALLOW` / `DRUID_USERNAME` / `DRUID_PASSWORD` | Druid 面板白名单与口令（面板默认关闭） | ⭕ |
| `LOG_PATH` | 日志目录，默认 `/home/ruoyi/logs` | ⭕ |

生成 `TOKEN_SECRET`：

```powershell
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
```

> ⚠️ **密钥已轮换**：改造前的默认密钥是公开常量，升级后所有存量 Token 立即失效，需通知用户重新登录。
>
> ⚠️ **JWT 未设置 `exp`**：会话有效性仍完全依赖 Redis TTL（`token.expireTime`，默认 30 分钟）。若后续要让令牌自带过期时间，需同步改造前端静默续期，否则会出现空闲用户被强制登出。

### 0.4 构建与启动

环境要求：**JDK 17+**（本项目在 JDK 21 上构建验证）、Maven 3.8+、MySQL 8、Redis。

```bash
# 构建
mvn clean package -DskipTests

# 开发环境（默认激活 dev）
java -jar ruoyi-admin/target/ruoyi-admin.jar --spring.profiles.active=dev

# 生产环境
export TOKEN_SECRET="$(openssl rand -base64 32)"
export DB_USERNAME=ruoyi DB_PASSWORD='***' RUOYI_PROFILE=/home/ruoyi/uploadPath
java -jar ruoyi-admin/target/ruoyi-admin.jar --spring.profiles.active=prod
```

Windows 使用 `ry.bat` / `bin/run.bat`，Linux 使用 `ry.sh`；三者均支持通过环境变量 `PROFILE=dev|prod` 切换运行环境。

### 0.5 数据权限（DataScope）契约变更 ⚠️ 开发者必读

改造后数据权限的职责重新划分：

- **切面**（`DataScopeAspect`）只产出结构化条件 `List<DataScopeCondition>`（条件类型 + 条件值），**不再拼接任何 SQL**；
- **SQL** 由各 Mapper XML 中的静态片段 `<sql id="dataScopeFilter">` 渲染，取值一律 `#{}` 预编译绑定；
- **表别名 / 字段名是 Mapper XML 里的字面量**，不再由 `@DataScope` 注解拼进 SQL。

由此带来两条约定：

1. `@DataScope(deptAlias = "d", userAlias = "u")` 中的别名现在**只用于「配置合法性校验」与「判断查询是否包含用户表」**（`userAlias` 为空时，「仅本人」权限降级为不匹配任何数据）。注解中的别名需与 Mapper 里的实际别名保持一致。
2. **新增带数据权限的查询时，必须同时在该 Mapper XML 中维护 `dataScopeFilter` 片段**，否则查询会退化为不加过滤。可参照 `SysUserMapper.xml` / `SysRoleMapper.xml` / `SysDeptMapper.xml`。

另有一处行为收紧：未知的 `data_scope` 值（1–5 之外）现在按「不匹配任何数据」处理（失败即关闭），而上游实现会一条过滤条件都不加。

### 0.6 尚未完成的改造

P2（配置治理与容量、logback 修复、可观测性）与 P3（单元测试、CI/CD、容器化、前端工程化）尚未实施，范围与优先级见《框架优化方案_v1.0.md》。

---

## 平台简介

若依是一套全部开源的快速开发平台，毫无保留给个人及企业免费使用。

* 前端采用 Vue 3、Element Plus、Vite、Pinia。
* 后端采用 Spring Boot 4、Spring Security、Redis & Jwt。
* 权限认证使用 Jwt，支持多终端认证系统。
* 支持加载动态权限菜单，多方式轻松权限控制。
* 高效率开发，使用代码生成器可以一键生成前后端代码。
* 阿里云折扣场：[点我进入](http://aly.ruoyi.vip)，腾讯云秒杀场：[点我进入](http://txy.ruoyi.vip)&nbsp;&nbsp;

本仓库在此基础上完成了上述安全与依赖加固，**使用方式与上游基本一致，差异集中在配置结构与数据权限扩展点**，详见 [0. 改造说明](#0-改造说明)。

## 版本分支

RuoYi-Vue 后端项目提供 Spring Boot 2.x / 3.x / 4.x 多版本分支的并行维护。

| 名称              | 说明                      | 地址                                                    |
| :---------------- | :------------------------ | :------------------------------------------------------ |
| master 默认分支   | Spring Boot 4.x (JDK 17+) | https://gitee.com/y_project/RuoYi-Vue                   |
| springboot3 分支  | Spring Boot 3.x (JDK 17+) | https://gitee.com/y_project/RuoYi-Vue/tree/springboot3  |
| springboot2 分支  | Spring Boot 2.x (JDK 8+)  | https://gitee.com/y_project/RuoYi-Vue/tree/springboot2  |

RuoYi-Vue 前端项目提供 Vue 2.x / 3.x / JavaScript TypeScript 版本均可混用搭配

| 项目名称      | **RuoYi-Vue** | **RuoYi-Vue3** | **RuoYi-Vue3-TypeScript**   |
| :---          | :---          | :---           | :---                        |
| **前端框架**  | Vue 2        | Vue 3          | Vue 3                       |
| **脚本语言**  | JavaScript   | JavaScript     | TypeScript                  |
| **构建工具**  | Vue CLI      | Vite           | Vite                        |
| **UI 组件库** | Element UI   | Element Plus   | Element Plus                |
| **状态管理**  | Vuex         | Pinia          | Pinia                       |
| **路由管理**  | Vue Router 3 | Vue Router 4   | Vue Router 4                |
| **核心特点**  | 1. 技术栈经典稳定<br>2. 社区资料丰富<br>3. 当前维护重心已转移 | 1. 现代前端技术栈<br>2. 开发体验与性能更优<br>3. 官方主推的活跃版本 | 1. 类型加持，减少沟通成本<br>2. 开发时有提示，效率更高<br>3. 多人协作企业级开发项目 |
| **仓库地址**  | [RuoYi-Vue](https://gitee.com/y_project/RuoYi-Vue) | [RuoYi-Vue3](https://gitcode.com/yangzongzhuan/RuoYi-Vue3) | [RuoYi-Vue3-TypeScript](https://gitcode.com/yangzongzhuan/RuoYi-Vue3/tree/typescript) |

> 本仓库的后端基于 **master 分支（Spring Boot 4.x）**，前端 `ruoyi-ui` 为 Vue 3 + Vite + Element Plus + Pinia。

## 内置功能

1.  用户管理：用户是系统操作者，该功能主要完成系统用户配置。
2.  部门管理：配置系统组织机构（公司、部门、小组），树结构展现支持数据权限。
3.  岗位管理：配置系统用户所属担任职务。
4.  菜单管理：配置系统菜单，操作权限，按钮权限标识等。
5.  角色管理：角色菜单权限分配、设置角色按机构进行数据范围权限划分。
6.  字典管理：对系统中经常使用的一些较为固定的数据进行维护。
7.  参数管理：对系统动态配置常用参数。
8.  通知公告：系统通知公告信息发布维护。
9.  操作日志：系统正常操作日志记录和查询；系统异常信息日志记录和查询。
10. 登录日志：系统登录日志记录查询包含登录异常。
11. 在线用户：当前系统中活跃用户状态监控。
12. 定时任务：在线（添加、修改、删除)任务调度包含执行结果日志。
13. 代码生成：前后端代码的生成（java、html、xml、sql）支持CRUD下载 。
14. 系统接口：根据业务代码自动生成相关的api接口文档。
15. 服务监控：监视当前系统CPU、内存、磁盘、堆栈等相关信息。
16. 缓存监控：对系统的缓存信息查询，命令统计等。
17. 在线构建器：拖动表单元素生成相应的HTML代码。
18. 连接池监视：监视当前系统数据库连接池状态，可进行分析SQL找出系统性能瓶颈。

## 在线体验

- admin/admin123  
- 陆陆续续收到一些打赏，为了更好的体验已用于演示服务器升级。谢谢各位小伙伴。

演示地址：http://vue.ruoyi.vip  
文档地址：http://doc.ruoyi.vip

## 演示图

<table>
    <tr>
        <td><img src="https://oscimg.oschina.net/oscnet/cd1f90be5f2684f4560c9519c0f2a232ee8.jpg"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/1cbcf0e6f257c7d3a063c0e3f2ff989e4b3.jpg"/></td>
    </tr>
    <tr>
        <td><img src="https://oscimg.oschina.net/oscnet/up-8074972883b5ba0622e13246738ebba237a.png"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/up-9f88719cdfca9af2e58b352a20e23d43b12.png"/></td>
    </tr>
    <tr>
        <td><img src="https://oscimg.oschina.net/oscnet/up-39bf2584ec3a529b0d5a3b70d15c9b37646.png"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/up-936ec82d1f4872e1bc980927654b6007307.png"/></td>
    </tr>
	<tr>
        <td><img src="https://oscimg.oschina.net/oscnet/up-b2d62ceb95d2dd9b3fbe157bb70d26001e9.png"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/up-d67451d308b7a79ad6819723396f7c3d77a.png"/></td>
    </tr>	 
    <tr>
        <td><img src="https://oscimg.oschina.net/oscnet/5e8c387724954459291aafd5eb52b456f53.jpg"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/644e78da53c2e92a95dfda4f76e6d117c4b.jpg"/></td>
    </tr>
	<tr>
        <td><img src="https://oscimg.oschina.net/oscnet/up-8370a0d02977eebf6dbf854c8450293c937.png"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/up-49003ed83f60f633e7153609a53a2b644f7.png"/></td>
    </tr>
	<tr>
        <td><img src="https://oscimg.oschina.net/oscnet/up-d4fe726319ece268d4746602c39cffc0621.png"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/up-c195234bbcd30be6927f037a6755e6ab69c.png"/></td>
    </tr>
    <tr>
        <td><img src="https://oscimg.oschina.net/oscnet/b6115bc8c31de52951982e509930b20684a.jpg"/></td>
        <td><img src="https://oscimg.oschina.net/oscnet/up-5e4daac0bb59612c5038448acbcef235e3a.png"/></td>
    </tr>
</table>


## 若依前后端分离交流群

QQ群： [![加入QQ群](https://img.shields.io/badge/已满-937441-blue.svg)](https://jq.qq.com/?_wv=1027&k=5bVB1og) [![加入QQ群](https://img.shields.io/badge/已满-887144332-blue.svg)](https://jq.qq.com/?_wv=1027&k=5eiA4DH) [![加入QQ群](https://img.shields.io/badge/已满-180251782-blue.svg)](https://jq.qq.com/?_wv=1027&k=5AxMKlC) [![加入QQ群](https://img.shields.io/badge/已满-104180207-blue.svg)](https://jq.qq.com/?_wv=1027&k=51G72yr) [![加入QQ群](https://img.shields.io/badge/已满-186866453-blue.svg)](https://jq.qq.com/?_wv=1027&k=VvjN2nvu) [![加入QQ群](https://img.shields.io/badge/已满-201396349-blue.svg)](https://jq.qq.com/?_wv=1027&k=5vYAqA05) [![加入QQ群](https://img.shields.io/badge/已满-101456076-blue.svg)](https://jq.qq.com/?_wv=1027&k=kOIINEb5) [![加入QQ群](https://img.shields.io/badge/已满-101539465-blue.svg)](https://jq.qq.com/?_wv=1027&k=UKtX5jhs) [![加入QQ群](https://img.shields.io/badge/已满-264312783-blue.svg)](https://jq.qq.com/?_wv=1027&k=EI9an8lJ) [![加入QQ群](https://img.shields.io/badge/已满-167385320-blue.svg)](https://jq.qq.com/?_wv=1027&k=SWCtLnMz) [![加入QQ群](https://img.shields.io/badge/已满-104748341-blue.svg)](https://jq.qq.com/?_wv=1027&k=96Dkdq0k) [![加入QQ群](https://img.shields.io/badge/已满-160110482-blue.svg)](https://jq.qq.com/?_wv=1027&k=0fsNiYZt) [![加入QQ群](https://img.shields.io/badge/已满-170801498-blue.svg)](https://jq.qq.com/?_wv=1027&k=7xw4xUG1) [![加入QQ群](https://img.shields.io/badge/已满-108482800-blue.svg)](https://jq.qq.com/?_wv=1027&k=eCx8eyoJ) [![加入QQ群](https://img.shields.io/badge/已满-101046199-blue.svg)](https://jq.qq.com/?_wv=1027&k=SpyH2875) [![加入QQ群](https://img.shields.io/badge/已满-136919097-blue.svg)](https://jq.qq.com/?_wv=1027&k=tKEt51dz) [![加入QQ群](https://img.shields.io/badge/已满-143961921-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=0vBbSb0ztbBgVtn3kJS-Q4HUNYwip89G&authKey=8irq5PhutrZmWIvsUsklBxhj57l%2F1nOZqjzigkXZVoZE451GG4JHPOqW7AW6cf0T&noverify=0&group_code=143961921) [![加入QQ群](https://img.shields.io/badge/已满-174951577-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=ZFAPAbp09S2ltvwrJzp7wGlbopsc0rwi&authKey=HB2cxpxP2yspk%2Bo3WKTBfktRCccVkU26cgi5B16u0KcAYrVu7sBaE7XSEqmMdFQp&noverify=0&group_code=174951577) [![加入QQ群](https://img.shields.io/badge/已满-161281055-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=Fn2aF5IHpwsy8j6VlalNJK6qbwFLFHat&authKey=uyIT%2B97x2AXj3odyXpsSpVaPMC%2Bidw0LxG5MAtEqlrcBcWJUA%2FeS43rsF1Tg7IRJ&noverify=0&group_code=161281055) [![加入QQ群](https://img.shields.io/badge/已满-138988063-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=XIzkm_mV2xTsUtFxo63bmicYoDBA6Ifm&authKey=dDW%2F4qsmw3x9govoZY9w%2FoWAoC4wbHqGal%2BbqLzoS6VBarU8EBptIgPKN%2FviyC8j&noverify=0&group_code=138988063) [![加入QQ群](https://img.shields.io/badge/已满-151450850-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=DkugnCg68PevlycJSKSwjhFqfIgrWWwR&authKey=pR1Pa5lPIeGF%2FFtIk6d%2FGB5qFi0EdvyErtpQXULzo03zbhopBHLWcuqdpwY241R%2F&noverify=0&group_code=151450850) [![加入QQ群](https://img.shields.io/badge/已满-224622315-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=F58bgRa-Dp-rsQJThiJqIYv8t4-lWfXh&authKey=UmUs4CVG5OPA1whvsa4uSespOvyd8%2FAr9olEGaWAfdLmfKQk%2FVBp2YU3u2xXXt76&noverify=0&group_code=224622315) [![加入QQ群](https://img.shields.io/badge/已满-287842588-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=Nxb2EQ5qozWa218Wbs7zgBnjLSNk_tVT&authKey=obBKXj6SBKgrFTJZx0AqQnIYbNOvBB2kmgwWvGhzxR67RoRr84%2Bus5OadzMcdJl5&noverify=0&group_code=287842588) [![加入QQ群](https://img.shields.io/badge/已满-187944233-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=numtK1M_I4eVd2Gvg8qtbuL8JgX42qNh&authKey=giV9XWMaFZTY%2FqPlmWbkB9g3fi0Ev5CwEtT9Tgei0oUlFFCQLDp4ozWRiVIzubIm&noverify=0&group_code=187944233) [![加入QQ群](https://img.shields.io/badge/已满-228578329-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=G6r5KGCaa3pqdbUSXNIgYloyb8e0_L0D&authKey=4w8tF1eGW7%2FedWn%2FHAypQksdrML%2BDHolQSx7094Agm7Luakj9EbfPnSTxSi2T1LQ&noverify=0&group_code=228578329) [![加入QQ群](https://img.shields.io/badge/已满-191164766-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=GsOo-OLz53J8y_9TPoO6XXSGNRTgbFxA&authKey=R7Uy%2Feq%2BZsoKNqHvRKhiXpypW7DAogoWapOawUGHokJSBIBIre2%2FoiAZeZBSLuBc&noverify=0&group_code=191164766) [![加入QQ群](https://img.shields.io/badge/已满-174569686-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=PmYavuzsOthVqfdAPbo4uAeIbu7Ttjgc&authKey=p52l8%2FXa4PS1JcEmS3VccKSwOPJUZ1ZfQ69MEKzbrooNUljRtlKjvsXf04bxNp3G&noverify=0&group_code=174569686) [![加入QQ群](https://img.shields.io/badge/127358632-blue.svg)](http://qm.qq.com/cgi-bin/qm/qr?_wv=1027&k=M9y5NjAl44lAL_Vh2crmEehZU_PMU6KS&authKey=ZSDz8hEREWSaPuxQV3gEwqGIaGjfRNnkB4rJjf0IvXhrSUGSGwQFmBA%2Boe8HFxyl&noverify=0&group_code=127358632) 点击按钮入群。

## 许可证与致谢

本项目基于 [RuoYi-Vue](https://gitee.com/y_project/RuoYi-Vue) v3.9.2 开发，遵循 **MIT** 许可证（见 [LICENSE](LICENSE)，Copyright (c) 2018 RuoYi）。

本仓库的加固改造仅改变实现方式与运行约定，未修改上游许可证条款；对上游代码的二次分发请一并保留原作者版权声明。
