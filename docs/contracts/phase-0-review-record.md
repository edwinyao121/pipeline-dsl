# Phase 0 契约 Review 记录

## Review 范围

本记录面向前端、后端和测试，确认 JSON DSL 1.0 的 P0 契约已经冻结。Review 对象包括：

- `docs/contracts/dsl-1.0-contract.md`
- `src/main/resources/dsl/schema/dsl-1.0.schema.json`
- `src/main/resources/dsl/samples/minimal-pipeline.json`
- `src/main/resources/dsl/samples/java-maven-pipeline.json`
- `src/main/resources/dsl/samples/invalid-dsl-samples.json`
- `src/main/java/com/jerkins/dsl/contract/DslContract.java`

## 前端确认点

| 项 | 结论 |
|---|---|
| 字段路径 | 使用 `pipeline.stages[0].steps[0].field` 格式，可映射到表单字段 |
| P0 枚举 | agent、parameter、post、step 枚举已固定 |
| 默认值 | parameters、environment、post 可省略时的默认值已说明 |
| 不支持能力 | `when`、`parallel`、stage-level agent、保存、执行等已明确不属于 P0 |
| warning | warning 不阻断 preview，前端可展示为非阻断提醒 |

## 测试确认点

| 项 | 结论 |
|---|---|
| 合法样例 | 最小样例和 Java Maven 样例覆盖 P0 主路径 |
| 非法样例 | 覆盖缺字段、非法枚举、未知 step、重复名称、危险命令、变量引用风险和 warning |
| 错误码 | error 与 warning 都有稳定 code |
| 字段路径 | 非法样例的 expected issues 均使用字段级路径 |
| 自动化检查 | `mvn test` 校验集中定义、schema、样例和文档一致性 |

## 决策记录

| 决策 | 说明 |
|---|---|
| Java 8 + Maven | 与现有后端常见 Spring/Maven 栈兼容，后续可直接扩展 Phase 1 模型与校验 |
| Phase 0 不实现业务逻辑 | 本阶段只产出契约、样例、schema 和一致性测试 |
| `stage.id` 可选 | 前端可使用稳定 id，但后端 P0 渲染与校验不依赖它 |
| `checkoutCode.credentialId` 可选 | P0 允许表达凭据 ID 字段，但权限校验进入 P2 |
| `mavenBuild.jdk/maven` 可选 | P0 冻结字段名，具体 tool block 渲染策略由 Phase 2 决定 |
| warning 边界收窄 | 生产环境字样等最佳实践风险返回 warning，结构和安全风险返回 error |

## 冻结结论

DSL 1.0 的 P0 契约已具备后续 Phase 1 开发输入：字段、枚举、错误格式、warning/error 边界、样例和测试入口均已明确。后续阶段如需扩大 P0 范围，必须同时更新契约文档、schema、集中定义、样例和契约测试。
