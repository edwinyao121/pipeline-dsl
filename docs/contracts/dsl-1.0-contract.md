# DSL 1.0 契约说明

本文档冻结 JSON DSL 1.0 的当前输入契约。Phase 4 在 P0 稳定闭环上增加 P1 扩展能力：credential environment、`when`、制品/报告/镜像/人工审批/Kubernetes 部署相关 step。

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
| `pipeline.environment` | array | 否 | `[]` | 普通环境变量或 Jenkins 凭据引用 |
| `pipeline.stages` | array | 是 | 无 | 至少 1 个 stage |
| `pipeline.post` | object | 否 | `{}` | 全局 post 动作 |

## 当前支持范围

| 能力 | 支持值 |
|---|---|
| agent | `any`, `label`, `none` |
| parameters | `string`, `choice`, `boolean` |
| environment | 普通 `key` + `value` 字符串，或 `key` + `credentialId` |
| stage | `normal` 或一层 `parallel`，可选 `when` 和 stage-level agent |
| when | `branch`, `environment` |
| post | `success`, `failure`, `always` |
| steps | `echo`, `shell`, `bat`, `checkoutCode`, `mavenBuild`, `npmBuild`, `dockerBuild`, `dockerPush`, `archiveArtifacts`, `junitReport`, `manualApproval`, `k8sDeploy` |

## 集成能力

Phase 5 支持一层 `parallel`、stage-level agent、保存 DSL、读取后重新预览、执行流水线、敏感资源权限校验、`0.9` 到 `1.0` 自动版本迁移，以及可注入的 Jenkins syntax validation。

## 字段规则

### agent

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `pipeline.agent.type` | enum | 是 | `any`、`label` 或 `none` |
| `pipeline.agent.label` | string | `type=label` 时是 | Jenkins agent label 表达式 |

### parameters

| 类型 | 必填字段 | 可选字段 | 默认值策略 |
|---|---|---|---|
| `string` | `type`, `name` | `defaultValue`, `description` | `defaultValue=""`, `description=""` |
| `choice` | `type`, `name`, `choices` | `description` | `choices` 至少 1 项，`description=""` |
| `boolean` | `type`, `name` | `defaultValue`, `description` | `defaultValue=false`, `description=""` |

### environment

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `key` | string | 是 | 非空，不允许覆盖 Jenkins 保留变量 |
| `value` | string | 与 `credentialId` 二选一 | 普通字符串或受控变量引用 |
| `credentialId` | string | 与 `value` 二选一 | Jenkins 凭据 ID，只渲染为 `credentials('...')` |

`value` 与 `credentialId` 互斥，不能同时出现。

### stages

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `id` | string | 否 | 前端可用的稳定标识，后端 P0 不依赖 |
| `name` | string | 是 | stage 名称，同级不可重复 |
| `type` | enum | 是 | `normal` 或 `parallel` |
| `agent` | object | pipeline agent 为 `none` 时可执行 stage 必填 | stage-level agent |
| `when` | object | 否 | 只支持 branch/environment 条件 |
| `steps` | array | normal stage 必填 | 至少 1 个受支持 step |
| `parallelStages` | array | parallel stage 必填 | 只允许一层普通 stage，名称同级不可重复 |
| `post` | object | 否 | stage 级 post，仍只支持 `success/failure/always` |

### when

| 类型 | 必填字段 | 渲染 |
|---|---|---|
| `branch` | `type`, `pattern` | `when { branch 'main' }` |
| `environment` | `type`, `name`, `value` | `when { environment name: 'DEPLOY_TARGET', value: 'prod' }` |

## Step 字段说明

| Step | 必填字段 | 可选字段 | 说明 |
|---|---|---|---|
| `echo` | `message` | 无 | 输出文本 |
| `shell` | `command` | `outputVariable` | 生成 `sh`；可用 `outputVariable` 捕获 stdout 到 `env.X` |
| `bat` | `command` | 无 | 生成 `bat`，需要安全校验 |
| `checkoutCode` | `repoUrl`, `branch` | `credentialId` | Git checkout 白名单 step |
| `mavenBuild` | `goals` | `jdk`, `maven`, `skipTests` | Maven 构建白名单 step |
| `npmBuild` | `script` | `packageManager`, `install` | npm 构建 step |
| `dockerBuild` | `image`, `context` | `dockerfile`, `tag` | Docker 镜像构建 |
| `dockerPush` | `image` | `tag`, `credentialId` | Docker 镜像推送 |
| `archiveArtifacts` | `artifacts` | `fingerprint`, `allowEmptyArchive` | Jenkins 制品归档 |
| `junitReport` | `testResults` | `allowEmptyResults` | JUnit 测试报告发布 |
| `manualApproval` | `message` | `submitter`, `timeoutMinutes` | Jenkins input 人工审批 |
| `k8sDeploy` | `kubeConfigId`, `namespace`, `manifest`, `deployTarget` | `clusterContext` | Kubernetes 部署，`deployTarget` 只能为 `dev/test/staging/prod` |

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
| `MUTUALLY_EXCLUSIVE_FIELDS` | error | 互斥字段同时出现 |
| `INVALID_NUMBER` | error | 数字超出允许范围 |
| `PROD_DEPLOY_REQUIRES_APPROVAL` | error | 显式生产部署缺少人工审批 |
| `BEST_PRACTICE_WARNING` | warning | 可继续预览但应人工确认 |

## warning 与 error

error 表示 DSL 不能进入渲染或执行链路。包括结构缺失、类型错误、未知 step、权限不足、高风险命令、保留变量覆盖和 Groovy 注入风险。

warning 表示 DSL 结构合法且可继续 preview，但存在最佳实践风险。Phase 4 warning 包括生产语义 stage/namespace、`main/master/release*` 分支以及 `dockerPush` 前未出现 `dockerBuild`。

只有显式 `k8sDeploy.deployTarget=prod` 且前置或同阶段没有 `manualApproval` 时返回 `PROD_DEPLOY_REQUIRES_APPROVAL` error。生产关键词命中只 warning，不做隐式阻断。

## 样例

| 文件 | 说明 |
|---|---|
| `src/main/resources/dsl/samples/minimal-pipeline.json` | 最小可用流水线 |
| `src/main/resources/dsl/samples/java-maven-pipeline.json` | Java Maven 构建流水线 |
| `src/main/resources/dsl/samples/java-release-pipeline.json` | Phase 4 Java 构建发布流水线 |
| `src/main/resources/dsl/samples/invalid-dsl-samples.json` | 非法 DSL 样例集，包含 expected issues |

## Phase 1 校验实现

Phase 1 的解析、模型转换、执行顺序、错误分级和校验规则见 `docs/contracts/phase-1-validation-rules.md`。

## 冻结规则

后续阶段不得在未更新本文档、schema、样例和契约测试的情况下扩大 DSL 范围。新增 step 必须同时补齐字段契约、校验规则、渲染映射和测试。
