# JSON DSL 测试报告

生成时间: 2026-05-05

## 项目状态说明

### 已实现功能
1. **DslParser** - JSON DSL 解析器
2. **DslValidator** - DSL 校验器
3. **JenkinsfileRenderer** - Jenkinsfile 生成器
4. **PipelineDslApi** - validate / preview / save / run API

### 当前结论

`docs/test/example` 下的示例 JSON 已可通过当前 DSL 1.0 校验，并可由 renderer 生成 Jenkinsfile。对应 `.Jenkinsfile` 文件已更新为当前 renderer 的快照输出，并由自动化测试保护。`parameters`、`environment`、`post` 在内容为空时不会输出，避免 Jenkins 报 `parameters can not be empty`、`No variables specified for environment`、`post can not be empty`。

---

## DSL 版本与当前支持范围

根据 `DslContract.java` 与 Phase 1-5 实现，当前 DSL 版本仍为 `1.0`，但能力范围已扩展到 Phase 5：

| 类别 | 当前支持范围 |
|------|-------------|
| agent | `any`, `label`, `none` |
| stage | `normal`, one-level `parallel`, stage-level agent |
| parameters | `string`, `choice`, `boolean` |
| environment | 普通变量、`credentialId` 凭据变量 |
| when | `branch`, `environment` |
| post | `success`, `failure`, `always` |
| steps | `echo`, `shell`, `bat`, `checkoutCode`, `mavenBuild`, `npmBuild`, `dockerBuild`, `dockerPush`, `archiveArtifacts`, `junitReport`, `manualApproval`, `k8sDeploy` |
| API | validate, preview, save, read, previewSaved, run |
| 集成能力 | 权限校验、版本迁移、Jenkins 外部语法校验策略 |

---

## `docs/test/example` 示例验证清单

| JSON 文件 | Jenkinsfile 快照 | 验证结果 | 覆盖点 |
|------|------|:--------:|------|
| `minimal-example.json` | `minimal-example.Jenkinsfile` | ✅ PASS | 最小 DSL |
| `agent-any-example.json` | `agent-any-example.Jenkinsfile` | ✅ PASS | agent any |
| `agent-label-example.json` | `agent-label-example.Jenkinsfile` | ✅ PASS | agent label |
| `parameters-example.json` | `parameters-example.Jenkinsfile` | ✅ PASS | string / choice / boolean parameters |
| `simple-p0-example.json` | `simple-p0-example.Jenkinsfile` | ✅ PASS | P0 端到端流程 |
| `post-all-example.json` | `post-all-example.Jenkinsfile` | ✅ PASS | success / failure / always post |
| `environment-example.json` | `environment-example.Jenkinsfile` | ✅ PASS | value environment + credential environment |
| `all-steps-example.json` | `all-steps-example.Jenkinsfile` | ✅ PASS | 全部已支持 step |
| `when-branch-example.json` | `when-branch-example.Jenkinsfile` | ✅ PASS | when branch |
| `when-environment-example.json` | `when-environment-example.Jenkinsfile` | ✅ PASS | when environment |
| `complete-example.json` | `complete-example.Jenkinsfile` | ✅ PASS | when + credential + docker/k8s |
| `parallel-example.json` | `parallel-example.Jenkinsfile` | ✅ PASS | one-level parallel |

---

## Jenkinsfile 生成状态

✅ **Renderer 模块已实现，并能将 JSON DSL 转换为 Jenkinsfile。**

自动化测试位置：

- `src/test/java/com/jerkins/dsl/render/JenkinsfileRendererTest.java`

新增覆盖：

- `rendersDocumentationExamplesToExpectedJenkinsfiles`
- 逐个读取 `docs/test/example/*.json`
- 使用 `DslParser` 校验并转换为 `DslModel`
- 使用 `JenkinsfileRenderer` 生成 Jenkinsfile
- 与同名 `.Jenkinsfile` 快照做严格文本对比
- `omitsEmptyOptionalTopLevelBlocks` 验证空 `parameters`、`environment`、`post` 不会生成 Jenkinsfile block

---

## 本次修正说明

Renderer 已修正空 optional block 输出策略：

| DSL 内容 | Jenkinsfile 输出策略 |
|------|------|
| `parameters: []` 或缺失 | 不输出 `parameters {}` |
| `environment: []` 或缺失 | 不输出 `environment {}` |
| `post: {}` 或所有 post condition 为空 | 不输出 `post {}` |

部分示例 JSON 使用了早期字段名，已同步到当前 DSL 1.0 合约：

| 旧字段 | 当前字段 |
|------|------|
| environment item `type: "credential"` | 移除 `type`，直接使用 `credentialId` |
| `npmBuild.installCommand` / `buildCommand` | `install`, `packageManager`, `script` |
| `dockerBuild.imageName` | `dockerBuild.image` |
| `dockerPush.imageName` + `registry` | `dockerPush.image` |
| `junitReport.reportPath` | `junitReport.testResults` |
| `k8sDeploy.manifestPath` | `k8sDeploy.manifest` |
| `when.branch.value` | `when.branch.pattern` |

---

## 验证命令与结果

### 示例 JSON → Jenkinsfile 快照测试

```bash
mvn -Dtest=JenkinsfileRendererTest test
```

结果：

- Tests run: 8
- Failures: 0
- Errors: 0
- BUILD SUCCESS

### 全量回归

```bash
mvn test
```

结果：

- Tests run: 47
- Failures: 0
- Errors: 0
- BUILD SUCCESS

---

## 后续建议

1. 每次修改 DSL 字段契约或 renderer 输出格式后，都运行 `mvn -Dtest=JenkinsfileRendererTest test`。
2. 如果 renderer 输出格式是有意变更，应同步更新 `docs/test/example/*.Jenkinsfile` 快照。
3. 如果新增示例 JSON，应同时添加同名 `.Jenkinsfile` 并纳入 `rendersDocumentationExamplesToExpectedJenkinsfiles` 测试。
