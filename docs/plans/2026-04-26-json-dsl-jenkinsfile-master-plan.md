# JSON DSL 生成 Jenkinsfile 总计划方案

## 1. 目标

建设一个后端能力，将结构化 JSON DSL 转换为 Jenkins Declarative Pipeline Jenkinsfile，并在生成前完成结构、业务和安全校验。

第一阶段重点不是覆盖 Jenkins 全语法，而是建立稳定、可扩展、可测试的 DSL 契约与渲染链路，使前端或其他调用方可以完成“编辑 DSL、校验 DSL、预览 Jenkinsfile”的闭环。

## 2. 总体范围

### 范围内

- 定义 DSL 1.0 的字段契约、版本边界和错误格式。
- 支持 Declarative Pipeline，不支持 Scripted Pipeline。
- P0 支持常用 pipeline 结构：agent（any/label）、parameters（string/choice/boolean）、environment（普通变量）、stages、post（success/failure/always）。
- P0 支持白名单 step：echo、shell、bat、checkoutCode、mavenBuild。
- P1 扩展 when（branch/environment）、credential environment 和更多工程化 step。
- 提供 DSL 校验接口和 Jenkinsfile 预览接口。
- 在后续阶段支持保存、执行、权限校验、parallel、stage-level agent、版本迁移和 Jenkins 官方语法校验。

### 范围外

- 不做 Jenkinsfile 到 JSON DSL 的反解析。
- 不支持任意 Groovy、任意 script block、复杂表达式和复杂嵌套 parallel/matrix。
- 不在首个可交付版本实现前端拖拽 UI。
- 不在 P0 阶段实现流水线保存和执行。

## 3. 总体架构原则

- DSL 契约、校验、渲染、接口编排分层处理，避免控制器直接承载规则。
- 校验优先于渲染；存在阻断错误时不得生成 Jenkinsfile。
- Renderer 只处理已经通过校验的模型，并通过统一上下文管理缩进、换行和字符串转义。
- step 采用白名单注册机制；新增 step 时不修改主流程，只新增规则和渲染能力。
- 安全策略分层：未知能力直接阻断，高风险输入阻断，最佳实践问题返回 warning。
- 生成结果稳定可快照测试，避免同一 DSL 多次生成出现无意义差异。

## 4. 技术实现基础规则

为避免各阶段实现方式漂移，后续代码实现必须遵守以下基础规则。

### 4.1 模块边界

- API 层只负责请求接收、响应转换和调用编排，不直接写校验规则或渲染规则。
- Parser/Model 层只负责 DSL 输入到内部模型的转换，不做 Jenkinsfile 输出。
- Validator 层只负责发现 error 和 warning，不生成 Jenkinsfile。
- Renderer 层只负责把已校验模型转换成 Jenkinsfile，不再补做业务校验。
- Step 扩展必须同时补齐契约、字段校验、validator 注册、renderer 注册、渲染映射和测试，不允许只加渲染能力。

### 4.2 数据流规则

- 标准链路固定为：请求 DSL、解析模型、校验模型、渲染 Jenkinsfile、返回结果。
- validate 接口只能走到校验阶段，不允许生成 Jenkinsfile。
- preview 接口必须先校验，存在 error 时不得调用渲染。
- run 执行前必须重新走完整校验与渲染链路，不允许直接执行历史 Jenkinsfile。

### 4.3 安全规则

- 所有 step 必须来自白名单注册，不允许透传任意 Groovy。
- shell/bat 属于受控自由命令能力，只能做基础风险控制；高安全场景优先使用模板化 step。
- credentialId、agent label、kubeConfigId 等敏感资源必须在 P2 接入权限校验。
- Jenkins 内置变量、系统保留环境变量和 DSL 保留字段必须集中维护，不能分散在各个 validator 中。

### 4.4 渲染规则

- Jenkinsfile 输出只能通过统一渲染上下文生成。
- 缩进、换行、空行、字符串转义和受控变量引用必须集中处理。
- 禁止在业务代码中散落 Jenkinsfile 片段拼接。
- 同一 DSL 多次渲染必须得到完全一致的输出。

### 4.5 测试规则

- 每个阶段必须有可独立运行的测试，不依赖后续阶段证明当前阶段正确。
- DSL 契约、校验、渲染、API、安全规则分别测试。
- Jenkinsfile 输出必须有快照测试保护。
- 每新增一个 step，必须补充合法输入、非法输入、渲染输出和接口级回归测试。

## 5. 阶段划分

### Phase 0: DSL 契约冻结

明确 DSL 1.0 支持哪些字段、枚举、必填项、错误路径和样例。P0 完整能力集包括：agent（any/label）、parameters（string/choice/boolean）、environment（普通变量）、stages（普通 stage）、post（success/failure/always）、P0 step（echo/shell/bat/checkoutCode/mavenBuild）。`agent none` 需要 stage-level agent 支撑，延后到 P2 或独立增强阶段。该阶段产出后，后端、前端和测试都应基于同一份契约工作。

### Phase 1: 核心模型与校验

完成 JSON DSL 到内部模型的转换与校验规则体系，覆盖结构校验、基础业务校验和基础安全校验。

### Phase 2: Jenkinsfile Renderer P0

完成 P0 范围的 Jenkinsfile 生成能力，覆盖基础 pipeline 结构和核心 step。

### Phase 3: API P0

提供 validate 和 preview 两个后端接口，形成可被前端或调用方使用的最小闭环。

### Phase 4: 扩展能力 P1

扩展 credential environment、when 和更多工程化 step（npmBuild、dockerBuild、dockerPush、archiveArtifacts、junitReport、manualApproval、k8sDeploy），支持更完整的 Java 构建发布场景。

### Phase 5: 集成能力 P2

支持 parallel、保存、执行、权限校验、stage-level agent、版本迁移和 Jenkins 官方语法校验。模板管理不作为 P2 必交付，后续作为 P3 或独立迭代规划。

## 6. 阶段交付物与 Review 重点

| 阶段 | 核心交付产物 | 需要重点 Review 的地方 |
|---|---|---|
| Phase 0 | DSL 1.0 契约文档、字段规则、错误码、合法/非法样例 | P0 范围是否收敛；字段命名是否稳定；错误路径是否便于前端定位 |
| Phase 1 | 解析与校验能力、校验结果模型、结构/业务/安全规则测试 | error 与 warning 边界；多错误聚合；安全阻断规则是否过松或过严 |
| Phase 2 | P0 Jenkinsfile 生成能力、渲染快照、字符串处理规则 | 生成结果是否符合 Declarative Pipeline；字符串转义和变量引用是否安全稳定 |
| Phase 3 | validate/preview API、接口文档、接口级测试 | API 响应是否稳定；preview 是否严格先校验后生成；错误格式是否前端友好 |
| Phase 4 | P1 扩展 step、when、credential environment、完整构建发布样例 | 新 step 的契约和校验是否完整；部署类能力的安全边界是否清楚 |
| Phase 5 | parallel、保存、执行、权限、stage-level agent、版本迁移和 Jenkins 语法校验 | 执行前是否强制重新校验；权限覆盖是否完整；旧版本 DSL 是否可兼容 |

## 7. 总体完成标准

- 合法 JSON DSL 可以生成格式稳定、可读、符合 Declarative Pipeline 结构的 Jenkinsfile。
- 非法 JSON DSL 可以返回字段级错误，错误路径可直接用于前端定位。
- 未注册 step、任意 Groovy 注入和高风险配置不得进入生成流程。
- validate 和 preview 接口行为清晰：validate 只校验，preview 校验通过后才生成。
- 每个阶段都有可独立验收的测试结果，不依赖后续阶段才能证明当前阶段完成。
- 新增 step 的扩展成本可控，不需要修改主渲染流程。

## 8. 总体测试策略

- 契约测试：验证 DSL schema、字段枚举、必填项、错误路径和样例一致性。
- 校验测试：覆盖结构错误、业务错误、安全错误、warning 和多错误聚合。
- 渲染快照测试：固定典型 DSL 对应的 Jenkinsfile 输出，确保格式稳定。
- API 测试：覆盖 validate、preview 的成功、失败、warning 和异常输入。
- 安全测试：覆盖未知 step、危险命令、保留变量覆盖、字符串转义和受控变量引用。
- 回归测试：每新增一个 step，必须补充字段校验、渲染输出和接口级场景。

## 9. 默认假设

- 当前计划基于后端实现，不包含前端拖拽 UI。
- 技术栈尚未在当前目录中体现，因此计划保持技术栈中立；技术栈需在 Phase 0 冻结。
- P0 以“可校验、可预览”为交付目标；保存和执行不阻塞 P0 完成。
- 权限校验需要依赖现有用户、凭据、agent label 和 Jenkins 集成能力，默认进入 P2。
