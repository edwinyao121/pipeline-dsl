# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概述

将结构化 JSON DSL 转换为 Jenkins Declarative Pipeline Jenkinsfile 的后端服务。核心流程：

```
JSON DSL → Parser → PipelineModel → Validator(结构/业务/安全) → Renderer → Jenkinsfile
```

当前处于规划阶段，尚未选定具体技术栈，代码实现未开始。

## 架构分层

```
pipeline-dsl/
├── api/          # 请求接收与编排，不含校验/渲染逻辑
├── model/        # PipelineModel 及子模型（Agent/Parameter/Environment/Stage/Step/When/Post）
├── parser/       # JSON DSL → PipelineModel 转换
├── validator/    # 三层校验：Structure → Business → Security
├── renderer/     # Model → Jenkinsfile，通过统一 RenderContext 管理缩进/换行/转义
└── renderer.step/  # 各 step 的独立渲染器，通过 StepRendererRegistry 注册
```

**关键约束：**
- API 层只编排流程，不写校验或渲染规则
- Validator 只产出 error/warning，不生成 Jenkinsfile
- Renderer 只处理已校验模型，不补做校验
- validate 接口只校验不渲染；preview 接口有 error 时不渲染
- 所有 Jenkinsfile 输出必须经 RenderContext，禁止散落的字符串拼接
- 同一 DSL 多次渲染结果必须完全一致（快照测试友好）

## Step 白名单机制

所有 step 必须在 StepRendererRegistry 中注册，禁止任意 Groovy 注入。新增 step 需同时补齐：契约定义、字段校验、渲染实现、测试用例。

P0 step：echo, shell, bat, checkoutCode, mavenBuild
P1 step：npmBuild, dockerBuild, dockerPush, archiveArtifacts, junitReport, manualApproval, k8sDeploy

## API 接口

- `POST /api/pipeline-dsl/validate` — 只校验，返回 errors/warnings
- `POST /api/pipeline-dsl/preview` — 校验通过后生成 Jenkinsfile
- `POST /api/pipeline-dsl/save` — 保存 DSL 和 Jenkinsfile（P1）
- `POST /api/pipeline-dsl/run` — 执行流水线（P2，必须重新走完整链路）

错误格式带字段路径定位，如 `pipeline.stages[1].steps[0].goals`。

## 字符串处理策略

- 普通字符串：单引号转义，禁止 Groovy 表达式
- Shell/Bat 命令：允许但需基础风险检查（禁 `rm -rf /`、`shutdown` 等）
- 受控变量引用：仅允许 `${params.XXX}` 和 Jenkins 内置变量如 `${BUILD_NUMBER}`

## 实现阶段

| Phase | 内容 |
|-------|------|
| 0 | DSL 1.0 契约冻结（字段、枚举、错误码、样例） |
| 1 | 模型与三层校验 |
| 2 | Jenkinsfile Renderer P0（基础结构 + 5 个核心 step） |
| 3 | API P0（validate + preview 接口） |
| 4 | P1 扩展（更多 step、when、credential env、post） |
| 5 | P2 集成（parallel、保存、执行、权限、版本迁移） |

## 编码原则（来自 AGENTS.md）

1. **Think Before Coding** — 显式陈述假设，不确定就问
2. **Simplicity First** — 最小代码解决问题，无投机性抽象
3. **Surgical Changes** — 只改必要部分，匹配现有风格
4. **Goal-Driven** — 定义可验证的成功标准，逐步验收

## 关键文档位置

- `json-dsl-jenkinsfile-requirements.md` — 完整需求、DSL 结构、step 设计、校验规则
- `docs/plans/` — Phase 0-5 详细实施计划
- `AGENTS.md` — 编码行为准则
