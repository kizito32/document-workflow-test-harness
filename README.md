# Document Workflow Test Harness

[![CI](https://github.com/kizito32/document-workflow-test-harness/actions/workflows/ci.yml/badge.svg)](https://github.com/kizito32/document-workflow-test-harness/actions/workflows/ci.yml)
![Java 17](https://img.shields.io/badge/Java-17-blue)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6db33f)
![Karate](https://img.shields.io/badge/API%20tests-Karate-orange)
![Playwright](https://img.shields.io/badge/UI%20tests-Playwright-2ead33)
![License: MIT](https://img.shields.io/badge/License-MIT-lightgrey)

A small, self-contained **document processing pipeline** and the **end-to-end test harness** that verifies it.

Documents arrive over **REST or SOAP**, move asynchronously through `RECEIVED → VALIDATED → CONVERTED → ARCHIVED`, and are handed to a simulated **downstream filing system**. The tests don't stop at the response to a request. They follow each document through its steps and confirm the data actually arrived downstream, intact. Failures can be injected at any step, so the negative paths are tested as seriously as the happy path.

![The status page after four documents have been processed: two archived, one rejected, one failed](docs/screenshots/02-pipeline-overview.png)

> All data in this project is made up. The pipeline is a stand-in for a realistic multi-system integration, built to show how I approach API-level test automation.

## Contents

- [What this demonstrates](#what-this-demonstrates)
- [How it works](#how-it-works)
- [Quick start](#quick-start)
- [Try it](#try-it)
- [API reference](#api-reference)
- [Failure injection](#failure-injection)
- [Testing](#testing)
- [Continuous integration](#continuous-integration)
- [Configuration](#configuration)
- [Project layout](#project-layout)
- [Design decisions and limitations](#design-decisions-and-limitations)
- [Troubleshooting](#troubleshooting)
- [Ideas for next steps](#ideas-for-next-steps)

## What this demonstrates

| Skill | Where to look |
|---|---|
| Testing **asynchronous** systems without fixed sleeps | Karate `retry until` in [`submit-and-wait.feature`](src/test/resources/common/submit-and-wait.feature) |
| **Verifying downstream effects**, not just responses | The lifecycle feature checks the archive record and an independently computed SHA-256 |
| **REST and SOAP** API testing | [`rest-*.feature`](src/test/resources/features) and [`soap-intake.feature`](src/test/resources/features/soap-intake.feature) |
| **Negative-path testing** with deliberate fault injection | [`failure-injection.feature`](src/test/resources/features/failure-injection.feature) |
| **UI testing** in a real browser | [`StatusPageUiTest`](src/test/java/io/github/kizito32/harness/StatusPageUiTest.java) (Playwright for Java) |
| **Test design**: reusable steps, data-driven scenarios, isolated state | [`common/`](src/test/resources/common), Scenario Outlines, reset before every scenario |
| **CI/CD** with Docker | [`ci.yml`](.github/workflows/ci.yml) runs the suite in-process and against the container |
| **Spring Boot** service design | Validation, async processing, error handling, health checks |

## How it works

```mermaid
flowchart LR
    C1[REST client] --> API
    C2[SOAP client] --> API
    UI[Status page] --> API
    subgraph App[Spring Boot app]
        API[Intake: /api and /soap] --> P[Async pipeline]
        P -->|every transition| H[(Document history)]
        P -->|ARCHIVED| D[Downstream archive]
        F[Fault injection] -.-> P
    end
    T[Karate + Playwright] -->|submit, poll, verify| API
    T -->|confirm arrival| D
```

### Document lifecycle

Submission returns straight away with `202 Accepted`. A worker thread then moves the document through the steps, pausing briefly between them, and records every transition in the document's history.

```mermaid
stateDiagram-v2
    [*] --> RECEIVED
    RECEIVED --> VALIDATED: content OK
    RECEIVED --> REJECTED: content too short
    RECEIVED --> FAILED: VALIDATE fault
    VALIDATED --> CONVERTED: converted to PDF/A
    VALIDATED --> FAILED: CONVERT fault
    CONVERTED --> ARCHIVED: filed downstream
    CONVERTED --> FAILED: ARCHIVE fault
    ARCHIVED --> [*]
    REJECTED --> [*]
    FAILED --> [*]
```

### What a test does

```mermaid
sequenceDiagram
    participant T as Karate test
    participant A as Application
    participant D as Downstream archive
    T->>A: POST /api/documents
    A-->>T: 202 Accepted (status RECEIVED)
    loop until a terminal status
        T->>A: GET /api/documents/{id}
        A-->>T: current status and history
    end
    T->>T: assert ARCHIVED and exact step history
    T->>D: GET /downstream/archive/{id}
    D-->>T: checksum, format, filing reference
    T->>T: assert checksum equals one computed independently
```

## Quick start

You need **Java 17** and **Maven**. Docker is optional.

```bash
mvn spring-boot:run          # http://localhost:8080
```

or with Docker:

```bash
docker compose up --build    # http://localhost:8080
```

Open http://localhost:8080 to use the status page.

![The status page, ready for a first document](docs/screenshots/01-status-page.png)

The page is a small dashboard on top of the same REST API the tests use:

- **Live summary cards** count total, archived, in-progress and rejected-or-failed documents.
- **A stepper per document** shows each step as it happens (a spinner on the active step), with timestamps, the PDF/A format, a short checksum and the total processing time.
- **Filters** narrow the list to in-progress, archived or needs-attention documents.
- **Sample chips** fill the form with an invoice, a contract, or a deliberately too-short document.
- **"Break it on purpose"** toggles an injected failure at `VALIDATE`, `CONVERT` or `ARCHIVE`, and **Reset demo** clears everything.
- **A health pill** in the header shows whether the API is up.

It also works on a phone, where the stepper turns vertical:

<img src="docs/screenshots/05-mobile.png" alt="The status page on a phone, with documents shown as vertical steppers" width="320">

## Try it

All of the output below was captured from the running container in CI.

### Submit a document over REST

```bash
curl -i -X POST localhost:8080/api/documents \
  -H 'Content-Type: application/json' \
  -d '{"title":"Invoice 1","type":"INVOICE","content":"Invoice 1: total 100.00"}'
```

```http
HTTP/1.1 202
Location: /api/documents/e9f49dc3-a146-406c-ad41-fbf943658c5c
Content-Type: application/json

{"id":"e9f49dc3-a146-406c-ad41-fbf943658c5c","title":"Invoice 1","type":"INVOICE","checksum":"c0439b9e…cdae6","createdAt":"2026-12-03T08:52:19.155341402Z","history":[{"status":"RECEIVED","message":"Document received","timestamp":"2026-12-03T08:52:19.155544886Z"}],"status":"RECEIVED","convertedFormat":null}
```

### Follow it through the pipeline

```bash
curl localhost:8080/api/documents/e9f49dc3-a146-406c-ad41-fbf943658c5c
```

```json
{
    "id": "e9f49dc3-a146-406c-ad41-fbf943658c5c",
    "title": "Invoice 1",
    "type": "INVOICE",
    "checksum": "c0439b9e4f921b2261932cdc4a020bff520ce8ef9b96a8cdb9e06782dd9cdae6",
    "createdAt": "2026-12-03T08:52:19.155341402Z",
    "history": [
        { "status": "RECEIVED",  "message": "Document received",   "timestamp": "2026-12-03T08:52:19.155544886Z" },
        { "status": "VALIDATED", "message": "Validation passed",   "timestamp": "2026-12-03T08:52:19.306175537Z" },
        { "status": "CONVERTED", "message": "Converted to PDF/A",  "timestamp": "2026-12-03T08:52:19.456308630Z" },
        { "status": "ARCHIVED",  "message": "Filed as FIL-000001", "timestamp": "2026-12-03T08:52:19.607011970Z" }
    ],
    "status": "ARCHIVED",
    "convertedFormat": "PDF/A"
}
```

### Confirm it arrived downstream

```bash
curl localhost:8080/downstream/archive/e9f49dc3-a146-406c-ad41-fbf943658c5c
```

```json
{
    "documentId": "e9f49dc3-a146-406c-ad41-fbf943658c5c",
    "checksum": "c0439b9e4f921b2261932cdc4a020bff520ce8ef9b96a8cdb9e06782dd9cdae6",
    "format": "PDF/A",
    "filingReference": "FIL-000001",
    "archivedAt": "2026-12-03T08:52:19.606812222Z"
}
```

The checksum is the SHA-256 of the submitted content, so the same value appearing on both sides shows the document was not altered on the way.

### Bad input gets a clear error

```bash
curl -i -X POST localhost:8080/api/documents -H 'Content-Type: application/json' \
  -d '{"title":"","type":"INVOICE","content":"x"}'
```

```http
HTTP/1.1 400
Content-Type: application/json

{"errors":[{"message":"title must not be blank","field":"title"}]}
```

The status page shows the same message:

![A validation message shown on the status page](docs/screenshots/03-validation-error.png)

### Submit over SOAP

```bash
curl -X POST localhost:8080/soap/documents -H 'Content-Type: text/xml' -d '
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
  <soapenv:Body>
    <SubmitDocumentRequest>
      <title>SOAP Invoice</title>
      <type>INVOICE</type>
      <content>Submitted over SOAP, total 50.00</content>
    </SubmitDocumentRequest>
  </soapenv:Body>
</soapenv:Envelope>'
```

```xml
<?xml version="1.0" encoding="UTF-8"?><soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"><soapenv:Body><SubmitDocumentResponse><documentId>f0dce357-d2e1-495d-86a3-d18d1d2490dc</documentId><status>RECEIVED</status></SubmitDocumentResponse></soapenv:Body></soapenv:Envelope>
```

A bad request (here an unknown document type) returns a SOAP fault with HTTP 500, as SOAP 1.1 specifies:

```xml
<soapenv:Fault><faultcode>soapenv:Client</faultcode><faultstring>Unknown document type: LETTER</faultstring></soapenv:Fault>
```

## API reference

### REST

| Method | Path | Success | Errors | Purpose |
|---|---|---|---|---|
| `POST` | `/api/documents` | `202` + `Location` header | `400` | Submit a document |
| `GET` | `/api/documents` | `200` | | List documents, newest first |
| `GET` | `/api/documents/{id}` | `200` | `404` | One document with status and history |
| `GET` | `/api/documents/{id}/history` | `200` | `404` | Step-by-step history |
| `GET` | `/downstream/archive` | `200` | | Everything the downstream system holds |
| `GET` | `/downstream/archive/{id}` | `200` | `404` | What the downstream system received for one document |
| `GET` | `/actuator/health` | `200` | | Health check |

**Request body** (`POST /api/documents`)

| Field | Type | Rules |
|---|---|---|
| `title` | string | Required, not blank, at most 120 characters |
| `type` | string | Required: `INVOICE`, `CONTRACT` or `RECEIPT` |
| `content` | string | Required, not blank |

Validation errors return `400` with `{"errors":[{"field":"…","message":"…"}]}`. An unrecognised `type` or malformed JSON returns `400` with a message under the field `body`.

### SOAP

`POST /soap/documents` with a SOAP 1.1 envelope (`Content-Type: text/xml`).

| Operation | Request elements | Response |
|---|---|---|
| `SubmitDocumentRequest` | `title`, `type` (case-insensitive), `content` | `SubmitDocumentResponse` with `documentId` and `status` |
| `GetDocumentStatusRequest` | `documentId` | `GetDocumentStatusResponse` with `documentId` and `status` |

Invalid input, unknown operations, unknown ids and malformed XML all return a `soapenv:Fault` with code `soapenv:Client` and HTTP 500. DOCTYPE declarations are rejected to rule out XXE attacks.

### Test controls

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/admin/faults/{VALIDATE\|CONVERT\|ARCHIVE}` | Make that step fail for subsequent documents |
| `DELETE` | `/admin/faults/{VALIDATE\|CONVERT\|ARCHIVE}` | Clear one injected failure, leaving any others active |
| `GET` | `/admin/faults` | List active faults |
| `DELETE` | `/admin/faults` | Clear all faults |
| `POST` | `/admin/reset` | Clear documents, the downstream archive and all faults |

> These endpoints exist so tests can set up conditions. A real service would not expose them in production.

### Pipeline rules

- A document is `REJECTED` during validation if its content is shorter than 10 characters.
- Conversion records the format as `PDF/A`.
- Archiving gives the document a filing reference such as `FIL-000001` and stores it downstream.
- Anything that fails is recorded in the history and never reaches the downstream archive.

## Failure injection

Break the filing step on purpose and watch the harness notice:

```bash
curl -X POST localhost:8080/admin/faults/ARCHIVE
curl -X POST localhost:8080/api/documents -H 'Content-Type: application/json' \
  -d '{"title":"Doomed","type":"CONTRACT","content":"Cannot be filed right now"}'
```

The submission is accepted and the first two steps succeed. The history then ends like this:

```json
"history": [
    { "status": "RECEIVED",  "message": "Document received" },
    { "status": "VALIDATED", "message": "Validation passed" },
    { "status": "CONVERTED", "message": "Converted to PDF/A" },
    { "status": "FAILED",    "message": "Fault injected at step ARCHIVE" }
],
"status": "FAILED"
```

and the downstream lookup returns `404`: the pipeline looked healthy right up to the last step, but the archive has no record of the document. That gap is what a test checking only the first response would miss, and what [`failure-injection.feature`](src/test/resources/features/failure-injection.feature) asserts. The failed document is also visible on the status page (the red `FAILED` badge and stepper in the first overview screenshot), and you can trigger the same failure from the "Break it on purpose" card instead of curl.

## Testing

### Strategy

The tests treat the application as a black box and talk to it over HTTP, the way a real client would.

- **Asynchronous behaviour is polled, not slept.** Each scenario submits a document and uses Karate's `retry until` to wait for a terminal status, so the tests are quick when the system is quick and tolerant when it's slow.
- **Downstream effects are verified.** A test passes only when the document reached the archive with the right checksum, format and filing reference.
- **Expected values are independent.** The SHA-256 the tests expect is computed in test code ([`HarnessUtils`](src/test/java/io/github/kizito32/harness/HarnessUtils.java)), not read back from the application.
- **Every scenario starts clean.** Each feature resets documents, the archive and faults first, so scenarios don't depend on each other or on execution order.
- **Negative paths are first-class.** Validation errors, rejections, SOAP faults and injected failures each have their own scenarios.
- **One suite, two targets.** The same features run in-process during `mvn verify` and against the real Docker image in CI.

### Run the tests

```bash
mvn verify
```

The Playwright browser needs a one-time install:

```bash
mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java \
  -Dexec.mainClass=com.microsoft.playwright.CLI \
  -Dexec.classpathScope=test \
  -Dexec.args="install --with-deps chromium"
```

Run only the Karate suite against an instance that's already running (for example the Docker container):

```bash
mvn test -Dtest=ExternalKarateTest -Dharness.external.url=http://localhost:8080
```

### Reports

Karate writes an HTML report to `target/karate-reports/karate-summary.html`. CI uploads it as an artifact on every run.

![Karate summary report: 4 features, 27 scenarios, all passing](docs/screenshots/04-karate-report.png)

### What's covered

**27 Karate scenarios** across four features, plus **5 Playwright UI tests**.

| Feature | Scenarios | What it checks |
|---|---|---|
| [`rest-document-lifecycle`](src/test/resources/features/rest-document-lifecycle.feature) | 6 | `202` on submit, polling to `ARCHIVED`, the exact step history, the independent checksum, the downstream record, the history endpoint, rejection of short content, newest-first ordering, `404`s |
| [`rest-validation`](src/test/resources/features/rest-validation.feature) | 7 | Five invalid payloads (blank or missing title, missing type, blank content, unknown type) each get a `400` with a specific message, an over-long title is rejected, and nothing is stored after a failed validation |
| [`soap-intake`](src/test/resources/features/soap-intake.feature) | 7 | Submit and track over SOAP then confirm downstream, cross-channel visibility through REST, four SOAP-fault cases, malformed XML |
| [`failure-injection`](src/test/resources/features/failure-injection.feature) | 7 | A failure at each of the three steps fails the document with the right message and keeps it out of the archive, earlier history is preserved, recovery once the fault is cleared, clearing one fault leaves others active, unknown fault step rejected |

| UI test | What it checks |
|---|---|
| `submittedDocumentIsTrackedThroughEveryStep` | A document submitted through the page reaches `ARCHIVED`, with all four history entries and the filing reference |
| `invalidSubmissionShowsTheValidationMessageAndAddsNothing` | The validation message appears and no document is added |
| `injectedFailureIsVisibleOnThePage` | An injected `ARCHIVE` failure shows as `FAILED` with the right message |
| `summaryCardsAndFiltersReflectTheDocuments` | The summary counts update and the "Needs attention" filter shows only the rejected document |
| `failureToggleInjectsAndClearsAFault` | The "Fail at ARCHIVE" toggle makes a document fail, and clearing it lets the next one succeed |

### Writing a new scenario

Reusable steps live in [`src/test/resources/common`](src/test/resources/common):

```gherkin
Scenario: A purchase order is archived
  * def result = call read('classpath:common/submit-and-wait.feature') { title: 'PO 1001', type: 'CONTRACT', content: 'Purchase order for 10 licences' }
  * match result.doc.status == 'ARCHIVED'
```

`submit-and-wait` submits the document, polls until it finishes and returns `id` and `doc`. Start each feature with `call read('classpath:common/reset.feature')`.

### Regenerating the screenshots

The images in this README come from a Playwright test that drives the real UI. It's skipped in normal builds:

```bash
mvn verify
mvn test -Dtest=ScreenshotsTest -Dharness.screenshots.dir=docs/screenshots
```

## Continuous integration

[`ci.yml`](.github/workflows/ci.yml) runs on every push and pull request.

| Job | What it does |
|---|---|
| **Build and test** | Installs Java 17 and the Playwright browser, runs `mvn verify` (Karate in-process and the Playwright tests), captures screenshots, and uploads the Karate and Surefire reports |
| **Docker image + Karate against the container** | Builds the image, starts it with Docker Compose, waits for `/actuator/health`, runs a smoke test of sample requests, then runs the full Karate suite against the container |

## Configuration

| Setting | Environment variable | Default | Purpose |
|---|---|---|---|
| Server port | `PORT` | `8080` | HTTP port |
| Delay between pipeline steps | `HARNESS_STEP_DELAY_MS` | `150` | Slows the pipeline so documents visibly move through the steps. Tests use shorter delays |

## Project layout

```
src/main/java/io/github/kizito32/harness/
    model/        DocumentRecord, statuses, request and history types
    service/      PipelineService, DownstreamArchive, FaultRegistry, DocumentRepository
    web/          REST, SOAP, downstream and admin controllers, error handling
src/main/resources/static/    the status page (index.html) and its self-hosted font
src/test/java/…               Karate runners, Playwright tests, helpers
src/test/resources/features/  Karate features
src/test/resources/common/    reusable Karate steps (reset, submit-and-wait)
docs/screenshots/             images used in this README
.github/workflows/ci.yml      CI pipeline
Dockerfile, docker-compose.yml
```

## Design decisions and limitations

- **Asynchronous by design.** Returning `202` and processing on a worker thread is what makes the testing interesting: a test has to wait for, and then verify, an outcome.
- **The "downstream system" lives in the same process.** It's kept behind its own `/downstream` API so tests treat it as a separate system. In a real setup it would be an independent service.
- **State is in memory.** Restarting the application clears everything. That keeps the project easy to run and reset.
- **SOAP is deliberately small.** It's a SOAP 1.1 envelope handler with two operations and no WSDL, enough to exercise SOAP-style testing without a code-generation toolchain.
- **Fault injection is global.** An injected fault applies to every document until cleared, which is why the feature files run serially and reset state between scenarios.
- **Admin endpoints are unauthenticated.** They exist for tests only and would not ship to production.

## Troubleshooting

| Symptom | Likely cause and fix |
|---|---|
| Playwright tests fail with "Executable doesn't exist" | The browser isn't installed. Run the one-time install command in [Run the tests](#run-the-tests) |
| Karate scenarios time out waiting for `ARCHIVED` | The pipeline is slow or a fault is still active. Call `POST /admin/reset` and try again |
| `ExternalKarateTest` is skipped | It only runs when `-Dharness.external.url=…` is set |
| Port 8080 is already in use | Set `PORT` (for example `PORT=9090 mvn spring-boot:run`) |
| `docker compose up` can't reach the app | Wait for `http://localhost:8080/actuator/health` to report `UP` |

## Ideas for next steps

- Replace the in-process downstream with a separate service in Docker Compose
- Persist state in a database and test restart behaviour
- Add a WSDL and contract tests for the SOAP interface
- Add performance checks (for example Karate with Gatling) to see how the pipeline behaves under load
- Publish the Karate HTML report from CI to GitHub Pages

## License

[MIT](LICENSE)

### Credits

- The status page's visual style is inspired by the [Positivus landing page design](https://www.figma.com/design/geM3Bqo60PiHpc4P1pXmR6/Positivus-Landing-Page-Design--Community-) (Figma Community). The layout, code and illustration here are my own.
- Typeface: [Space Grotesk](https://github.com/floriankarsten/space-grotesk), self-hosted under the SIL Open Font License (see [`fonts/OFL.txt`](src/main/resources/static/fonts/OFL.txt)).
