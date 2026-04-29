# Phase 2 Jenkinsfile Renderer Rules

## Scope

Phase 2 renders a validated DSL 1.0 model to a Jenkins Declarative Pipeline Jenkinsfile.
The renderer does not parse JSON and does not repeat business validation. The normal
entry path remains:

1. `DslParser` parses JSON and runs `DslValidator`.
2. Caller checks `DslParseResult.getValidationResult().isValid()`.
3. Caller passes the validated `DslModel` to `JenkinsfileRenderer`.

## Output Format

- Indentation is two spaces.
- Line endings are LF.
- The rendered Jenkinsfile always ends with one final newline.
- Pipeline top-level blocks are emitted in this order:
  `agent`, `parameters`, `environment`, `stages`, `post`.
- One blank line separates pipeline top-level blocks.
- One blank line separates sibling stages inside `stages`.
- No other blank lines are inserted.

## String Rules

Plain DSL strings render as Groovy single-quoted strings. The renderer escapes
backslash, single quote, carriage return, and newline.

Strings containing a controlled Jenkins variable reference render as Groovy
double-quoted strings so Jenkins interpolation remains active. The validator is
responsible for limiting variable references to the DSL contract allowlist:

- `${params.NAME}`
- `${env.NAME}`
- `${BUILD_NUMBER}`

The renderer escapes backslash, double quote, carriage return, and newline in
double-quoted strings. It does not emit arbitrary Groovy supplied by DSL input.

## P0 Mapping

| DSL field | Jenkinsfile output |
|---|---|
| `agent.type=any` | `agent any` |
| `agent.type=label` | `agent { label '...' }` |
| `parameters[].type=string` | `string(name: ..., defaultValue: ..., description: ...)` |
| `parameters[].type=choice` | `choice(name: ..., choices: [...], description: ...)` |
| `parameters[].type=boolean` | `booleanParam(name: ..., defaultValue: ..., description: ...)` |
| `environment[]` | `KEY = 'value'` or `KEY = "value ${env.X}"` |
| `environment[].credentialId` | `KEY = credentials('credential-id')` |
| `stage.when.type=branch` | `when { branch 'main' }` |
| `stage.when.type=environment` | `when { environment name: 'DEPLOY_TARGET', value: 'prod' }` |
| `echo` | `echo ...` |
| `shell` | `sh ...` |
| `bat` | `bat ...` |
| `checkoutCode` | Jenkins `git` step with `branch`, optional `credentialsId`, and `url` |
| `mavenBuild` | `sh 'mvn ...'`, optionally wrapped in whitelisted `withEnv` tool setup |
| `npmBuild` | optional package install, then `sh 'npm run ...'` |
| `dockerBuild` | `sh 'docker build ...'` |
| `dockerPush` | `sh 'docker push ...'`, optionally wrapped in `withDockerRegistry` |
| `archiveArtifacts` | Jenkins `archiveArtifacts` step |
| `junitReport` | Jenkins `junit` step |
| `manualApproval` | Jenkins `input`, optionally wrapped in `timeout` |
| `k8sDeploy` | file credential binding plus `kubectl ... apply -f ...` |

## Step Extension Boundary

`JenkinsfileRenderer` delegates all step output to `StepRendererRegistry`.
Adding a new step renderer should register a `StepRenderer` for the new step type
without changing the pipeline, stage, or post rendering flow.

Validation remains a separate boundary: a new step must still be added to the DSL
contract and validator before it is accepted as a normal preview input.

## Snapshot Coverage

Phase 2 tests cover:

- Minimal pipeline snapshot.
- Java Maven pipeline snapshot.
- P0/P1 step output for `echo`, `shell`, `bat`, `checkoutCode`, `mavenBuild`, `npmBuild`, `dockerBuild`, `dockerPush`, `archiveArtifacts`, `junitReport`, `manualApproval`, and `k8sDeploy`.
- String escaping and controlled variable interpolation.
- Stable repeated rendering with LF line endings and a final newline.
