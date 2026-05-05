# Plan: 添加 HTTP Request 和 JSON 解析 Step 类型

> ⚠️ **已废弃 (2026-05-05)**：本方案被更通用的 `shell.outputVariable` 取代。
> 见 `docs/plans/2026-05-05-shell-output-variable-plan.md`。
> 废弃原因：仅覆盖 HTTP+JSON 一条窄路径；引入 httpRequest / pipeline-utility-steps 插件依赖；`extractedField` 字段路径有 Groovy 注入风险。

## Context

用户需要在 Jenkinsfile DSL 中实现以下常见场景：
1. **HTTP 请求**：调用外部 API（如 curl 获取版本信息、部署配置等）
2. **JSON 解析**：读取 JSON 文件并提取值

当前系统使用白名单机制，只允许预定义的 step 类型。不支持 `script {}` 块来执行任意 Groovy 代码，因此需要添加专门的 step 类型来安全地支持这些场景。

## 设计方案

### 1. 新增 Step 类型

#### `httpRequest` Step
用于发起 HTTP 请求，替代 `script {}` 中的 `httpRequest` 插件调用。

**DSL 格式**：
```json
{
  "type": "httpRequest",
  "url": "https://api.example.com/version",
  "method": "GET",
  "outputFile": "response.json",
  "responseCodeVariable": "STATUS_CODE",
  "validResponseCodes": "100:599"
}
```

**生成的 Jenkinsfile**：
```groovy
httpRequest url: 'https://api.example.com/version',
    httpMode: 'GET',
    outputFile: 'response.json',
    responseCodeVariable: 'STATUS_CODE',
    validResponseCodes: '100:599'
```

**字段说明**：
| 字段 | 必需 | 类型 | 说明 |
|-----|-----|------|-----|
| url | 是 | string | 请求 URL |
| method | 否 | enum | GET/POST/PUT/DELETE，默认 GET |
| outputFile | 否 | string | 响应体保存到文件 |
| responseCodeVariable | 否 | string | 将 HTTP 状态码存到此变量名 |
| validResponseCodes | 否 | string | 视为成功的状态码范围 |

#### `readJSON` Step
用于解析 JSON 文件，替代 `script {}` 中的 `readJSON` 调用。

**DSL 格式**：
```json
{
  "type": "readJSON",
  "file": "response.json",
  "extractedField": "version",
  "variableName": "APP_VERSION"
}
```

**字段说明**：
| 字段 | 必需 | 类型 | 说明 |
|-----|-----|------|-----|
| file | 是 | string | JSON 文件路径 |
| extractedField | 否 | string | 要提取的字段路径，支持嵌套如 "data.version" 或 "items[0].name" |
| variableName | 否 | string | 存入的环境变量名 |

**渲染逻辑**：
- `extractedField="version"` → `env.APP_VERSION = readResult.version`
- `extractedField="data.version"` → `env.APP_VERSION = readResult.data.version`
- `extractedField="items[0].name"` → `env.APP_VERSION = readResult.items[0].name`
- 如果不提供 `extractedField`，只读取 JSON 文件到 `readJSON file: 'xxx'`

---

### 2. 需修改的文件

| 文件 | 修改内容 |
|-----|---------|
| `src/main/java/com/jerkins/dsl/contract/DslContract.java` | 添加 `httpRequest` 和 `readJSON` 到 `P0_STEP_TYPES`，添加字段定义 |
| `src/main/java/com/jerkins/dsl/render/StepRendererRegistry.java` | 添加两种 step 的渲染逻辑 |
| `src/main/java/com/jerkins/dsl/validation/StepValidatorRegistry.java` | 添加两种 step 的验证逻辑 |
| `src/test/java/com/jerkins/dsl/validation/DslValidationTest.java` | 添加测试用例 |
| `docs/contracts/dsl-1.0-contract.md` | 更新契约文档 |

---

### 3. 安全考虑

- **httpRequest**: 只允许预定义的 HTTP 方法（GET/POST/PUT/DELETE），禁止自定义 header（防止 SSRF）
- **readJSON**: 只允许读取指定文件，不允许读取敏感路径（如 /etc/passwd）
- **变量名限制**: `responseCodeVariable` 和 `variableName` 只允许 `[A-Z_][A-Z0-9_]*` 格式

---

### 4. 验证方案

1. **单元测试**：
   - 测试 httpRequest 各种字段组合的渲染输出
   - 测试 readJSON 渲染输出
   - 测试危险输入被正确拒绝（如非法变量名）

2. **集成测试**：
   - 通过 API preview 接口验证完整 DSL → Jenkinsfile 转换

3. **手动测试**：
   - 使用示例 DSL 验证生成的 Jenkinsfile 语法正确
