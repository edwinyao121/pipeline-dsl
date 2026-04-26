# JSON DSL 生成 Jenkins Declarative Pipeline 需求与实现方案

## 1. 背景

当前系统包含两个服务：

- 后端服务：对接 Jenkins，调用 Jenkins REST API，并封装业务逻辑。
- 前端服务：对接后端，后续计划通过拖拽方式编排流水线。

当前痛点是：用户学习 Jenkinsfile 成本较高，希望通过结构化 JSON DSL 描述流水线，由后端生成 Jenkins Declarative Pipeline 脚本。

本阶段只关注后端实现，不涉及前端拖拽 UI。

---

## 2. 目标

实现一个后端能力：

```text
JSON DSL → 校验 → Jenkinsfile
```

要求：

1. 支持将结构化 JSON DSL 转换为 Jenkins Declarative Pipeline。
2. 只支持 Declarative Pipeline，不支持 Scripted Pipeline。
3. 第一阶段只覆盖常用流水线能力。
4. 使用白名单 step，禁止任意 Groovy 脚本注入。
5. 提供预览接口和校验接口。
6. P2 保存时建议同时保存 JSON DSL 和生成后的 Jenkinsfile。

---

## 3. 非目标

第一阶段不做以下能力：

1. 不支持任意 Jenkinsfile 反解析为 JSON DSL。
2. 不追求覆盖 Jenkins 全部语法。
3. 不支持复杂 Groovy 表达式。
4. 不支持任意 `script {}`。
5. 不支持复杂嵌套 parallel / matrix。
6. 不做前端拖拽 UI。

---

## 4. 整体流程

```text
前端 / 调用方提交 JSON DSL
        ↓
后端解析 JSON
        ↓
转换为 PipelineModel
        ↓
结构校验
        ↓
业务校验
        ↓
安全校验
        ↓
Renderer 生成 Jenkinsfile
        ↓
返回 Jenkinsfile / 错误信息
```

伪代码：

```text
function generateJenkinsfile(jsonDsl):
    dsl = parseJson(jsonDsl)

    checkVersion(dsl.version)

    model = convertToPipelineModel(dsl)

    validateStructure(model)
    validateBusinessRules(model)
    validateSecurity(model)

    jenkinsfile = renderPipeline(model)

    return jenkinsfile
```

---

## 5. JSON DSL 顶层结构

示例：

```json
{
  "version": "1.0",
  "pipeline": {
    "name": "Java 应用构建发布",
    "agent": {
      "type": "label",
      "label": "linux && docker"
    },
    "parameters": [],
    "environment": [],
    "stages": [],
    "post": {}
  }
}
```

字段说明：

| 字段 | 说明 |
|---|---|
| version | DSL 版本 |
| pipeline.name | 流水线名称 |
| pipeline.agent | Jenkins agent 配置 |
| pipeline.parameters | Jenkins 参数 |
| pipeline.environment | 环境变量 |
| pipeline.stages | 流水线阶段 |
| pipeline.post | 流水线结束后的处理 |

---

## 6. DSL 1.0 支持范围

### 6.1 agent

P0 支持：

```text
any
label
```

示例：

```json
{
  "agent": {
    "type": "any"
  }
}
```

```json
{
  "agent": {
    "type": "label",
    "label": "linux && docker"
  }
}
```

生成：

```groovy
agent any
```

```groovy
agent {
  label 'linux && docker'
}
```

说明：

- `agent none` 需要 stage-level agent 配合，否则容易生成不可执行 Jenkinsfile。
- `agent none` 和 stage-level agent 不进入 P0，延后到 P2 或独立增强阶段。

---

### 6.2 parameters

支持：

```text
string
choice
boolean
```

示例：

```json
{
  "parameters": [
    {
      "type": "string",
      "name": "BRANCH",
      "defaultValue": "main",
      "description": "代码分支"
    },
    {
      "type": "choice",
      "name": "DEPLOY_ENV",
      "choices": ["dev", "test", "prod"],
      "description": "部署环境"
    },
    {
      "type": "boolean",
      "name": "SKIP_TEST",
      "defaultValue": true,
      "description": "是否跳过测试"
    }
  ]
}
```

生成：

```groovy
parameters {
  string(name: 'BRANCH', defaultValue: 'main', description: '代码分支')
  choice(name: 'DEPLOY_ENV', choices: ['dev', 'test', 'prod'], description: '部署环境')
  booleanParam(name: 'SKIP_TEST', defaultValue: true, description: '是否跳过测试')
}
```

---

### 6.3 environment

支持普通变量：

```json
{
  "environment": [
    {
      "key": "APP_NAME",
      "value": "demo-app"
    }
  ]
}
```

生成：

```groovy
environment {
  APP_NAME = 'demo-app'
}
```

支持凭据变量：

```json
{
  "environment": [
    {
      "key": "DOCKER_CREDENTIAL",
      "type": "credential",
      "credentialId": "docker-login-token"
    }
  ]
}
```

生成：

```groovy
environment {
  DOCKER_CREDENTIAL = credentials('docker-login-token')
}
```

---

### 6.4 stages

普通 stage：

```json
{
  "id": "build",
  "name": "应用构建",
  "type": "normal",
  "steps": [
    {
      "type": "shell",
      "command": "mvn clean package -DskipTests"
    }
  ]
}
```

生成：

```groovy
stage('应用构建') {
  steps {
    sh 'mvn clean package -DskipTests'
  }
}
```

---

### 6.5 parallel（P2 实现）

支持简单并行 stage。

示例：

```json
{
  "id": "parallel-test",
  "name": "并行测试",
  "type": "parallel",
  "parallelStages": [
    {
      "id": "unit-test",
      "name": "单元测试",
      "type": "normal",
      "steps": [
        {
          "type": "shell",
          "command": "mvn test"
        }
      ]
    },
    {
      "id": "sonar",
      "name": "代码扫描",
      "type": "normal",
      "steps": [
        {
          "type": "shell",
          "command": "mvn sonar:sonar"
        }
      ]
    }
  ]
}
```

生成：

```groovy
stage('并行测试') {
  parallel {
    stage('单元测试') {
      steps {
        sh 'mvn test'
      }
    }

    stage('代码扫描') {
      steps {
        sh 'mvn sonar:sonar'
      }
    }
  }
}
```

限制：

1. parallel 下只能放普通 stage。
2. 不支持 parallel 无限嵌套。
3. parallel stage 名称不能重复。

---

### 6.6 when（P1 实现）

第一阶段支持：

```text
branch
environment
```

branch 示例：

```json
{
  "when": {
    "type": "branch",
    "value": "main"
  }
}
```

生成：

```groovy
when {
  branch 'main'
}
```

environment 示例：

```json
{
  "when": {
    "type": "environment",
    "name": "DEPLOY_ENV",
    "value": "prod"
  }
}
```

生成：

```groovy
when {
  environment name: 'DEPLOY_ENV', value: 'prod'
}
```

---

### 6.7 post

支持：

```text
success
failure
always
```

示例：

```json
{
  "post": {
    "success": [
      {
        "type": "echo",
        "message": "流水线执行成功"
      }
    ],
    "failure": [
      {
        "type": "echo",
        "message": "流水线执行失败"
      }
    ]
  }
}
```

生成：

```groovy
post {
  success {
    echo '流水线执行成功'
  }

  failure {
    echo '流水线执行失败'
  }
}
```

---

## 7. Step 白名单

### P0 Step

```text
echo
shell
bat
checkoutCode
mavenBuild
```

### P1 Step

```text
npmBuild
dockerBuild
dockerPush
archiveArtifacts
junitReport
manualApproval
k8sDeploy
```

禁止未注册 step。

伪代码：

```text
function renderStep(step):
    renderer = stepRendererRegistry.get(step.type)

    if renderer is null:
        throw UnsupportedStepTypeError(step.type)

    renderer.render(step)
```

---

## 8. Step 设计示例

### 8.1 echo

JSON：

```json
{
  "type": "echo",
  "message": "开始构建"
}
```

生成：

```groovy
echo '开始构建'
```

---

### 8.2 shell

JSON：

```json
{
  "type": "shell",
  "command": "mvn clean package"
}
```

生成：

```groovy
sh 'mvn clean package'
```

---

### 8.3 bat

JSON：

```json
{
  "type": "bat",
  "command": "mvn clean package"
}
```

生成：

```groovy
bat 'mvn clean package'
```

---

### 8.4 checkoutCode

JSON：

```json
{
  "type": "checkoutCode",
  "repoUrl": "https://git.example.com/demo.git",
  "branch": "${params.BRANCH}",
  "credentialId": "git-token"
}
```

生成：

```groovy
git branch: "${params.BRANCH}", credentialsId: 'git-token', url: 'https://git.example.com/demo.git'
```

---

### 8.5 mavenBuild

JSON：

```json
{
  "type": "mavenBuild",
  "jdk": "jdk17",
  "maven": "maven3.8",
  "goals": "clean package",
  "skipTests": true
}
```

生成示例：

```groovy
sh 'mvn clean package -DskipTests'
```

---

### 8.6 npmBuild

JSON：

```json
{
  "type": "npmBuild",
  "nodejs": "nodejs18",
  "installCommand": "npm install",
  "buildCommand": "npm run build"
}
```

生成：

```groovy
sh 'npm install'
sh 'npm run build'
```

---

### 8.7 dockerBuild

JSON：

```json
{
  "type": "dockerBuild",
  "imageName": "demo-app",
  "tag": "${BUILD_NUMBER}",
  "dockerfile": "Dockerfile",
  "context": "."
}
```

生成：

```groovy
sh 'docker build -t demo-app:${BUILD_NUMBER} -f Dockerfile .'
```

---

### 8.8 dockerPush

JSON：

```json
{
  "type": "dockerPush",
  "imageName": "demo-app",
  "tag": "${BUILD_NUMBER}",
  "registry": "harbor.example.com"
}
```

生成：

```groovy
sh 'docker push harbor.example.com/demo-app:${BUILD_NUMBER}'
```

---

### 8.9 archiveArtifacts

JSON：

```json
{
  "type": "archiveArtifacts",
  "artifacts": "target/*.jar",
  "allowEmptyArchive": false
}
```

生成：

```groovy
archiveArtifacts artifacts: 'target/*.jar', allowEmptyArchive: false
```

---

### 8.10 junitReport

JSON：

```json
{
  "type": "junitReport",
  "reportPath": "target/surefire-reports/*.xml"
}
```

生成：

```groovy
junit 'target/surefire-reports/*.xml'
```

---

### 8.11 manualApproval

JSON：

```json
{
  "type": "manualApproval",
  "message": "是否发布到生产环境？",
  "submitter": "admin,release-manager"
}
```

生成：

```groovy
input message: '是否发布到生产环境？', submitter: 'admin,release-manager'
```

---

### 8.12 k8sDeploy

JSON：

```json
{
  "type": "k8sDeploy",
  "kubeConfigId": "test-kubeconfig",
  "deployTarget": "test",
  "namespace": "default",
  "manifestPath": "deploy/test.yaml"
}
```

生成示例：

```groovy
sh 'kubectl apply -f deploy/test.yaml -n default'
```

---

## 9. 后端模块设计

建议新增模块：

```text
pipeline-dsl
├── api
│   ├── PipelineDslPreviewController
│   ├── PipelineDslValidateController
│   └── PipelineDslRunController
│
├── model
│   ├── PipelineModel
│   ├── AgentModel
│   ├── ParameterModel
│   ├── EnvironmentModel
│   ├── StageModel
│   ├── StepModel
│   ├── WhenModel
│   └── PostModel
│
├── parser
│   └── PipelineDslParser
│
├── validator
│   ├── PipelineStructureValidator
│   ├── PipelineBusinessValidator
│   └── PipelineSecurityValidator
│
├── renderer
│   ├── JenkinsfileRenderEngine
│   ├── PipelineRenderer
│   ├── AgentRenderer
│   ├── ParameterRenderer
│   ├── EnvironmentRenderer
│   ├── StageRenderer
│   ├── WhenRenderer
│   ├── PostRenderer
│   └── StepRendererRegistry
│
└── renderer.step
    ├── EchoStepRenderer
    ├── ShellStepRenderer
    ├── BatStepRenderer
    ├── CheckoutCodeStepRenderer
    ├── MavenBuildStepRenderer
    ├── NpmBuildStepRenderer
    ├── DockerBuildStepRenderer
    ├── DockerPushStepRenderer
    ├── ArchiveArtifactsStepRenderer
    ├── JunitReportStepRenderer
    ├── ManualApprovalStepRenderer
    └── K8sDeployStepRenderer
```

---

## 10. Renderer 核心原理

不要简单字符串拼接。

应使用：

```text
PipelineModel → Renderer → Jenkinsfile
```

核心伪代码：

```text
function renderPipeline(pipeline):
    writeLine("pipeline {")
    indent++

    renderAgent(pipeline.agent)
    renderParameters(pipeline.parameters)
    renderEnvironment(pipeline.environment)
    renderStages(pipeline.stages)
    renderPost(pipeline.post)

    indent--
    writeLine("}")
```

Stage 渲染：

```text
function renderStage(stage):
    writeLine("stage('" + quote(stage.name) + "') {")
    indent++

    if stage.when exists:
        renderWhen(stage.when)

    if stage.type == "parallel":
        renderParallel(stage.parallelStages)
    else:
        renderSteps(stage.steps)

    if stage.post exists:
        renderPost(stage.post)

    indent--
    writeLine("}")
```

Step 渲染：

```text
function renderSteps(steps):
    writeLine("steps {")
    indent++

    for step in steps:
        renderStep(step)

    indent--
    writeLine("}")
```

Step 分发：

```text
function renderStep(step):
    renderer = stepRendererRegistry.get(step.type)

    if renderer is null:
        error("Unsupported step type: " + step.type)

    renderer.render(step)
```

---

## 11. RenderContext

需要实现统一的 RenderContext，负责：

```text
缩进
换行
输出缓存
字符串转义
Groovy 字符串 quote
```

伪代码：

```text
RenderContext:
    indentLevel
    output

    function writeLine(text):
        output += spaces(indentLevel) + text + "\n"

    function indent():
        indentLevel++

    function unindent():
        indentLevel--

    function quote(value):
        escaped = escape(value)
        return "'" + escaped + "'"
```

所有 Renderer 必须通过 RenderContext 输出，不允许各自随意拼接换行和缩进。

---

## 12. 校验规则

### 12.1 结构校验

必须校验：

```text
version 不能为空
pipeline 不能为空
pipeline.stages 至少一个
stage.name 不能为空
stage.type 必须合法
normal stage 必须有 steps
parallel stage 必须有 parallelStages
step.type 不能为空
step.type 必须在白名单内
```

---

### 12.2 业务校验

建议校验：

```text
stage.name 不能重复
parameter.name 不能重复
environment.key 不能重复
dockerPush 前应该存在 dockerBuild
k8sDeploy 显式 deployTarget/environmentType 为 prod 时必须有 manualApproval
stage 名称、namespace、分支等关键词命中生产特征时只产生 warning，不直接阻断
k8sDeploy 必须指定 kubeConfigId
mavenBuild 必须指定 goals
checkoutCode 必须指定 repoUrl
```

---

### 12.3 安全校验

必须校验：

```text
禁止未注册 step
禁止任意 Groovy
禁止覆盖 Jenkins 内置变量
credentialId 必须有权限
agent label 必须有权限
shell / bat 命令需要做基础风险检查
```

建议禁止或告警的命令片段：

```text
rm -rf /
shutdown
reboot
mkfs
dd if=
:(){ :|:& };:
```

---

## 13. 错误返回格式

接口返回字段级错误，方便前端定位。

示例：

```json
{
  "valid": false,
  "errors": [
    {
      "path": "pipeline.stages[1].steps[0].goals",
      "code": "REQUIRED",
      "message": "Maven 构建命令不能为空"
    },
    {
      "path": "pipeline.stages[3].steps[0].kubeConfigId",
      "code": "PERMISSION_DENIED",
      "message": "当前用户无权使用该 Kubernetes 凭据"
    }
  ],
  "warnings": []
}
```

---

## 14. 接口设计

### 14.1 预览 Jenkinsfile

```text
POST /api/pipeline-dsl/preview
```

请求：

```json
{
  "dsl": {}
}
```

响应：

```json
{
  "success": true,
  "jenkinsfile": "pipeline { ... }",
  "errors": [],
  "warnings": []
}
```

---

### 14.2 校验 DSL

```text
POST /api/pipeline-dsl/validate
```

请求：

```json
{
  "dsl": {}
}
```

响应：

```json
{
  "valid": true,
  "errors": [],
  "warnings": []
}
```

---

### 14.3 保存 DSL（P2）

```text
POST /api/pipeline-dsl/save
```

保存内容：

```text
pipeline_id
pipeline_name
dsl_json
jenkinsfile_text
dsl_version
creator
updater
created_time
updated_time
```

---

### 14.4 执行流水线（P2）

```text
POST /api/pipeline-dsl/run
```

流程：

```text
读取 DSL
校验 DSL
生成 Jenkinsfile
提交 Jenkins 执行
返回 buildId / queueId
```

---

## 15. 完整 DSL 示例

```json
{
  "version": "1.0",
  "pipeline": {
    "name": "Java 应用构建发布",
    "agent": {
      "type": "label",
      "label": "linux && docker"
    },
    "parameters": [
      {
        "type": "string",
        "name": "BRANCH",
        "defaultValue": "main",
        "description": "代码分支"
      },
      {
        "type": "choice",
        "name": "DEPLOY_ENV",
        "choices": ["dev", "test", "prod"],
        "description": "部署环境"
      }
    ],
    "environment": [
      {
        "key": "APP_NAME",
        "value": "demo-app"
      },
      {
        "key": "REGISTRY",
        "value": "harbor.example.com"
      }
    ],
    "stages": [
      {
        "id": "checkout",
        "name": "代码拉取",
        "type": "normal",
        "steps": [
          {
            "type": "checkoutCode",
            "repoUrl": "https://git.example.com/demo/demo-app.git",
            "branch": "${params.BRANCH}",
            "credentialId": "git-token"
          }
        ]
      },
      {
        "id": "build",
        "name": "应用构建",
        "type": "normal",
        "steps": [
          {
            "type": "mavenBuild",
            "jdk": "jdk17",
            "maven": "maven3.8",
            "goals": "clean package",
            "skipTests": true
          }
        ]
      },
      {
        "id": "docker",
        "name": "镜像构建",
        "type": "normal",
        "steps": [
          {
            "type": "dockerBuild",
            "imageName": "demo-app",
            "tag": "${BUILD_NUMBER}",
            "dockerfile": "Dockerfile",
            "context": "."
          }
        ]
      },
      {
        "id": "deploy",
        "name": "部署测试环境",
        "type": "normal",
        "when": {
          "type": "environment",
          "name": "DEPLOY_ENV",
          "value": "test"
        },
        "steps": [
          {
            "type": "k8sDeploy",
            "kubeConfigId": "test-kubeconfig",
            "namespace": "default",
            "manifestPath": "deploy/test.yaml"
          }
        ]
      }
    ],
    "post": {
      "success": [
        {
          "type": "echo",
          "message": "流水线执行成功"
        }
      ],
      "failure": [
        {
          "type": "echo",
          "message": "流水线执行失败"
        }
      ]
    }
  }
}
```

---

## 16. 预期生成 Jenkinsfile 示例

```groovy
pipeline {
  agent {
    label 'linux && docker'
  }

  parameters {
    string(name: 'BRANCH', defaultValue: 'main', description: '代码分支')
    choice(name: 'DEPLOY_ENV', choices: ['dev', 'test', 'prod'], description: '部署环境')
  }

  environment {
    APP_NAME = 'demo-app'
    REGISTRY = 'harbor.example.com'
  }

  stages {
    stage('代码拉取') {
      steps {
        git branch: "${params.BRANCH}", credentialsId: 'git-token', url: 'https://git.example.com/demo/demo-app.git'
      }
    }

    stage('应用构建') {
      steps {
        sh 'mvn clean package -DskipTests'
      }
    }

    stage('镜像构建') {
      steps {
        sh 'docker build -t demo-app:${BUILD_NUMBER} -f Dockerfile .'
      }
    }

    stage('部署测试环境') {
      when {
        environment name: 'DEPLOY_ENV', value: 'test'
      }

      steps {
        sh 'kubectl apply -f deploy/test.yaml -n default'
      }
    }
  }

  post {
    success {
      echo '流水线执行成功'
    }

    failure {
      echo '流水线执行失败'
    }
  }
}
```

---

## 17. 实现优先级

### P0

必须完成：

```text
DSL 解析
PipelineModel
基础校验
Jenkinsfile Renderer
preview 接口
validate 接口
agent any / label
parameters string / choice / boolean
environment 普通变量
post success / failure / always
echo / shell / bat / checkoutCode / mavenBuild
```

### P1

继续完成：

```text
when branch / environment
credential environment
npmBuild
dockerBuild
dockerPush
archiveArtifacts
junitReport
manualApproval
k8sDeploy
```

### P2

后续增强：

```text
parallel
agent none / stage-level agent
DSL 版本迁移
Jenkins 官方语法校验集成（preview/save/run 策略区分）
权限校验
流水线保存和执行
```

模板管理不作为 P2 必交付，后续作为 P3 或独立迭代规划。

---

## 18. 验收标准

1. 输入合法 JSON DSL，可以生成格式正确的 Jenkinsfile。
2. 输入非法 JSON DSL，可以返回明确字段级错误。
3. 未注册 step 不允许生成 Jenkinsfile。
4. 生成 Jenkinsfile 缩进清晰、语法结构正确。
5. 支持至少以下 step：
   - echo
   - shell
   - bat
   - checkoutCode
   - mavenBuild
6. 支持 agent、parameters、environment、stages、post。
7. 后续新增 step 时，不需要修改主渲染流程，只需要新增 StepRenderer 并注册。
8. 不允许通过 DSL 注入任意 Groovy 脚本。
