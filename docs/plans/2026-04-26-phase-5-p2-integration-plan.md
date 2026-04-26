# Phase 5 P2 集成能力方案

## 1. 阶段目标

补齐生产化集成能力，包括 parallel、保存、执行、权限校验、stage-level agent、版本迁移和 Jenkins 官方语法校验。该阶段面向真实使用闭环，不再只是 DSL 预览。模板管理不作为本阶段必交付，后续作为 P3 或独立迭代规划。

## 2. 需要完成

- 支持一层 parallel stage，且 parallel 下只允许普通 stage。
- 支持 stage-level agent，并在使用 pipeline agent none 时要求可执行 stage 明确配置 agent。
- 支持 DSL 保存，保存内容包含 DSL JSON、生成后的 Jenkinsfile、DSL 版本、创建人、更新人和时间信息。
- 支持读取已保存 DSL 后重新校验和预览。
- 支持流水线执行流程：读取 DSL、校验 DSL、生成 Jenkinsfile、提交 Jenkins 执行、返回执行标识。
- 接入权限校验：credentialId、agent label、kubeConfigId 和执行权限。
- 支持 DSL 版本迁移：
  - 触发方式：读取已保存 DSL 时自动检测版本，版本低于当前支持版本时触发迁移。
  - 兼容范围：向后兼容一个大版本（如 1.x → 2.x），超出范围的旧版本要求用户手动重建。
  - 迁移产物：生成新版本 DSL JSON，保留原始 DSL 作为备份。
  - 迁移失败处理：返回明确错误信息，不破坏原始数据。
- 支持 Jenkins 官方 Declarative Pipeline 语法校验或等价校验能力。
- Jenkins REST API 异常处理策略：
  - 连接超时：默认 10 秒，超时后返回明确错误，不阻塞后续请求。
  - 认证失败：返回 Jenkins 认证错误，提示用户检查凭据配置。
  - Jenkins 不可用：返回服务不可用错误，建议用户稍后重试。
  - preview 场景语法校验超时：默认 30 秒，超时后返回 warning，并允许返回本地生成的 Jenkinsfile。
  - save 场景语法校验超时或失败：允许保存 DSL，但保存记录必须标记「未完成外部语法校验」或「外部语法校验失败」。
  - run 场景语法校验失败、超时或 Jenkins 不可用：必须 fail-closed，不提交执行。
  - 所有 Jenkins 外部调用异常不得导致系统 500，必须转为业务级错误响应。
- 模板管理依赖保存和权限能力，后续作为 P3 或独立迭代单独规划。

## 3. 交付产物

### 文档交付物

- parallel DSL 契约补充和样例。
- stage-level agent 契约补充和样例。
- DSL 保存与读取能力说明。
- 流水线执行流程说明。
- 权限校验规则说明。
- DSL 版本迁移策略。
- Jenkins 官方语法校验集成说明。

### 代码实现交付物

- 一层 parallel 校验与渲染能力。
- stage-level agent 校验与渲染能力。
- DSL 保存、读取和重新预览能力。
- 流水线执行编排能力。
- credentialId、agent label、kubeConfigId 和执行权限校验能力。
- DSL 版本迁移能力。
- Jenkins 官方语法校验集成能力。

### 测试交付物

- parallel 测试。
- stage-level agent 测试。
- 保存、读取和重新预览测试。
- 执行链路端到端测试。
- 权限校验测试。
- 版本迁移测试。
- Jenkins 外部依赖异常测试。
- P2 端到端测试报告和外部依赖异常测试报告。

## 4. 阶段依赖

### 输入依赖

- Phase 3 产出的 API 框架：在此基础上新增 save 和 run 接口。
- Phase 4 产出的扩展 step 和 when：parallel 内的 stage 需要兼容所有已注册 step 和 when 规则。
- Phase 1 产出的校验能力：权限校验作为新增校验层叠加在现有校验链路上。
- Phase 2 产出的渲染能力：parallel 渲染在现有 Renderer 框架上扩展。

### 后续阶段影响

- 本阶段是当前规划的最后阶段，无直接后续依赖。
- 版本迁移策略为未来 DSL 版本演进预留了兼容机制。
- 模板管理依赖本阶段的保存和权限能力，但不纳入本阶段退出条件。

## 5. 重点 Review

- parallel 是否限制为一层，是否阻断嵌套 parallel 和非法子 stage。
- pipeline agent none 与 stage-level agent 的校验组合是否能避免生成不可执行 Jenkinsfile。
- 保存时是否同时保留 DSL、生成 Jenkinsfile、版本和审计字段。
- 执行前是否强制重新校验 DSL，而不是直接执行历史 Jenkinsfile。
- credentialId、agent label、kubeConfigId 和执行权限是否全部纳入权限校验。
- Jenkins 官方语法校验失败、超时或不可用时，preview/save/run 是否按各自策略稳定响应。
- DSL 版本迁移是否可回滚、可追踪，是否保护旧数据。

## 6. 完成标准与退出条件

- parallel 只能按明确规则使用，非法嵌套和非法子 stage 会被阻断。
- 使用 pipeline agent none 时，可执行 stage 必须有 stage-level agent，否则校验阻断。
- 已保存 DSL 可以重新打开、校验、预览，并保持生成结果可追踪。
- 执行前一定重新校验 DSL，不能直接执行旧 Jenkinsfile。
- 无权限使用凭据、agent label、kubeConfig 或执行流水线时必须阻断。
- Jenkins 官方语法校验失败时，接口返回可定位错误或明确的外部校验失败信息。
- run 场景下 Jenkins 语法校验失败、超时或不可用时不得提交执行。
- DSL 版本迁移有明确兼容策略，不破坏既有保存数据。
- 保存、预览、执行形成完整闭环。
- 权限校验覆盖所有敏感资源。
- parallel 和版本迁移规则稳定，并有回归测试保护。
- 外部 Jenkins 校验失败不会导致系统异常或返回不一致响应。

## 7. 测试方式

- parallel 测试：合法一层 parallel、parallel 下嵌套 parallel、parallel 子 stage 名称重复、parallel 子 stage 缺 steps。
- stage-level agent 测试：pipeline agent none 下 stage 有 agent、stage 缺 agent、pipeline agent label 下 stage 继承 agent。
- 保存测试：新增保存、更新保存、读取保存、保存后重新预览。
- 执行测试：合法执行、校验失败阻断执行、Jenkins 提交失败、返回 queueId/buildId。
- 权限测试：无凭据权限、无 agent label 权限、无 kubeConfig 权限、无执行权限。
- 版本迁移测试：旧版本 DSL 可迁移，新版本字段不影响旧数据读取。
- 外部校验测试：Jenkins 语法校验成功、失败、超时、服务不可用，并分别覆盖 preview、save、run 策略。
