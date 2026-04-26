# Phase 5 P2 集成能力方案

## 1. 阶段目标

补齐生产化集成能力，包括 parallel、保存、执行、权限校验、版本迁移、模板管理和 Jenkins 官方语法校验。该阶段面向真实使用闭环，不再只是 DSL 预览。

## 2. 需要完成

- 支持一层 parallel stage，且 parallel 下只允许普通 stage。
- 支持 DSL 保存，保存内容包含 DSL JSON、生成后的 Jenkinsfile、DSL 版本、创建人、更新人和时间信息。
- 支持读取已保存 DSL 后重新校验和预览。
- 支持流水线执行流程：读取 DSL、校验 DSL、生成 Jenkinsfile、提交 Jenkins 执行、返回执行标识。
- 接入权限校验：credentialId、agent label、kubeConfigId 和执行权限。
- 支持 DSL 版本迁移，允许未来 DSL 版本演进时兼容旧数据。
- 支持 Jenkins 官方 Declarative Pipeline 语法校验或等价校验能力。
- 支持模板管理，将常见流水线 DSL 作为可复用模板。

## 3. 交付产物

### 文档交付物

- parallel DSL 契约补充和样例。
- DSL 保存与读取能力说明。
- 流水线执行流程说明。
- 权限校验规则说明。
- DSL 版本迁移策略。
- Jenkins 官方语法校验集成说明。
- 模板管理规则说明。

### 代码实现交付物

- 一层 parallel 校验与渲染能力。
- DSL 保存、读取和重新预览能力。
- 流水线执行编排能力。
- credentialId、agent label、kubeConfigId 和执行权限校验能力。
- DSL 版本迁移能力。
- Jenkins 官方语法校验集成能力。
- 模板管理能力。

### 测试交付物

- parallel 测试。
- 保存、读取和重新预览测试。
- 执行链路端到端测试。
- 权限校验测试。
- 版本迁移测试。
- Jenkins 外部依赖异常测试。
- 模板管理测试。
- P2 端到端测试报告和外部依赖异常测试报告。

## 4. 重点 Review

- parallel 是否限制为一层，是否阻断嵌套 parallel 和非法子 stage。
- 保存时是否同时保留 DSL、生成 Jenkinsfile、版本和审计字段。
- 执行前是否强制重新校验 DSL，而不是直接执行历史 Jenkinsfile。
- credentialId、agent label、kubeConfigId 和执行权限是否全部纳入权限校验。
- Jenkins 官方语法校验失败、超时或不可用时，系统响应是否稳定。
- DSL 版本迁移是否可回滚、可追踪，是否保护旧数据。
- 模板复制和模板更新是否不会意外修改用户已有流水线。

## 5. 完成标准

- parallel 只能按明确规则使用，非法嵌套和非法子 stage 会被阻断。
- 已保存 DSL 可以重新打开、校验、预览，并保持生成结果可追踪。
- 执行前一定重新校验 DSL，不能直接执行旧 Jenkinsfile。
- 无权限使用凭据、agent label、kubeConfig 或执行流水线时必须阻断。
- Jenkins 官方语法校验失败时，接口返回可定位错误或明确的外部校验失败信息。
- DSL 版本迁移有明确兼容策略，不破坏既有保存数据。
- 模板可以被复制为新 DSL，但模板更新不应隐式修改用户已有流水线。

## 6. 测试方式

- parallel 测试：合法一层 parallel、parallel 下嵌套 parallel、parallel 子 stage 名称重复、parallel 子 stage 缺 steps。
- 保存测试：新增保存、更新保存、读取保存、保存后重新预览。
- 执行测试：合法执行、校验失败阻断执行、Jenkins 提交失败、返回 queueId/buildId。
- 权限测试：无凭据权限、无 agent label 权限、无 kubeConfig 权限、无执行权限。
- 版本迁移测试：旧版本 DSL 可迁移，新版本字段不影响旧数据读取。
- 外部校验测试：Jenkins 语法校验成功、失败、超时、服务不可用。
- 模板测试：创建模板、复制模板、模板字段校验、模板版本兼容。

## 7. 阶段退出条件

- 保存、预览、执行形成完整闭环。
- 权限校验覆盖所有敏感资源。
- parallel 和版本迁移规则稳定，并有回归测试保护。
- 外部 Jenkins 校验失败不会导致系统异常或返回不一致响应。
