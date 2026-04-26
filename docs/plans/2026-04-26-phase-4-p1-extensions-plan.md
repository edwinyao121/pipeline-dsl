# Phase 4 P1 扩展能力方案

## 1. 阶段目标

在 P0 稳定闭环基础上扩展常用工程化能力，使 DSL 能覆盖更完整的构建、制品、测试报告、人工审批和 Kubernetes 部署场景。

## 2. 需要完成

- 支持 credential environment。
- 支持 when branch 和 when environment。
- 扩展 step：npmBuild、dockerBuild、dockerPush、archiveArtifacts、junitReport、manualApproval、k8sDeploy。
- 为每个新增 step 明确字段契约、校验规则、渲染输出和安全边界。
- 增加与制品推送、部署相关的业务 warning，例如 dockerPush 前未出现 dockerBuild。
- 为 k8sDeploy 增加显式部署目标字段，例如 `deployTarget` 或 `environmentType`，用于表达 dev/test/staging/prod。
- 只有显式标记为 prod 的 k8sDeploy 才要求前置或同阶段存在 manualApproval step，否则产生 error。
- stage 名称、namespace、main/master/release 分支等关键词命中仅产生 warning，用于提示用户确认部署目标，不作为阻断条件。
- 更新 DSL 样例，提供完整 Java 构建发布流水线。
- 更新接口文档和错误码说明。

## 3. 交付产物

### 文档交付物

- P1 DSL 契约补充说明。
- credential environment 支持说明和样例。
- when branch/environment 支持说明和样例。
- P1 新增 step 字段规则和样例。
- P1 业务 warning 规则说明。
- k8sDeploy 显式部署目标字段说明。
- 完整 Java 构建发布 DSL 样例说明。

### 代码实现交付物

- credential environment 校验与渲染能力。
- when branch/environment 校验与渲染能力。
- P1 step 校验与渲染能力：npmBuild、dockerBuild、dockerPush、archiveArtifacts、junitReport、manualApproval、k8sDeploy。
- P1 业务 warning 规则。
- k8sDeploy 显式部署目标校验规则。
- 完整 Java 构建发布 DSL 样例文件。
- P1 能力在 preview 链路中的集成。

### 测试交付物

- P0 全量回归测试报告。
- credential environment 测试。
- when 测试。
- P1 step 合法与非法输入测试。
- k8sDeploy 显式 prod 部署目标与 manualApproval 规则测试。
- 生产部署关键词 warning 测试。
- P1 Jenkinsfile 快照测试。
- P1 API 集成测试报告。

## 4. 阶段依赖

### 输入依赖

- Phase 1 产出的 StepValidatorRegistry：新增 step 的校验器在此注册。
- Phase 2 产出的 StepRendererRegistry：新增 step 的渲染器在此注册。
- Phase 3 产出的 API 框架：P1 扩展能力通过已有 validate/preview 接口自动暴露。

### 后续阶段影响

- Phase 5 的 parallel 能力需要兼容本阶段新增的 step 和 when。
- Phase 5 的执行链路需要覆盖本阶段新增的 credential environment 和部署类 step 的权限校验。

## 5. 重点 Review

- credential environment 是否只表达 Jenkins 凭据引用，不泄漏凭据值。
- when 规则是否仅覆盖 branch/environment，没有引入复杂表达式。
- 新增 step 的字段契约是否完整，是否有未定义但实现依赖的字段。
- docker、k8s、manualApproval 等部署相关能力的安全边界是否清楚。
- 显式 prod 部署目标与 manualApproval 的阻断规则是否符合业务预期。
- 关键词命中是否只产生 warning，避免误阻断非生产部署。
- P1 扩展是否破坏 P0 既有 DSL、错误格式和生成结果。

## 6. 完成标准与退出条件

- P1 新增能力不破坏 P0 所有样例和测试。
- credential environment 可以按 Jenkins Declarative Pipeline 规则渲染。
- when 可以作用于普通 stage。
- 新增 step 的合法输入都能生成预期 Jenkinsfile。
- 新增 step 的缺失必填字段、非法字段和高风险输入都能被校验识别。
- 完整 Java 构建发布样例可以通过 validate 并通过 preview 生成 Jenkinsfile。
- P1 业务 warning 不会错误阻断普通预览，除非规则被定义为 error。
- 只有显式 prod 部署目标缺少 manualApproval 时才阻断，关键词推断不得直接阻断。
- P1 所有新增能力有契约、有校验、有渲染、有测试。
- P0 回归测试全部通过。
- 完整构建发布样例达到可演示状态。

## 7. 测试方式

- 回归测试：完整运行 P0 校验、渲染和 API 测试。
- credential 测试：覆盖普通变量与凭据变量混合场景。
- when 测试：覆盖 branch、environment、缺失字段和非法 type。
- step 测试：逐个覆盖 npmBuild、dockerBuild、dockerPush、archiveArtifacts、junitReport、manualApproval、k8sDeploy 的合法与非法输入。
- 业务规则测试：覆盖 dockerPush 前无 dockerBuild、显式 prod 部署缺 manualApproval、关键词命中仅 warning、k8sDeploy 缺 kubeConfigId。
- 快照测试：固定完整 Java 构建发布样例输出。
- API 集成测试：通过 preview 接口验证 P1 样例端到端输出。
