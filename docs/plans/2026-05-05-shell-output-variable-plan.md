# Plan: 扩展 shell step 支持 outputVariable（取代 httpRequest+readJSON 方案）

> 取代：`docs/plans/2026-05-05-http-request-json-steps-plan.md`
>
> 决策摘要：不新增 step、不引入 httpRequest/readJSON 插件依赖。复用现有 `shell` step，加一个可选字段把 stdout 捕获到环境变量。JSON 解析交由用户在 command 内选用工具（jq/python/awk/sed），DSL 不预设。

## Context

用户场景的本质是「**运行期取一个值，后续 stage 复用**」，例如：
- `curl https://api/version` 拿应用版本号
- `git rev-parse HEAD` 拿当前 commit
- `kubectl get ... -o jsonpath` 拿集群状态

当前 DSL 不支持 `script {}` / `def`，且 `shell` step 渲染成 `sh ...` 后不捕获 stdout，无法把结果传递给后续 step。

经过评估，**httpRequest + readJSON 双 step 方案**有以下问题：
1. 仅覆盖 HTTP+JSON 一条窄路径，未解决「取任意运行期值」的根因。
2. `readJSON` 单独存在没意义（无变量赋值则结果丢失），与变量赋值耦合后实质是一行 Groovy 表达式。
3. 依赖 Jenkins httpRequest 插件 + pipeline-utility-steps（readJSON），增加部署约束。
4. `extractedField` 支持 `items[0].name` 这类含括号字符串，需进 Groovy 表达式，扩大注入面。

确认的环境约束：**agent 只能假设有 curl，不能假设 jq**。结论：
- 不能在渲染层强行写 `| jq`；
- 但只要把 stdout → env 的通用原语做出来，jq 与否都由用户 command 决定。

---

## 设计方案

### 1. 给 `shell` step 增加可选字段 `outputVariable`

**DSL**：
```json
{
  "type": "shell",
  "command": "curl -fsSL https://api.example.com/version",
  "outputVariable": "APP_VERSION"
}
```

**渲染（无 outputVariable，保持现状）**：
```groovy
sh 'curl -fsSL https://api.example.com/version'
```

**渲染（有 outputVariable）**：
```groovy
script {
    env.APP_VERSION = sh(script: 'curl -fsSL https://api.example.com/version', returnStdout: true).trim()
}
```

> 注：Declarative Pipeline 的 `steps {}` 内允许出现 `script {}` 块，赋值给 `env.X` 后续 stage 可通过 `${env.APP_VERSION}` 或 `${APP_VERSION}` 直接引用，符合现有 `StringRules` 的受控变量格式。

### 2. JSON / 字段提取交给 command 自行解决

不在 DSL 层封装 JSON 解析。用户按 agent 实际工具选择写法：

```bash
# 有 jq 的环境
curl -fsSL $URL | jq -r .data.version

# 无 jq 但有 python3
curl -fsSL $URL | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["version"])'

# 仅基础工具
curl -fsSL $URL | sed -n 's/.*"version":"\([^"]*\)".*/\1/p'
```

DSL 不收 `extractedField` / `field` 这类参数，避免把 JSON 路径字符串注入到生成的 Groovy 表达式里。

### 3. 命名空间统一为 `env`

所有动态获取的值都写入 `env.X`：
- 与 `environment {}` block 的现有静态变量同一命名空间。
- 跨 stage 可见，符合 Declarative 模型。
- 后续 sh/echo 引用走现有 `StringRules` 受控变量校验，无需放宽规则。

### 4. 变量名和重名策略

`outputVariable` 使用比 Jenkins 环境变量更保守的命名规则：

```text
^[A-Z][A-Z0-9_]{0,63}$
```

原因：
- 与现有 `${APP_VERSION}` 裸变量引用规则保持一致。
- 不允许下划线开头，避免生成后可赋值但无法按现有 DSL 规则引用的变量。
- 长度上限 64，避免意外超长变量名污染环境。

重名默认阻断：
- `outputVariable` 不能等于 `pipeline.environment[].key`。
- 同一个 DSL 内多个 `shell.outputVariable` 不能重名。
- 命中 Jenkins reserved key 继续返回 `RESERVED_ENVIRONMENT_KEY`。

这样避免动态输出隐式覆盖静态环境变量，或后面的 shell step 覆盖前面的运行期变量。

---

## 需修改的文件

| 文件 | 修改 |
|-----|-----|
| `src/main/java/com/jerkins/dsl/contract/DslContract.java` | `P0_STEP_OPTIONAL_FIELDS` 中 `shell` 增加 `outputVariable`；`ERROR_CODES` 新增 `INVALID_VARIABLE_NAME` |
| `src/main/java/com/jerkins/dsl/validation/StringRules.java` | 新增 `isValidEnvVariableName(String)`：正则 `^[A-Z][A-Z0-9_]{0,63}$` |
| `src/main/java/com/jerkins/dsl/validation/StepValidatorRegistry.java` | `shell` 单字段校验：若提供 `outputVariable`，校验类型 string + 格式 + 不在 `JENKINS_RESERVED_ENVIRONMENT_KEYS` |
| `src/main/java/com/jerkins/dsl/validation/DslValidator.java` | 跨 DSL 校验：`outputVariable` 不得与 `pipeline.environment[].key` 或其他 `outputVariable` 重名 |
| `src/main/java/com/jerkins/dsl/render/StepRendererRegistry.java` | `shell` 渲染：根据是否存在 `outputVariable` 走两路分支（普通 sh / `script { env.X = sh(...).trim() }`） |
| `src/main/resources/dsl/schema/dsl-1.0.schema.json` | `shell` step schema 增加可选 `outputVariable` 字段和 pattern |
| `src/test/java/com/jerkins/dsl/validation/DslValidationTest.java` | 新增用例：合法 outputVariable / 非法变量名 / 占用保留 key / 非字符串类型 |
| `src/test/java/com/jerkins/dsl/render/JenkinsfileRendererTest.java` | 新增渲染快照：含 / 不含 outputVariable 两种 |
| `src/test/java/com/jerkins/dsl/api/PipelineDslApiTest.java` | 新增 preview 用例：捕获变量并在后续 stage 引用 |
| `src/test/java/com/jerkins/dsl/contract/DslContractTest.java` | 若 fields 集合有断言，更新对应集合 |
| `docs/contracts/dsl-1.0-contract.md`（若存在） | 更新 shell 字段表 |
| `docs/plans/2026-05-05-http-request-json-steps-plan.md` | 确认顶部已有「已废弃，改为 shell.outputVariable 方案」说明；若没有则补上 |

---

## 渲染细节

```java
register("shell", new StepRenderer() {
    public void render(StepModel step, RenderContext context) {
        String command = text(step, "command");
        if (hasText(step, "outputVariable")) {
            String var = text(step, "outputVariable");
            context.line("script {");
            context.indent();
            context.line("env." + var + " = sh(script: " + GroovyStrings.quote(command)
                    + ", returnStdout: true).trim()");
            context.outdent();
            context.line("}");
            return;
        }
        context.line("sh " + GroovyStrings.quote(command));
    }
});
```

要点：
- `var` 已通过校验只含 `[A-Z][A-Z0-9_]*`，可安全直接拼接（不需要 `GroovyStrings.quote`）。
- `command` 走 `GroovyStrings.quote`，沿用现有转义路径。
- `.trim()` 必加：sh returnStdout 默认末尾会带 `\n`。

---

## 校验细节

```java
register("shell", new StepValidator() {
    public void validate(JsonNode step, String path, ValidationResult result) {
        validateStringFields(step, path, result); // 已含 command + 危险命令片段
        if (step.has("outputVariable") && !step.get("outputVariable").isNull()) {
            JsonNode v = step.get("outputVariable");
            if (!v.isTextual()) {
                result.addError(path + ".outputVariable", "INVALID_TYPE", "outputVariable must be a string.");
                return;
            }
            String name = v.asText();
            if (!StringRules.isValidEnvVariableName(name)) {
                result.addError(path + ".outputVariable", "INVALID_VARIABLE_NAME",
                        "outputVariable must match ^[A-Z][A-Z0-9_]{0,63}$.");
            } else if (DslContract.JENKINS_RESERVED_ENVIRONMENT_KEYS.contains(name)) {
                result.addError(path + ".outputVariable", "RESERVED_ENVIRONMENT_KEY",
                        "outputVariable cannot override Jenkins reserved variable.");
            }
        }
    }
});
```

> `bat` step 是否同步支持？**本期不做**，等有 Windows 用户实际诉求再加。原因：bat 输出编码（GBK/UTF-8）问题多，渲染层 `.trim()` 之外可能还要处理 BOM / CRLF，先不引入复杂度。

---

## 测试用例清单

**校验层**（`DslValidationTest`）：
- ✅ shell 含合法 `outputVariable: "APP_VERSION"` → 通过
- ❌ outputVariable 为小写 `app_version` → INVALID_VARIABLE_NAME
- ❌ outputVariable 以下划线开头 `_APP_VERSION` → INVALID_VARIABLE_NAME
- ❌ outputVariable 含特殊字符 `APP-VERSION` → INVALID_VARIABLE_NAME
- ❌ outputVariable 为 `BUILD_NUMBER`（保留 key）→ RESERVED_ENVIRONMENT_KEY
- ❌ outputVariable 非 string（数组/数字）→ INVALID_TYPE
- ❌ outputVariable 与 `pipeline.environment[].key` 重名 → DUPLICATE_NAME
- ❌ 两个 shell step 使用同一个 outputVariable → DUPLICATE_NAME
- ✅ 不提供 outputVariable → 通过（保持现有行为）

**渲染层**（`JenkinsfileRendererTest`）：
- shell 不含 outputVariable → `sh 'cmd'` 单行（保持现状）
- shell 含 outputVariable → 三行 `script { env.X = sh(... returnStdout: true).trim() }`
- 含变量引用的 command（`${params.URL}`）→ 双引号转义路径正确

**API 层**（`PipelineDslApiTest`）：
- `/preview` 输入包含 `shell.outputVariable`，后续 stage 使用 `${env.APP_VERSION}` 或 `${APP_VERSION}` → valid=true，返回 Jenkinsfile。
- `/preview` 输入非法 outputVariable → valid=false，且不返回 Jenkinsfile。

---

## 安全 / 边界

| 关注点 | 处理 |
|-------|-----|
| 变量名注入 | 严格白名单 `^[A-Z][A-Z0-9_]{0,63}$`，长度上限 64 |
| 保留 key 覆盖 | 命中 `JENKINS_RESERVED_ENVIRONMENT_KEYS` 拒绝 |
| 静态环境变量覆盖 | 与 `pipeline.environment[].key` 重名时拒绝 |
| 动态变量覆盖 | 多个 `shell.outputVariable` 重名时拒绝 |
| command 注入 | 复用现有 `validateDangerousCommand` 不变 |
| stdout 含敏感信息 | 不在本期处理，由用户在 command 内自控（如 `2>/dev/null`） |
| 大量 stdout | 文档提示用户 `head -c` 截断，避免 env 体积膨胀 |
| 多行 stdout | `.trim()` 只去首尾空白，不清理内部换行；文档提示 command 应输出单行标量值 |
| Declarative 兼容性 | `script {}` 出现在 `steps {}` 内合法，不破坏 Jenkins Declarative 校验 |

---

## 不在本期做的

- ❌ 新增 `httpRequest` / `readJSON` step（采用更通用的 shell.outputVariable 替代）
- ❌ `bat.outputVariable`（需求不明确，编码问题复杂）
- ❌ `def` 局部变量 / `script {}` 块对外暴露（与 Declarative 模型相悖，env.X 已能满足跨 stage 复用）
- ❌ 多变量同时输出（一个 step 一个变量；多变量请用多个 shell step）

---

## 风险与回滚

- **风险点**：`script {}` 会让 Jenkins Declarative 校验通过但运行时失败的可能性增加（如 returnStdout 命令报错）→ 通过单元测试 + Phase 5 集成测试覆盖；用户层需注意 command 自身需 `set -e` 或类似机制。
- **输出风险**：stdout 可能包含多行、大体积或敏感内容。DSL 只负责捕获结果，用户 command 需要自行保证输出是单行、必要时截断且不泄漏敏感信息。
- **回滚**：删除 `outputVariable` 字段定义和分支即可，无 schema 不兼容（旧 DSL 不含此字段）。

---

## 验收

1. `mvn test` 全绿（含新增用例）。
2. schema、中心契约、validator、renderer 和文档均包含 `shell.outputVariable`，且字段规则一致。
3. 一份示例 DSL（curl 取版本 → 后续 stage `echo "${APP_VERSION}"`）经过 `/preview` 接口生成的 Jenkinsfile 语法正确，并能在真实 Jenkins 环境跑通。
4. 旧 DSL（不含 outputVariable）行为完全不变，回归通过。
