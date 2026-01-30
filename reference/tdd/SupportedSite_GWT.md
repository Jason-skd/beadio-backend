# SupportedSite GWT 规格

## Feature: SupportedSite - 支持的网站枚举

### Background
SupportedSite 是 sealed class，每个 object 子类代表一个支持的网站。目前只有 Liru 一个子类。

### 名称解析

**Scenario: 从有效名称解析 SupportedSite**
- Given 一个有效的网站名称 "Liru"
- When 调用 SupportedSite.fromName("Liru")
- Then 返回 SupportedSite.Liru

**Scenario: 名称解析忽略大小写**
- Given 名称 "liru" 或 "LIRU"
- When 调用 SupportedSite.fromName()
- Then 返回 SupportedSite.Liru

**Scenario: 从无效名称解析返回 null**
- Given 一个无效的网站名称 "Unknown"
- When 调用 SupportedSite.fromName("Unknown")
- Then 返回 null

### 工厂方法

**Scenario: sessionHostFactory 返回工厂函数**
- Given SupportedSite.Liru
- When 调用 sessionHostFactory(browserConfig)
- Then 返回类型为 (String) -> SessionHost 的函数
- And 该函数接收 token 参数，返回对应网站的 SessionHost 实现

**Scenario: authenticatorFactory 返回工厂函数**
- Given SupportedSite.Liru
- When 调用 authenticatorFactory(channel)
- Then 返回对应网站的 Authenticator 实现

### 序列化

**Scenario: SupportedSite 序列化为字符串**
- Given SupportedSite.Liru
- When 使用 kotlinx.serialization 序列化
- Then 输出 "Liru"

**Scenario: 从字符串反序列化为 SupportedSite**
- Given JSON 字符串 "Liru"
- When 使用 kotlinx.serialization 反序列化
- Then 得到 SupportedSite.Liru

**Scenario: 反序列化无效字符串抛出异常**
- Given JSON 字符串 "Unknown"
- When 使用 kotlinx.serialization 反序列化
- Then 抛出 SerializationException

### 作为 Map Key

**Scenario: SupportedSite 可作为 Map 的 key 序列化**
- Given Map<SupportedSite, String> = { Liru: "value" }
- When 序列化为 JSON
- Then 输出 {"Liru": "value"}

**Scenario: 从 JSON 反序列化 Map<SupportedSite, T>**
- Given JSON {"Liru": "value"}
- When 反序列化为 Map<SupportedSite, String>
- Then 得到 Map { Liru -> "value" }