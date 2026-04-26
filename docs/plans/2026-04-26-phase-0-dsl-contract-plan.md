# Phase 0 DSL 契约冻结方案

## 1. 阶段目标

冻结 JSON DSL 1.0 的产品与技术契约，明确哪些字段可用、哪些能力暂不支持、错误如何表达、样例如何组织。该阶段不实现业务逻辑，重点是让后续开发、测试和前端联调有统一依据。

## 2. 需要完成

- 明确 DSL 顶层结构：version、pipeline、pipeline.name、pipeline.agent、pipeline.parameters、pipeline.environment、pipeline.stages、pipeline.post。
- 明确 P0 支持范围：agent any/label，parameters string/choice/boolean，普通 environment，普通 stage，post success/failure/always，steps echo/shell/bat/checkoutCode/mavenBuild。
- 明确 P0 暂不支持范围：agent none、stage-level agent、credential environment、when、parallel、保存、执行、权限校验、版本迁移。
- 明确字段命名、必填项、可选项、默认值策略、枚举值和数组最小长度。
- 明确错误返回格式：字段路径、错误码、错误消息、严重级别。
- 明确 warning 与 error 的判定边界。
- 补充并冻结样例：最小可用流水线、Java Maven 构建流水线、非法 DSL 样例。
- 明确字符串策略：普通字符串、shell/bat 命令、受控 Jenkins 变量引用分别如何表达和限制。
- 完成技术栈选型（语言、框架、构建工具、测试框架）并初始化项目骨架，确保后续阶段可以直接在骨架上开发。

## 3. 交付产物

### 文档交付物

- DSL 1.0 契约说明文档。
- P0 支持字段清单和 P0 不支持能力清单。
- P0 step 字段说明表。
- 错误码、字段路径和 warning/error 分级说明。
- 字符串、shell/bat 命令和受控变量引用策略说明。
- 面向前端和测试的契约 Review 记录。

### 代码实现交付物

- DSL schema 或等价契约描述文件。
- 最小可用流水线样例文件。
- Java Maven 构建流水线样例文件。
- 非法 DSL 样例集文件。
- P0 step 类型、字段名和错误码的集中定义入口。

### 测试交付物

- 契约样例可解析性检查。
- 合法样例与非法样例的契约检查。
- 字段路径、错误码和 warning/error 分级的契约一致性检查。

## 4. 阶段依赖

### 输入依赖

- 无。Phase 0 是整个链路的起点，不依赖前序阶段产出。

### 后续阶段影响

- Phase 1 依赖本阶段产出的 DSL 1.0 契约文档和项目骨架，用于建立模型与校验规则。
- Phase 2 依赖本阶段冻结的字段定义和样例，用于渲染目标对齐。
- 所有后续阶段的错误码、字段路径格式以本阶段定义为基准。

## 5. 重点 Review

- P0 范围是否足够小，是否把 agent none、stage-level agent、credential、when、parallel、保存和执行留到后续阶段。
- 字段命名是否稳定，是否会在前端接入后频繁破坏兼容性。
- 必填项、默认值和枚举值是否清楚，是否存在实现方需要自行猜测的地方。
- 错误路径格式是否能直接定位到前端表单字段。
- warning 与 error 的边界是否符合真实使用预期。
- 字符串和变量引用策略是否既能表达 Jenkins 常用变量，又不会打开任意 Groovy 注入口。

## 6. 完成标准与退出条件

- DSL 1.0 契约文档可以独立解释 P0 所有输入字段。
- 每个 P0 step 都有字段说明、必填项、限制说明和至少一个合法样例。
- 每类非法输入都能映射到稳定错误码和字段路径。
- 前端无需阅读后端实现即可知道如何构造 P0 DSL。
- 测试人员可以根据契约直接编写正向和反向用例。
- P0 不支持能力在文档中明确列出，不会被误认为遗漏。
- 所有 P0 之外能力都有明确后续阶段归属。
- DSL 1.0 契约被确认后，后续阶段不得随意扩大 P0 范围。

## 7. 测试方式

- 契约审查：逐项检查每个字段是否有类型、必填性、约束和示例。
- 样例审查：验证合法样例覆盖 P0 主路径，非法样例覆盖缺字段、非法枚举、未知 step、重复名称和危险输入。
- 前后端一致性审查：确认错误路径格式能被前端用于表单定位。
- 边界审查：确认 P0、P1、P2 范围没有交叉和冲突。
