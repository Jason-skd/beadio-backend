# SessionsManager GWT 规格

## 概述

SessionsManager 维护 `Map<SupportedSite, SessionStateMachine>`，提供创建、状态查询、retry、获取 SessionHost、关闭等操作。

## 行为规格

### 1. 创建 SessionStateMachine

**GWT 1.1 - 成功创建新 machine**
```
Given: Map 中不存在指定 site 的 machine
When: 调用 create(site)
Then:
  - 通过 factory 创建新的 SessionStateMachine
  - 调用 machine.start()
  - 将 machine 存入 Map
  - 返回 Result.success(Unit)
```

**GWT 1.2 - site 已存在时创建失败**
```
Given: Map 中已存在指定 site 的 machine
When: 调用 create(site)
Then: 返回 Result.failure(SessionAlreadyExistsException)
```

### 2. 获取状态

**GWT 2.1 - 获取存在的 machine 状态**
```
Given: Map 中存在指定 site 的 machine
When: 调用 getState(site)
Then: 返回 Result.success(machine.state.value)
```

**GWT 2.2 - 获取不存在的 machine 状态**
```
Given: Map 中不存在指定 site 的 machine
When: 调用 getState(site)
Then: 返回 Result.failure(SessionNotFoundException)
```

### 3. Retry

**GWT 3.1 - 成功 retry 已存在的 machine**
```
Given: Map 中存在指定 site 的 machine（任意状态）
When: 调用 retry(site)
Then:
  - 调用旧 machine.close()
  - 从 Map 中移除旧条目
  - 通过 factory 创建新的 SessionStateMachine
  - 调用新 machine.start()
  - 将新 machine 存入 Map
  - 返回 Result.success(Unit)
```

**GWT 3.2 - retry 不存在的 machine**
```
Given: Map 中不存在指定 site 的 machine
When: 调用 retry(site)
Then: 返回 Result.failure(SessionNotFoundException)
```

### 4. 获取 SessionHost

**GWT 4.1 - 从 Ready 状态获取 SessionHost**
```
Given: Map 中存在指定 site 的 machine，且状态为 Ready
When: 调用 getSessionHost(site)
Then: 返回 Result.success(sessionHost)
```

**GWT 4.2 - 从非 Ready 状态获取 SessionHost**
```
Given: Map 中存在指定 site 的 machine，但状态不是 Ready
When: 调用 getSessionHost(site)
Then: 返回 Result.failure(SessionNotReadyException)
```

**GWT 4.3 - 获取不存在的 machine 的 SessionHost**
```
Given: Map 中不存在指定 site 的 machine
When: 调用 getSessionHost(site)
Then: 返回 Result.failure(SessionNotFoundException)
```

### 5. Close

**GWT 5.1 - 关闭所有 machines**
```
Given: Map 中存在一个或多个 machines
When: 调用 close()
Then:
  - 对每个 machine 调用 close()
  - 清空 Map
```

**GWT 5.2 - 关闭空 Map**
```
Given: Map 为空
When: 调用 close()
Then: 正常完成，无异常
```

### 6. 并发安全

**GWT 6.1 - 并发创建不同 site**
```
Given: Map 为空
When: 并发调用 create(siteA) 和 create(siteB)
Then: 两个 machine 都成功创建并存入 Map
```

**GWT 6.2 - 并发创建相同 site**
```
Given: Map 为空
When: 并发调用两次 create(siteA)
Then: 只有一个成功，另一个返回 SessionAlreadyExistsException
```

## 异常类型

新增异常（放入 `SessionException` sealed class）：
- `SessionAlreadyExistsException` - site 已存在
- `SessionNotFoundException` - site 不存在
- `SessionNotReadyException` - machine 存在但非 Ready 状态