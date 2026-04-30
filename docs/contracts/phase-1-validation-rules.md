# Phase 1 校验规则说明

本文档说明 DSL 1.0 Phase 1 的解析、模型转换和校验规则。校验层只负责识别问题并返回 `ValidationResult`，不生成 Jenkinsfile。

## 执行顺序

1. 解析 JSON 输入。非法 JSON 或非对象输入直接返回 `INVALID_TYPE` error，不进入模型转换。
2. 执行结构校验。覆盖 `version`、`pipeline`、`agent`、`parameters`、`environment`、`stages`、`stage`、`steps`、`post` 的必填、类型、枚举和非空数组规则。
3. 执行 P0 step 字段校验。通过 `StepValidatorRegistry` 按 step type 分发字段规则。
4. 执行业务校验。聚合同级重复名称、空 choice 选项等问题。
5. 执行安全校验。阻断未知 step、危险 shell/bat 片段、保留环境变量覆盖和 Groovy 注入风险。
6. 聚合 errors 和 warnings。存在 error 时 `valid=false`；仅有 warning 时 `valid=true`，允许 preview 继续。

## 结构校验

| 范围 | 规则 | 错误码 |
|---|---|---|
| `version` | 必填，必须为字符串 `1.0` | `REQUIRED`, `INVALID_TYPE`, `UNSUPPORTED_VERSION` |
| `pipeline` | 必填，必须为对象 | `REQUIRED`, `INVALID_TYPE` |
| `pipeline.name` | 必填，非空字符串 | `REQUIRED`, `INVALID_TYPE` |
| `pipeline.agent` | 必填，必须为对象 | `REQUIRED`, `INVALID_TYPE` |
| `pipeline.agent.type` | 必填，必须为 `any` 或 `label` | `REQUIRED`, `INVALID_ENUM` |
| `pipeline.agent.label` | `type=label` 时必填 | `REQUIRED` |
| `pipeline.stages` | 必填，必须为非空数组 | `REQUIRED`, `INVALID_TYPE`, `EMPTY_ARRAY` |
| `stage.name` | 必填，非空字符串 | `REQUIRED`, `INVALID_TYPE` |
| `stage.type` | 必填，必须为 `normal` | `REQUIRED`, `INVALID_ENUM` |
| `stage.when` | 可选，只允许 `branch` 或 `environment` | `INVALID_TYPE`, `INVALID_ENUM`, `REQUIRED` |
| `stage.steps` | 必填，必须为非空数组 | `REQUIRED`, `INVALID_TYPE`, `EMPTY_ARRAY` |
| `post` | 只允许 `success`、`failure`、`always` | `INVALID_TYPE`, `INVALID_ENUM` |

## Step 字段校验

`StepValidatorRegistry` 是 step 字段校验的集中注册入口。主校验流程只读取 step type 并分发给注册表；新增 step 时注册对应校验器，不修改主校验流程。

| Step | 必填字段 | 安全规则 |
|---|---|---|
| `echo` | `message` | 只允许普通字符串或受控变量引用 |
| `shell` | `command` | 阻断危险命令片段 |
| `bat` | `command` | 阻断危险命令片段 |
| `checkoutCode` | `repoUrl`, `branch` | 只允许普通字符串或受控变量引用 |
| `mavenBuild` | `goals` | 只允许普通字符串或受控变量引用 |
| `npmBuild` | `script` | 只允许普通字符串或受控变量引用 |
| `dockerBuild` | `image`, `context` | 可选 `dockerfile`, `tag` |
| `dockerPush` | `image` | `dockerPush` 前未出现 `dockerBuild` 时 warning |
| `archiveArtifacts` | `artifacts` | `fingerprint`, `allowEmptyArchive` 必须为 boolean |
| `junitReport` | `testResults` | `allowEmptyResults` 必须为 boolean |
| `manualApproval` | `message` | `timeoutMinutes` 必须为正整数 |
| `k8sDeploy` | `kubeConfigId`, `namespace`, `manifest`, `deployTarget` | `deployTarget` 必须为 `dev/test/staging/prod` |

未知 step 一律返回 `UNKNOWN_STEP` error。

## 业务校验

| 范围 | 规则 | 错误码 |
|---|---|---|
| `pipeline.stages[].name` | 同级 stage 名称不可重复 | `DUPLICATE_NAME` |
| `pipeline.parameters[].name` | 参数名称不可重复 | `DUPLICATE_NAME` |
| `pipeline.environment[].key` | 环境变量 key 不可重复 | `DUPLICATE_NAME` |
| `choice.choices` | choice 参数必须至少有一个选项 | `EMPTY_ARRAY` |
| `environment[]` | `value` 与 `credentialId` 只能二选一 | `MUTUALLY_EXCLUSIVE_FIELDS` |
| `k8sDeploy` | 显式 `deployTarget=prod` 必须有前置或同阶段 `manualApproval` | `PROD_DEPLOY_REQUIRES_APPROVAL` |

## 安全校验

集中定义入口位于 `DslContract`：

- `JENKINS_RESERVED_ENVIRONMENT_KEYS`：禁止用户 environment 覆盖 Jenkins 保留变量。
- `DANGEROUS_COMMAND_FRAGMENTS`：阻断 `rm -rf /`、`shutdown`、`reboot`、`mkfs`、`dd if=` 和 fork bomb 片段。
- `P0_STEP_TYPES`：P0 step 白名单。

字符串中的变量引用只允许 `${params.NAME}`、`${env.NAME}` 或 `${BUILD_NUMBER}` 这类受控格式。明显 Groovy 或脚本结构返回 `GROOVY_INJECTION_RISK`。

## 分级

| code | severity | 说明 |
|---|---|---|
| `REQUIRED` | error | 必填字段缺失或空白 |
| `INVALID_TYPE` | error | JSON 类型错误，或 JSON 解析失败 |
| `INVALID_ENUM` | error | 枚举值不在支持范围 |
| `UNSUPPORTED_VERSION` | error | DSL 版本不支持 |
| `UNSUPPORTED_FEATURE` | error | 显式使用 P0 外能力 |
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
| `BEST_PRACTICE_WARNING` | warning | 可继续 preview，但应人工确认 |

Phase 4 warning 边界包括生产环境语义 stage/namespace、`main/master/release*` 分支以及 `dockerPush` 前未出现 `dockerBuild`。
