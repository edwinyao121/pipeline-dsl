# Phase 1 核心模型与校验方案

## 1. 阶段目标

建立 DSL 解析、内部模型转换和校验能力。该阶段的核心价值是保证只有结构合法、业务规则可接受、安全风险可控的 DSL 才能进入 Jenkinsfile 渲染阶段。

## 2. 需要完成

- 支持读取 DSL 1.0 输入并转换为后端内部模型。
- 建立统一校验结果对象，能够同时返回 errors 和 warnings。
- 完成结构校验：version、pipeline、agent、stages、stage、steps、step type、post 等基础结构。
- 完成 P0 step 字段校验：echo、shell、bat、checkoutCode、mavenBuild。
- 建立 StepValidatorRegistry 校验注册机制，与 StepRendererRegistry 对称，每个 step 的字段校验规则通过注册表管理，新增 step 时只需注册对应校验器，不修改主校验流程。
- 完成基础业务校验：stage 名称重复、parameter 名称重复、environment key 重复、空 steps、空 choices 等。
- 完成基础安全校验：未知 step、危险 shell/bat 片段、保留环境变量名、明显 Groovy 注入风险。
- 定义并集中维护 Jenkins 保留变量列表，至少包括：BUILD_NUMBER、BUILD_ID、BUILD_DISPLAY_NAME、JOB_NAME、JOB_BASE_NAME、BUILD_TAG、EXECUTOR_NUMBER、NODE_NAME、NODE_LABELS、WORKSPACE、JENKINS_HOME、JENKINS_URL、BUILD_URL、JOB_URL。校验时禁止用户 environment 覆盖这些保留变量。
- 明确校验执行顺序：解析失败优先，结构错误优先，业务和安全规则随后聚合。
- 明确阻断规则：存在 error 时不得进入渲染；仅有 warning 时允许 preview 继续。

## 3. 交付产物

### 文档交付物

- 校验规则说明，区分结构校验、业务校验和安全校验。
- 校验执行顺序说明。
- error 与 warning 分级说明。
- 校验错误码和错误消息清单。

### 代码实现交付物

- DSL 解析与模型转换能力。
- 统一校验结果结构。
- 结构校验规则集。
- P0 step 字段校验规则集。
- 基础业务校验规则集。
- 基础安全校验规则集。
- 保留变量、危险命令片段和 step 白名单的集中定义入口。

### 测试交付物

- 解析测试用例。
- 结构校验测试用例。
- P0 step 字段校验测试用例。
- 业务校验测试用例。
- 安全校验测试用例。
- 多错误聚合测试用例和测试报告。

## 4. 阶段依赖

### 输入依赖

- Phase 0 产出的 DSL 1.0 契约文档：字段定义、枚举值、必填项、错误码和字段路径格式。
- Phase 0 产出的项目骨架：技术栈、目录结构和基础依赖。

### 后续阶段影响

- Phase 2 依赖本阶段的校验后模型作为渲染输入，Renderer 信任校验结果不再做结构兜底。
- Phase 3 依赖本阶段的校验结果结构（errors/warnings）用于 API 响应组装。
- Phase 4 扩展 step 时需在本阶段建立的 StepValidatorRegistry 中注册新校验器。

## 5. 重点 Review

- error 与 warning 的分界是否合理，是否会误阻断正常流水线。
- 多错误聚合是否完整，是否会因为第一个错误掩盖后续关键错误。
- 安全规则是否覆盖未知 step、危险命令、保留变量和 Groovy 注入风险。
- 业务规则是否过度绑定当前样例，是否影响后续 step 扩展。
- 校验层是否只负责识别问题，没有混入 Jenkinsfile 生成职责。
- 字段路径和错误码是否与 Phase 0 契约保持一致。

## 6. 完成标准与退出条件

- 合法 P0 DSL 可以通过校验且不产生 error。
- 非法 JSON 或不符合 DSL 结构的输入可以返回明确错误。
- 每个错误都包含可定位字段路径、稳定错误码和可读消息。
- 多个独立错误可以一次性返回，不要求用户逐个修复后才能看到下一个问题。
- 未注册 step 一律阻断。
- 危险 shell/bat 输入按规则阻断或告警，行为稳定。
- 校验层不产生 Jenkinsfile，不与渲染逻辑耦合。
- P0 范围内的所有非法输入都能被校验层识别。
- Renderer 可以信任校验后的模型，不需要重复做结构兜底判断。

## 7. 测试方式

- 解析测试：覆盖空输入、非法 JSON、缺少 version、缺少 pipeline、版本不支持。
- 结构校验测试：覆盖缺 stages、空 stages、stage 缺 name、stage type 非法、normal stage 无 steps。
- step 校验测试：分别覆盖 P0 step 的合法输入和缺少必填字段。
- 业务校验测试：覆盖重复 stage、重复 parameter、重复 environment key、choice 选项为空。
- 安全校验测试：覆盖未知 step、危险命令片段、保留变量名、疑似 Groovy 注入字符串。
- 聚合测试：一个 DSL 中包含多个错误时，确认返回结果包含全部关键错误。
