# beadio_backend 开发文档 (整理稿)

## 1. 项目概览

一个对非技术人员友好、可分发、稳定健壮、最大程度自动化的**通用网课自动视频观看 Application**。

- 前后端分离, 后端基于 Ktor 构建 RESTful API
- 技术栈: Ktor + Playwright + Koin

---

## 2. 架构分层

```
api (Ktor routes + DTOs)
  ↓
service (业务逻辑, kotlin-logging, 截图记录)
  ↓
infrastructure (SessionHost, Authenticator, Fetchers, Persistent)
  ↓
domain (Plan, Course, Video, SupportedSite, Config)
```

### 设计原则

- DI 设计(Koin), 接口明确, 便于扩展其他网站
- 组件之间通过 `Result<T>` 流转, 配合自定义错误类型
- 统一在 service 层使用 kotlin-logging 记录日志, 错误时辅以 Playwright 截图
- 状态机实践, 确保流程外部可观测(登录步骤、视频进度等)

---

## 3. Domain 模型

### 3.1 SupportedSite

sealed class, 每个 object 对应一个支持的网站(目前: Liru)

- companion object 校验 API 参数中的网站名称是否支持
- 存储网站基本信息(如首页 URL)
- 提供工厂方法: `sessionHostFactory()`, `authenticatorFactory()`
- @Serializable, 可作为 Plan 中的字典键

### 3.2 SessionHost

接口, 管理一个网站的浏览器会话

- 持有独立的 Playwright 实例 + Browser + BrowserContext
- `newPage(url): Page` — 创建新页面并导航
- `isAuthenticated(): Result<Unit>` — 验证当前 session 是否有效
- 实现 `AutoCloseable`, 关闭时释放浏览器资源
- 每个 SessionHost 持有一个 public CoroutineScope(单线程调度器), 保证同一 Playwright 实例只被一个线程操控
- `AbstractSessionHost` 提供模板方法, 子类只需实现 `isAuthenticated()`

### 3.3 Plan / Course / Video

层级结构, 全部使用 Map 按名称索引:

```
Plan
 └─ sites: Map<String, Map<String, Course>>    // key = 网站名称, inner key = 课程名称
     └─ Course
         └─ name: String
         └─ videos: Map<String, Video>          // key = 视频名称
```

#### Video

```kotlin
@Serializable
data class Video(
    val name: String,
    val url: String,
    val finished: Boolean = false,     // 是否完成观看, 由各网站实现写入
    val duration: Int? = null,         // 总时长(秒), 后台调查获得
    val watched: Int? = null           // 已观看时长(秒), 后台调查获得
)
```

- `finished` 的判定标准因网站而异(有的 95% 即算完成), 由各网站的 VideoInvestigator 实现负责写入

#### Course

```kotlin
@Serializable
data class Course(
    val name: String,
    val url: String,
    val videos: Map<String, Video> = emptyMap()
)
```

#### Plan

```kotlin
@Serializable
data class Plan(
    val name: String,
    val sites: Map<String, Map<String, Course>> = emptyMap()
)
```

- 以用户自定义名称保存, JSON 格式持久化
- "仅观看 n 个视频": per course 级别, 用户可选择是否启用. 启用后只将时长最短的 n 个视频纳入计划

### 3.4 Config

```kotlin
@Serializable
data class Config(
    val browserChannel: String,        // "chrome" 或 "edge"
    val lastPlanName: String? = null   // 上次执行的计划名称
)
```

- 通过 JsonPersistent 持久化到 `/data` 目录

---

## 4. Infrastructure 层

### 4.1 Session 管理

**SessionHost 接口 + AbstractSessionHost 抽象类**
- 见 3.2

**Authenticator 接口**
- `authenticate(): Result<String>` — 返回 storage state JSON(即 token)
- 具体实现(如 LiruAuthenticator): 打开非 headless 浏览器 → 导航到登录页 → 等待用户手动登录(最长 5 分钟) → 捕获 context 保存为 token
- 实现 `AutoCloseable`

**BrowserConfig**
- `data class BrowserConfig(headless: Boolean, channel: String)`
- channel 到用户已有的 Chrome 或 Edge

**SessionException**
- sealed class 异常层级, 每种异常携带 LogLevel, 事例(不是最佳实践):
  - `AuthenticationFailedException` (INFO)
  - `LoginCanceledException` (WARN)
  - `LoginTimeoutException` (WARN)
  - `UnknownPlaywrightException` (ERROR)
  - `TokenNotFoundException` (DEBUG)
  - `TokenReadException` (WARN)

### 4.2 数据抓取

三个 fun interface, 各网站各自实现:

**CourseFetcher**
- `fetch(page: Page): Result<List<FetchedCourse>>` — 从页面抓取课程列表

**VideoFetcher**
- `fetch(coursePage: Page): Result<List<Video>>` — 从课程页抓取视频列表

**VideoInvestigator**
- `suspend investigate(videoPage: Page): Result<VideoData>` — 从视频页提取进度数据
- `VideoData(finished: Boolean, duration: Int, watched: Int)`
- 后台以 2s 间隔逐个调查, 避免 DDoS 嫌疑, 调查完一个立即保存

**视频播放**
- Playwright 打开视频页后需要**点击播放按钮**, 各网站各自实现

### 4.3 持久化

**Persistent\<T\> 接口**
- `read(): Result<T>`
- `update(entity: T): Result<Unit>`
- `hasEntity(): Boolean`
- `delete(): Result<Unit>`

**JsonPersistent\<T\>**
- 基于 kotlinx.serialization + 文件系统
- 存储目录: `/data`
- Pretty-printed JSON 输出

---

## 5. Service 层 (业务逻辑)

### 5.1 Session 创建

```
检测是否有已保存的 token
├─ 有 → 用 token 创建 SessionHost → isAuthenticated()
│   ├─ 成功 → session 就绪, 交由管理类管理
│   └─ 失败 → 进入登录流程
└─ 无 → 进入登录流程

登录流程:
Authenticator 弹出非 headless 浏览器 → 用户手动登录 → 获取 token → 保存 token → 创建 SessionHost
```

- SessionState 状态机后续设计实现

### 5.2 创建计划

1. 用户输入计划名称
2. 用户勾选要纳入计划的网站
3. 为选中的网站创建 Session
4. 通过 CourseFetcher 获取所有课程(名称 + URL), 返回给用户
5. 用户勾选需要纳入的课程(可指定 per course 的"仅观看 n 个视频")
6. 通过 VideoFetcher 获取各课程的视频列表
7. 计划初步创建完成, 用户已可开始执行
8. 与此同时: 后台以 2s 间隔调查每个视频的总时长 + 已观看时长 + 是否完成, 调查完一个立即保存

> 视频不一定完全观看完成才算完成, 有些网站 95% 观看进度即算完成, 由各网站实现判定

### 5.3 执行计划

1. 执行前: 尝试恢复登录状态, 过期则触发登录流程
2. 浏览器 headless 运行
3. 打开视频页 → 点击播放按钮(各网站各自实现)
4. 轮询(约 2s):
   - 每次轮询检测人机校验/延长会话提示 → 自动处理(如点击延长会话按钮)
   - 检测视频是否完成 → 标记完成、保存计划数据(JSON)、跳转下一个视频
5. 实时暴露进度: 计划整体进度、当前课程进度、当前视频进度

### 5.4 Resume

- 退出时: 释放资源, 将当前计划名称写入 Config
- 重启时: 读取 Config, 若有上次计划则提供 resume 选项
- 用户也可手动选择其他已保存计划执行

---

## 6. API 层

### 6.1 路由

RESTful 风格, Ktor routing. 已知路由:

**Session:**
- `POST /sessions/{siteName}` — 创建新 session
- `GET /sessions/{siteName}` — 获取 session 状态
- `PUT /sessions/{siteName}` — 重试失败的 session

**Plan:**
- 路由待设计, 需覆盖: 创建计划、获取课程列表、选择课程、执行计划、查询进度、resume 等

### 6.2 DTO 设计

采用 **per-module 密封类** 方案:

- SessionDto 和 PlanDto 各自独立的密封类
- 保持命名和结构模式一致(如统一使用 `message` 字段描述状态)
- PlanDto 需要携带业务数据(课程列表、视频列表、进度等), 与 SessionDto 的纯状态信息有本质区别
- 错误响应统一格式

---

## 7. 并发模型

- 一个计划包含多个网站 → 每个网站独立一个 Playwright 实例, 真正并行
- 同一网站内 → 单线程调度器(Playwright 线程不安全), 视频顺序执行
- 每个 SessionHost 持有 public CoroutineScope, 需并发时传入该 scope

> Playwright 整个框架线程不安全, 即便开多个 browser context/page 也无法避免, 只能通过多 Playwright 实例实现并行

---

## 8. 错误处理

- `CustomException` 抽象基类, 每个异常携带 `logLevel: LogLevel`
- `LogLevel` 枚举: DEBUG, INFO, WARN, ERROR
- `KLogger.log(e: CustomException)` 扩展函数, 根据 logLevel 路由到对应日志级别
- Service 层统一使用 kotlin-logging 记录日志, 错误时辅以 Playwright 截图

---

## 9. 持久化总览

所有持久化文件存储在 `/data` 目录, JSON 格式:

| 数据       | 说明                     |
| -------- | ---------------------- |
| Plan     | 用户创建的计划, 按计划名称保存       |
| Token    | 各网站的登录 token(storage state) |
| Config   | 用户配置(浏览器选择 + 上次计划名称)   |

---

## 10. 对非技术用户的友好措施

1. 弹出式登录, 免手动导入 cookie
2. 浏览器 channel 到用户已有的 Chrome/Edge, 自动监测
3. 未来 GraalVM Native Image 打包, 无需 JVM 环境