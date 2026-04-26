# Phase 2 Jenkinsfile Renderer P0 方案

## 1. 阶段目标

完成 P0 范围内的 Jenkins Declarative Pipeline 渲染能力。输入为已经通过校验的 DSL 模型，输出为格式稳定、可读、可测试的 Jenkinsfile。

## 2. 需要完成

- 建立统一渲染上下文，集中处理缩进、换行、输出顺序和字符串转义。
- 渲染 pipeline 主结构，包含 agent、parameters、environment、stages、post。
- 支持 agent any、none 和 label。
- 支持 parameters string、choice、boolean。
- 支持普通 environment 变量。
- 支持普通 stage 和 steps。
- 支持 post success、failure、always。
- 支持 P0 step：echo、shell、bat、checkoutCode、mavenBuild。
- 保证字符串输出不会破坏 Declarative Pipeline 结构。
- 保证同一 DSL 多次渲染结果稳定一致。
- 遵守以下渲染格式规范：
  - 缩进单位：2 个空格，不使用 Tab。
  - 空行策略：pipeline 顶层块（agent、parameters、environment、stages、post）之间插入一个空行；stages 内相邻 stage 之间插入一个空行；其他位置不插入多余空行。
  - 输出编码：UTF-8，行尾使用 LF（\n），文件末尾保留一个换行符。

## 3. 交付产物

### 文档交付物

- Jenkinsfile 渲染边界说明。
- 渲染上下文和统一输出规范。
- 字符串转义和受控变量引用规则说明。
- P0 Jenkinsfile 快照样例说明。

### 代码实现交付物

- P0 Jenkinsfile 渲染能力。
- pipeline 主结构渲染能力。
- agent、parameters、environment、stages、post 渲染能力。
- P0 step 渲染能力：echo、shell、bat、checkoutCode、mavenBuild。
- 统一渲染上下文。
- step 渲染注册机制。

### 测试交付物

- P0 Jenkinsfile 快照测试。
- P0 step 输出测试。
- 字符串转义和变量引用测试。
- 同一 DSL 多次渲染稳定性测试。
- 校验后模型到 Jenkinsfile 的集成测试报告。

## 4. 阶段依赖

### 输入依赖

- Phase 1 产出的校验后 PipelineModel：Renderer 只接受已通过校验的模型，不再做结构兜底。
- Phase 0 产出的字段定义和样例：用于对齐渲染目标和快照测试基准。

### 后续阶段影响

- Phase 3 依赖本阶段的渲染能力，在 preview 接口中调用 Renderer 生成 Jenkinsfile。
- Phase 4 扩展 step 时需在本阶段建立的 StepRendererRegistry 中注册新渲染器。
- 本阶段确立的渲染格式规范（缩进、空行、编码）是所有后续阶段快照测试的基准。

## 5. 重点 Review

- 生成结果是否严格是 Declarative Pipeline，而不是混入 Scripted Pipeline 或任意 Groovy。
- 缩进、空行、输出顺序是否稳定，是否适合快照测试。
- 字符串转义是否覆盖引号、换行、特殊字符和变量引用。
- shell/bat 命令的输出是否只来自受控 DSL 字段，不引入额外拼接风险。
- step 扩展机制是否清楚，新增 step 是否不会修改主渲染流程。
- Renderer 是否依赖校验后的模型，没有重复承担结构校验职责。

## 6. 完成标准与退出条件

- 最小合法 DSL 可以生成完整 Jenkinsfile。
- Java Maven 构建 DSL 可以生成包含参数、环境变量、拉取代码、构建和 post 的 Jenkinsfile。
- 生成结果缩进清晰，空行和输出顺序稳定。
- P0 step 都能生成预期 Jenkinsfile 片段。
- Renderer 不接受未校验模型作为正常输入路径。
- Renderer 不允许输出任意 Groovy 结构，只能输出 DSL 白名单映射结果。
- 新增 step 不需要改动 pipeline 主渲染流程。
- 输出结果人工审查可读性通过。
- Renderer 与校验层边界清晰，没有把业务校验散落到渲染阶段。

## 7. 测试方式

- 快照测试：最小流水线、带参数流水线、带环境变量流水线、带 post 流水线、Java Maven 构建流水线。
- step 输出测试：分别固定 echo、shell、bat、checkoutCode、mavenBuild 的输出格式。
- 字符串测试：覆盖单引号、双引号、换行、特殊字符、受控变量引用。
- 稳定性测试：同一 DSL 连续渲染多次，输出完全一致。
- 集成测试：校验通过后的模型进入渲染，输出不为空且包含 Declarative Pipeline 必要结构。
