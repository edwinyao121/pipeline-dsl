# Phase 4 P1 Extension Rules

Phase 4 keeps DSL version `1.0` and extends the validated/previewed surface with common release pipeline capabilities.

## Environment

`pipeline.environment[]` supports either a literal `value` or a Jenkins credential reference:

```json
{ "key": "DOCKER_TOKEN", "credentialId": "docker-token" }
```

The two fields are mutually exclusive. Rendering uses Jenkins Declarative Pipeline credentials syntax:

```groovy
DOCKER_TOKEN = credentials('docker-token')
```

## When

`stage.when` supports only two rule types:

- `{"type":"branch","pattern":"main"}` renders as `when { branch 'main' }`.
- `{"type":"environment","name":"DEPLOY_TARGET","value":"prod"}` renders as `when { environment name: 'DEPLOY_TARGET', value: 'prod' }`.

No Groovy expression or script-based condition is supported.

## P1 Steps

| Step | Required fields | Optional fields | Rendered Jenkins step |
|---|---|---|---|
| `npmBuild` | `script` | `packageManager`, `install` | `sh 'npm ci'`, `sh 'npm run build'` |
| `dockerBuild` | `image`, `context` | `dockerfile`, `tag` | `sh 'docker build ...'` |
| `dockerPush` | `image` | `tag`, `credentialId` | `sh 'docker push ...'` or `withDockerRegistry` |
| `archiveArtifacts` | `artifacts` | `fingerprint`, `allowEmptyArchive` | `archiveArtifacts ...` |
| `junitReport` | `testResults` | `allowEmptyResults` | `junit ...` |
| `manualApproval` | `message` | `submitter`, `timeoutMinutes` | `input ...`, optionally wrapped in `timeout` |
| `k8sDeploy` | `kubeConfigId`, `namespace`, `manifest`, `deployTarget` | `clusterContext` | `withCredentials([file(...)]) { sh 'kubectl ... apply -f ...' }` |

`deployTarget` must be one of `dev`, `test`, `staging`, or `prod`.

## Business Warnings And Errors

- `dockerPush` before any earlier `dockerBuild` produces `BEST_PRACTICE_WARNING`.
- Branch keywords `main`, `master`, and `release*` produce `BEST_PRACTICE_WARNING`.
- Production-like stage names and Kubernetes namespaces produce `BEST_PRACTICE_WARNING`.
- `k8sDeploy` with explicit `deployTarget=prod` requires a `manualApproval` step in an earlier stage or the same stage. Missing approval produces `PROD_DEPLOY_REQUIRES_APPROVAL`.

Production-like wording is never inferred as an error. Only explicit `deployTarget=prod` can block preview.
