# Phase 3 API Rules

Phase 3 exposes the minimal API needed by frontend or caller integration. It does
not save DSL documents and does not execute Jenkins jobs.

## Endpoints

### POST /api/pipeline-dsl/validate

Request headers:

- `Content-Type: application/json`

Request body:

```json
{
  "dsl": {}
}
```

Response body:

```json
{
  "success": true,
  "valid": true,
  "errors": [],
  "warnings": [],
  "jenkinsfile": null
}
```

`validate` only parses the request and validates the DSL. It never generates a
Jenkinsfile.

### POST /api/pipeline-dsl/preview

Request headers:

- `Content-Type: application/json`

Request body:

```json
{
  "dsl": {}
}
```

Successful response body:

```json
{
  "success": true,
  "valid": true,
  "errors": [],
  "warnings": [],
  "jenkinsfile": "pipeline {\n  agent any\n}\n"
}
```

`preview` validates first. If validation returns any error, `preview` returns the
same field-level errors and leaves `jenkinsfile` null. Warning-only DSL can still
return a Jenkinsfile with the warnings included.

## Status Codes

| Status | Meaning |
|---|---|
| 200 | Request was handled. Validation failures are returned as `errors` with `valid=false`. |
| 400 | Request format is invalid, including bad JSON, empty body, unsupported content type, missing `dsl`, or request limit failures. |
| 500 | Unexpected validation, model conversion, or rendering failure. |

## Response Fields

| Field | Meaning |
|---|---|
| `success` | `true` when the API handled the request without request-format or server errors. |
| `valid` | `true` when the DSL has no validation errors. |
| `errors` | Field-level blocking issues. Each item has `path`, `code`, `message`, and `severity`. |
| `warnings` | Non-blocking field-level issues. Each item has `path`, `code`, `message`, and `severity`. |
| `jenkinsfile` | Preview output for valid DSL, otherwise null. |

## Request Limits

- Request body size: 1 MB.
- Single pipeline maximum stage count: 50.
- Single stage maximum step count: 20.

Limit failures return HTTP 400 with `success=false`, `valid=false`, and a
field-level error using `REQUEST_TOO_LARGE` or `REQUEST_LIMIT_EXCEEDED`.

## Typical Error Examples

Unsupported content type:

```json
{
  "success": false,
  "valid": false,
  "errors": [
    {
      "path": "request.contentType",
      "code": "UNSUPPORTED_CONTENT_TYPE",
      "message": "Content-Type must be application/json.",
      "severity": "error"
    }
  ],
  "warnings": [],
  "jenkinsfile": null
}
```

Invalid DSL:

```json
{
  "success": true,
  "valid": false,
  "errors": [
    {
      "path": "pipeline.stages[0].steps[0].message",
      "code": "REQUIRED",
      "message": "message is required.",
      "severity": "error"
    }
  ],
  "warnings": [],
  "jenkinsfile": null
}
```

Warning-only preview:

```json
{
  "success": true,
  "valid": true,
  "errors": [],
  "warnings": [
    {
      "path": "pipeline.stages[0].name",
      "code": "BEST_PRACTICE_WARNING",
      "message": "production-like wording should be reviewed before execution.",
      "severity": "warning"
    }
  ],
  "jenkinsfile": "pipeline { ... }\n"
}
```
