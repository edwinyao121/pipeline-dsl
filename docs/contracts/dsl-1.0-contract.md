# DSL 1.0 契约说明

本文档冻结 JSON DSL 1.0 的 P0 输入契约。Phase 0 只定义契约、样例和一致性测试，不实现 DSL 解析、业务校验、Jenkinsfile 渲染、保存或执行。

## 技术栈

| 项 | 选择 |
|---|---|
| 语言 | Java 8 |
| 构建工具 | Maven |
| JSON 处理 | Jackson |
| 测试框架 | JUnit 5 |
| 契约资源 | `src/main/resources/dsl/schema/dsl-1.0.schema.json` |
| 样例资源 | `src/main/resources/dsl/samples/` |
| 集中定义入口 | `com.jerkins.dsl.contract.DslContract` |

## 顶层结构

```json
{
  "version": "1.0",
  "pipeline": {
    "name": "java-maven-build",
    "agent": {"type": "any"},
    "parameters": [],
    "environment": [],
    "stages": [],
    "post": {}
  }
}
```

| 字段 | 类型 | 必填 | 默认值 | 说明 |
|---|---|---:|---|---|
| `version` | string | 是 | 无 | 固定为 `1.0` |
| `pipeline` | object | 是 | 无 | 流水线定义 |
| `pipeline.name` | string | 是 | 无 | 流水线显示名，非空 |
| `pipeline.agent` | object | 是 | 无 | 全局 agent |
| `pipeline.parameters` | array | 否 | `[]` | 构建参数 |
| `pipeline.environment` | array | 否 | `[]` | 普通环境变量 |
| `pipeline.stages` | array | 是 | 无 | 至少 1 个 stage |
| `pipeline.post` | object | 否 | `{}` | 全局 post 动作 |

## P0 支持范围

| 能力 | 支持值 |
|---|---|
| agent | `any`, `label` |
| parameters | `string`, `choice`, `boolean` |
| environment | 普通 `key` + `value` 字符串 |
| stage | `normal` |
| post | `success`, `failure`, `always` |
| steps | `echo`, `shell`, `bat`, `checkoutCode`, `mavenBuild` |

## P0 暂不支持范围

| 能力 | 后续归属 | P0 行为 |
|---|---|---|
| `agent none` | P2 或独立增强 | error |
| stage-level agent | P2 或独立增强 | error |
| credential environment | P1 | error |
| `when` | P1 | error |
| `parallel` | P2 | error |
| 保存 DSL | P2 | 不提供接口 |
| 执行流水线 | P2 | 不提供接口 |
| 权限校验 | P2 | 不做凭据或 agent 权限判断 |
| 版本迁移 | P2 | 非 `1.0` 直接 error |

## 字段规则

### agent

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `pipeline.agent.type` | enum | 是 | `any` 或 `label` |
| `pipeline.agent.label` | string | `type=label` 时是 | Jenkins agent label 表达式 |

### parameters

| 类型 | 必填字段 | 可选字段 | 默认值策略 |
|---|---|---|---|
| `string` | `type`, `name` | `defaultValue`, `description` | `defaultValue=""`, `description=""` |
| `choice` | `type`, `name`, `choices` | `description` | `choices` 至少 1 项，`description=""` |
| `boolean` | `type`, `name` | `defaultValue`, `description` | `defaultValue=false`, `description=""` |

### environment

P0 只支持普通变量：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `key` | string | 是 | 非空，不允许覆盖 Jenkins 保留变量 |
| `value` | string | 是 | 普通字符串或受控变量引用 |

凭据变量形态如 `credentialId` 不进入 P0。

### stages

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `id` | string | 否 | 前端可用的稳定标识，后端 P0 不依赖 |
| `name` | string | 是 | stage 名称，同级不可重复 |
| `type` | enum | 是 | P0 固定为 `normal` |
| `steps` | array | 是 | 至少 1 个 P0 step |
| `post` | object | 否 | stage 级 post，仍只支持 `success/failure/always` |

## Step 字段说明

| Step | 必填字段 | 可选字段 | 说明 |
|---|---|---|---|
| `echo` | `message` | 无 | 输出文本 |
| `shell` | `command` | 无 | 生成 `sh`，需要安全校验 |
| `bat` | `command` | 无 | 生成 `bat`，需要安全校验 |
| `checkoutCode` | `repoUrl`, `branch` | `credentialId` | Git checkout 白名单 step |
| `mavenBuild` | `goals` | `jdk`, `maven`, `skipTests` | Maven 构建白名单 step |

## 字符串策略

普通字符串只按 JSON 字符串表达，不允许嵌入任意 Groovy 结构。渲染阶段必须统一转义单引号、换行和反斜杠。

`shell` 和 `bat` 的 `command` 是受控自由命令能力。P0 契约允许普通命令字符串，但 Phase 1 必须阻断高风险片段，包括 `rm -rf /`、`shutdown`、`reboot`、`mkfs`、`dd if=` 和 fork bomb 片段。

受控变量引用只允许完整字符串或字符串片段中出现以下格式：

| 格式 | 示例 | 说明 |
|---|---|---|
| `${params.NAME}` | `${params.BRANCH}` | Jenkins 参数引用 |
| `${env.NAME}` | `${env.APP_NAME}` | Jenkins 环境变量引用 |
| `${BUILD_NUMBER}` | `${BUILD_NUMBER}` | Jenkins 内置变量引用 |

不允许 `${new File(...)}`、`${sh(...)}`、`${evaluate(...)}` 或任何 Groovy 调用表达式。

## 错误格式

校验结果必须同时支持 errors 和 warnings：

```json
{
  "valid": false,
  "errors": [
    {
      "path": "pipeline.stages[0].steps[0].goals",
      "code": "REQUIRED",
      "message": "goals is required.",
      "severity": "error"
    }
  ],
  "warnings": []
}
```

字段路径使用点号和数组下标，根路径从 `version` 或 `pipeline` 开始，例如 `pipeline.parameters[0].name`。路径必须能直接映射到前端表单控件。

## 错误码

| code | severity | 说明 |
|---|---|---|
| `REQUIRED` | error | 必填字段缺失或空白 |
| `INVALID_TYPE` | error | JSON 类型错误 |
| `INVALID_ENUM` | error | 枚举值不在支持范围 |
| `UNSUPPORTED_VERSION` | error | DSL 版本不支持 |
| `UNSUPPORTED_FEATURE` | error | 显式使用 P0 外能力 |
| `UNKNOWN_FIELD` | error | 出现契约未定义字段 |
| `UNKNOWN_STEP` | error | step 不在白名单 |
| `DUPLICATE_NAME` | error | 同级名称重复 |
| `EMPTY_ARRAY` | error | 必须非空的数组为空 |
| `INVALID_VARIABLE_REFERENCE` | error | 变量引用不符合受控格式 |
| `DANGEROUS_COMMAND` | error | 命令包含阻断级风险片段 |
| `RESERVED_ENVIRONMENT_KEY` | error | 覆盖 Jenkins 保留环境变量 |
| `GROOVY_INJECTION_RISK` | error | 疑似任意 Groovy 注入 |
| `BEST_PRACTICE_WARNING` | warning | 可继续预览但应人工确认 |

## warning 与 error

error 表示 DSL 不能进入渲染或执行链路。包括结构缺失、类型错误、未知 step、P0 外能力、高风险命令、保留变量覆盖和 Groovy 注入风险。

warning 表示 DSL 结构合法且可继续 preview，但存在最佳实践风险。P0 只冻结边界，例如 stage 名称含生产环境特征时返回 `BEST_PRACTICE_WARNING`，不直接阻断。

## 样例

| 文件 | 说明 |
|---|---|
| `src/main/resources/dsl/samples/minimal-pipeline.json` | 最小可用流水线 |
| `src/main/resources/dsl/samples/java-maven-pipeline.json` | Java Maven 构建流水线 |
| `src/main/resources/dsl/samples/invalid-dsl-samples.json` | 非法 DSL 样例集，包含 expected issues |

## Phase 1 校验实现

Phase 1 的解析、模型转换、执行顺序、错误分级和校验规则见 `docs/contracts/phase-1-validation-rules.md`。

## 冻结规则

Phase 1 及后续阶段不得在未更新本文档、schema、样例和契约测试的情况下扩大 P0 范围。新增 step 必须同时补齐字段契约、校验规则、渲染映射和测试。
