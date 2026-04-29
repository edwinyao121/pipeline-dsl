# Phase 5 P2 Integration Rules

## DSL contract additions

- `pipeline.agent.type` supports `none` in addition to `any` and `label`.
- A normal stage may define a stage-level agent with the same shape as `pipeline.agent`.
- When `pipeline.agent.type` is `none`, every executable normal stage must define a stage-level agent.
- A one-level parallel stage uses `type: "parallel"` and `parallelStages`.
- `parallelStages` may contain only normal stages. Nested parallel is rejected.
- Parallel child stage names must be unique within the same `parallelStages` array.

## Save and read

- `POST /api/pipeline-dsl/save` accepts `id`, `user`, and `dsl`.
- A saved record stores the DSL JSON, generated Jenkinsfile, DSL version, creator/updater, timestamps, and Jenkins syntax validation status.
- Reading a saved DSL returns the stored record and migration metadata.
- `previewSaved(id, user)` reloads the saved DSL, revalidates it, and renders a fresh Jenkinsfile.

## Run

- `POST /api/pipeline-dsl/run` accepts `id` and `user`.
- Run reloads the saved DSL, revalidates DSL structure, checks permissions, renders a fresh Jenkinsfile, runs Jenkins syntax validation, and only then submits execution.
- Run returns Jenkins queue and build identifiers from the configured Jenkins client.

## Permissions

The API checks the caller before save, preview, and run for:

- `credentialId` in environment and step definitions.
- stage-level agent `label`.
- `kubeConfigId` used by `k8sDeploy`.
- execution permission before submitting a run.

Permission failures are business validation errors with `PERMISSION_DENIED`.

## version migration

Version migration is triggered when a saved DSL is read. The current automatic compatibility window supports `0.9` to `1.0`:

- textual `pipeline.agent` is converted to object form.
- missing stage `type` is set to `normal`.
- the original DSL is preserved as `originalDsl`.
- failed or unsupported migrations return business errors and do not overwrite the original data.

## Jenkins syntax validation

Jenkins syntax validation is provided by the injected `JenkinsClient`.

- Preview: timeout, auth, or unavailable responses become warnings and the local Jenkinsfile is still returned.
- Save: timeout, auth, unavailable, or syntax failure still allows saving, and the record is marked `INCOMPLETE` or `FAILED`.
- Run: syntax failure, timeout, auth failure, or Jenkins unavailable is fail-closed and no execution is submitted.
- Jenkins client exceptions are converted to business responses instead of uncaught server errors.
