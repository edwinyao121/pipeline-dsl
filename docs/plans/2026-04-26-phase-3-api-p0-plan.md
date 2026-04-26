# Phase 3 API P0 方案

## 1. 阶段目标

提供后端最小可用 API，让调用方可以提交 JSON DSL 进行校验，并在校验通过后预览 Jenkinsfile。该阶段形成前后端联调闭环，但不负责保存和执行。

## 2. 需要完成

- 提供 DSL 校验接口。
- 提供 Jenkinsfile 预览接口。
- 统一请求结构，明确 DSL 内容所在字段。
- 统一响应结构，包含成功标记、错误列表、告警列表和必要结果。
- 统一异常处理，避免解析异常、校验异常或渲染异常泄漏为不稳定响应。
- 明确 validate 与 preview 的职责边界：validate 不生成 Jenkinsfile，preview 先校验再生成。
- 补充接口文档，说明请求字段、响应字段、错误码和典型场景。
- 明确 HTTP 状态码策略：
  - 200：请求处理成功（包括校验不通过但正常返回 errors 的场景）。
  - 400：请求格式错误（非法 JSON、请求体为空、Content-Type 不正确）。
  - 500：服务端内部错误（解析异常、渲染异常等非预期错误）。
- 明确请求限制：
  - 请求体大小上限：1 MB。
  - 单个 pipeline 最大 stage 数量：50。
  - 单个 stage 最大 step 数量：20。
  - 超出限制时返回 400 并包含明确错误信息。

## 3. 交付产物

### 文档交付物

- API 请求与响应说明。
- 统一错误响应说明。
- 接口错误码和典型错误样例。
- validate 与 preview 职责边界说明。
- 可供前端联调的合法和非法请求样例。

### 代码实现交付物

- validate API。
- preview API。
- API 请求对象和响应对象。
- 统一异常处理入口。
- API 层到解析、校验、渲染链路的编排能力。

### 测试交付物

- validate 接口测试。
- preview 接口测试。
- API 失败场景测试。
- warning 场景接口测试。
- 异常响应一致性测试。
- 前端联调用例验证记录。

## 4. 阶段依赖

### 输入依赖

- Phase 1 产出的校验能力：API 层调用校验链路获取 errors/warnings。
- Phase 2 产出的渲染能力：preview 接口在校验通过后调用 Renderer 生成 Jenkinsfile。
- Phase 0 产出的错误码和字段路径格式：API 响应中的错误结构与契约保持一致。

### 后续阶段影响

- Phase 4 扩展 step 时，新增能力自动通过已有 API 暴露，无需修改接口层。
- Phase 5 在本阶段 API 框架基础上新增 save 和 run 接口。

## 5. 重点 Review

- validate 是否只做校验，不生成 Jenkinsfile。
- preview 是否严格执行“先校验，后渲染”，有 error 时不返回 Jenkinsfile。
- API 响应结构是否稳定，是否便于前端统一处理。
- 解析异常、校验异常和渲染异常是否都能转成统一响应。
- warning 场景是否能同时返回 Jenkinsfile 和 warning。
- 接口文档是否与实际行为一致，特别是错误字段和状态语义。

## 6. 完成标准与退出条件

- validate 接口对合法 DSL 返回 valid true。
- validate 接口对非法 DSL 返回 valid false，并包含字段级错误。
- preview 接口对合法 DSL 返回 Jenkinsfile。
- preview 接口对存在 error 的 DSL 不返回 Jenkinsfile。
- preview 接口对仅有 warning 的 DSL 可以返回 Jenkinsfile，并同时返回 warning。
- 非法 JSON、空请求、字段类型错误都有稳定响应。
- API 响应可以直接支撑前端表单定位和预览展示。
- 前端或调用方可以不依赖保存功能完成 DSL 编辑和 Jenkinsfile 预览。
- API 文档与实际响应一致。

## 7. 测试方式

- 接口成功测试：合法最小 DSL、合法 Java Maven DSL。
- 接口失败测试：空请求、非法 JSON、缺少 pipeline、未知 step、缺少 step 必填字段。
- warning 测试：构造只触发 warning 的 DSL，确认 preview 仍可返回 Jenkinsfile。
- 响应结构测试：确认 errors、warnings、success 或 valid 字段始终存在且语义稳定。
- 异常测试：模拟解析、校验、渲染过程中的异常，确认返回统一错误格式。
- 联调测试：用契约样例直接调用 validate 和 preview，确认结果符合阶段预期。
