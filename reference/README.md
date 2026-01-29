# Reference 代码理解

`reference/` 中提供了一些以前的代码, **都是不太好的实践**. 接口可以参考, 代码实践建议思考最佳实践. 有些代码和 DevDoc 的逻辑可能对不上, 以 DevDoc 逻辑为准.

以下是对每个 reference 文件的理解:

## infrastructure/session/ — 浏览器会话管理

- **`SessionHost.kt`**: 核心接口, 管理一个网站的浏览器会话. 提供 `newPage(url): Page` 创建并导航页面, `isAuthenticated(): Result<Unit>` 验证 session 有效性. 实现 `AutoCloseable`. 新实现中每个 SessionHost 应持有独立的 Playwright 实例和 public CoroutineScope(单线程调度器), 保证 Playwright 线程安全.

- **`impl/AbstractSessionHost.kt`**: 模板方法模式. 构造时接收 Playwright 实例、token(storage state JSON)、BrowserConfig, 内部创建 Browser + BrowserContext. `newPage` 创建页面并导航, `close` 释放浏览器. 子类只需实现 `isAuthenticated()`. 注意: reference 中未包含 CoroutineScope 和 Playwright 实例管理, 新实现需补充.

- **`impl/LiruSessionHost.kt`**: Liru 网站的 SessionHost 实现. `isAuthenticated()` 通过导航到首页并等待"我的课程"菜单项出现(5s 超时)来判断登录状态. TimeoutError 映射为 `AuthenticationFailedException`, 其他异常映射为 `UnknownPlaywrightException`.

- **`Authenticator.kt`**: 认证器接口, `authenticate(): Result<String>` 返回 storage state JSON 作为 token. 实现 `AutoCloseable`.

- **`impl/LiruAuthenticator.kt`**: Liru 网站的认证器. 启动非 headless 浏览器, 导航到登录页, 等待用户手动登录(最长 5 分钟 / 300s). 通过检测"我的课程"菜单项出现来判断登录成功, 然后调用 `context.storageState()` 获取 token. 异常映射: TimeoutError → `LoginTimeoutException`, TargetClosedError → `LoginCanceledException`.

- **`BrowserConfig.kt`**: 浏览器配置数据类, `headless: Boolean` + `channel: String`(chrome/edge). 传入 Playwright 的 LaunchOptions.

- **`SessionException.kt`**: Session 相关异常的 sealed class 层级, 继承 `CustomException`. 每个异常携带 `logLevel`, 包括: `AuthenticationFailedException`(INFO), `LoginCanceledException`(WARN), `LoginTimeoutException`(WARN), `UnknownPlaywrightException`(ERROR), `TokenNotFoundException`(DEBUG), `TokenReadException`(WARN).

## infrastructure/courseFetcher/ — 课程抓取

- **`CourseFetcher.kt`**: fun interface, `fetch(page: Page): Result<List<FetchedCourse>>`. 从网站页面抓取课程列表.

- **`FetchedCourse.kt`**: 抓取结果数据类, `name: String` + `url: String`. 注意这是 infrastructure 层的中间数据类, 不是 domain 的 Course.

- **`impl/LiruCourseFetcher.kt`**: Liru 实现. 通过点击"我的课程"菜单项展开下拉菜单, 然后用 CSS 选择器 `a[href*='courses/view.php?id=']` 定位课程链接, 提取 title 和 href. 注意: reference 中有 bug — 循环内创建了 FetchedCourse 但未添加到 courses 列表.

## infrastructure/videoFetcher/ — 视频列表抓取

- **`VideoFetcher.kt`**: fun interface, `fetch(coursePage: Page): Result<List<Video>>`. 从课程页面抓取视频列表.

- **`impl/LiruVideoFetcher.kt`**: Liru 实现. 打开课程索引侧边栏(检测关闭/打开按钮状态), 等待树形目录项加载, 然后用 CSS 选择器 `a.courseindex-link` 获取所有链接, 过滤出 `.mp4` 后缀的条目, 提取名称和 URL 构造 Video 对象.

## infrastructure/videoInvestigator/ — 视频进度调查

- **`VideoInvestigator.kt`**: fun interface, `suspend investigate(videoPage: Page): Result<VideoData>`. 从视频页面提取进度数据. 注意是 suspend 函数, 因为后台调查需要协程支持.

- **`VideoData.kt`**: 调查结果数据类, `finished: Boolean` + `duration: Int`(总时长秒) + `watched: Int`(已观看秒).

- **`impl/LiruVideoInvestigator.kt`**: Liru 实现. 从视频页提取三项数据: 完成状态(`.tips-completion` 元素是否含"已完成"), 总时长(`.vjs-duration-display` 元素, 等待非 "00:00" 后通过 `deformatDuration` 转换), 已观看时长(`.num-gksc span` 元素, 直接 `toInt()`). 组装为 VideoData 返回.

## infrastructure/persistence/ — 持久化

- **`Persistent.kt`**: 泛型持久化接口, 提供 `read(): Result<T>`, `update(entity: T): Result<Unit>`, `hasEntity(): Boolean`, `delete(): Result<Unit>`.

- **`impl/JsonPersistent.kt`**: 基于 kotlinx.serialization 的 JSON 文件持久化实现. 接收 `KSerializer<T>` 和 `Path`. 使用 `prettyPrint = true` 格式化输出. `update` 时自动创建父目录. 存储目录为 `/data`.

## util/logger/ — 日志与异常体系

- **`CustomException.kt`**: 自定义异常抽象基类, 继承 RuntimeException. 每个异常必须声明 `logLevel: LogLevel`, 用于路由到对应日志级别.

- **`LogLevel.kt`**: 日志级别枚举, DEBUG / INFO / WARN / ERROR.

- **`log.kt`**: `KLogger.log(e: CustomException)` 扩展函数. 根据异常的 logLevel 调用对应的 kotlin-logging 方法. ERROR 级别额外传入异常对象以打印堆栈.

## util/deformatDuration/ — 时间格式转换

- **`DeformatDuration.kt`**: 工具函数 `deformatDuration(formattedDuration: String): Int`. 将 "HH:MM:SS" / "MM:SS" / "SS" 格式的时间字符串转换为秒数.