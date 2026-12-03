# Document Workflow Test Harness

[![CI](https://github.com/kizito32/document-workflow-test-harness/actions/workflows/ci.yml/badge.svg)](https://github.com/kizito32/document-workflow-test-harness/actions/workflows/ci.yml)

A small, self-contained **document processing pipeline** and the **end-to-end test harness** that verifies it.

Documents arrive over **REST or SOAP**, move asynchronously through `RECEIVED → VALIDATED → CONVERTED → ARCHIVED`, and are handed to a simulated **downstream filing system**. The tests don't just check the response to a request. They follow each document through its steps and confirm the data actually arrived downstream, intact. Failures can be injected at any step, so the negative paths are tested too.

I built this to show how I approach API-level test automation: black-box tests against real endpoints, polling for asynchronous outcomes, and checking downstream effects instead of trusting a `200 OK`.

> All data here is made up, and the pipeline is a stand-in for a real integration landscape.

## What's in it

| Layer | What it does |
|---|---|
| **Application** (Spring Boot 3, Java 17) | REST API, a small SOAP 1.1 endpoint, an async pipeline, an in-memory downstream archive, fault injection, and a status web page |
| **API tests** ([Karate](https://github.com/karatelabs/karate)) | REST and SOAP flows, downstream verification, input validation, failure injection |
| **UI tests** ([Playwright for Java](https://playwright.dev/java/)) | Submits documents through the status page and checks what a user sees |
| **CI** (GitHub Actions) | Runs everything on every push, then runs the same Karate suite against the Docker container |

```mermaid
flowchart LR
    C1[REST client] --> API
    C2[SOAP client] --> API
    UI[Status page] --> API
    subgraph App[Spring Boot app]
        API[Intake: /api and /soap] --> P[Async pipeline]
        P -->|RECEIVED, VALIDATED, CONVERTED| H[(History)]
        P -->|ARCHIVED| D[Downstream archive]
        F[Fault injection] -.-> P
    end
    T[Karate + Playwright] -->|submit, poll, verify| API
    T -->|confirm arrival| D
```

## Run it

You need **Java 17** and **Maven**. Docker is optional.

```bash
mvn spring-boot:run          # http://localhost:8080
```

or with Docker:

```bash
docker compose up --build    # http://localhost:8080
```

Open http://localhost:8080 to submit a document and watch it move through the pipeline.

### Try it from the command line

```bash
# Submit over REST (returns 202 straight away, processing continues in the background)
curl -s -X POST localhost:8080/api/documents \
  -H 'Content-Type: application/json' \
  -d '{"title":"Invoice 1","type":"INVOICE","content":"Invoice 1: total 100.00"}'

# Follow it
curl -s localhost:8080/api/documents/<id>

# Check it arrived downstream
curl -s localhost:8080/downstream/archive/<id>
```

```bash
# Submit over SOAP
curl -s -X POST localhost:8080/soap/documents -H 'Content-Type: text/xml' -d '
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
  <soapenv:Body>
    <SubmitDocumentRequest>
      <title>SOAP Invoice</title><type>INVOICE</type><content>Submitted over SOAP, total 50.00</content>
    </SubmitDocumentRequest>
  </soapenv:Body>
</soapenv:Envelope>'
```

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/documents` | Submit a document (`202 Accepted`) |
| `GET` | `/api/documents` | List documents, newest first |
| `GET` | `/api/documents/{id}` | One document with its status and history |
| `GET` | `/api/documents/{id}/history` | Step-by-step history |
| `POST` | `/soap/documents` | SOAP: `SubmitDocumentRequest`, `GetDocumentStatusRequest` |
| `GET` | `/downstream/archive/{id}` | What the downstream system received |
| `POST` | `/admin/faults/{VALIDATE\|CONVERT\|ARCHIVE}` | Inject a failure at a step |
| `DELETE` | `/admin/faults` | Clear injected failures |
| `POST` | `/admin/reset` | Clear documents, archive and faults |
| `GET` | `/actuator/health` | Health check |

**Pipeline rules:** `title`, `type` (`INVOICE`, `CONTRACT`, `RECEIPT`) and `content` are required. Content shorter than 10 characters is `REJECTED` during validation. Anything that fails is recorded in the history and never reaches the downstream archive.

## Run the tests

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

Karate reports are written to `target/karate-reports/karate-summary.html`.

To run the Karate suite against a deployed instance instead of the embedded one:

```bash
mvn test -Dtest=ExternalKarateTest -Dharness.external.url=http://localhost:8080
```

### What the tests cover

| Feature file | What it checks |
|---|---|
| `rest-document-lifecycle` | Submit, poll to `ARCHIVED`, exact step history, independent SHA-256 checksum match, downstream record, rejection of short content, ordering, 404s |
| `rest-validation` | Each invalid payload gets a `400` with a specific message, and nothing is stored |
| `soap-intake` | Submit and track over SOAP, cross-channel visibility via REST, SOAP faults for bad input, malformed XML |
| `failure-injection` | A failure at each step fails the document with the right message, keeps it out of the archive, preserves the earlier history, and the pipeline recovers once the fault is cleared |
| `StatusPageUiTest` | In a real browser: submit a document and watch it reach `ARCHIVED`, see validation messages, see an injected failure |

### See a test catch a failure

Break the filing step on purpose and watch the harness notice:

```bash
curl -X POST localhost:8080/admin/faults/ARCHIVE
```

A document submitted now ends as `FAILED` with the history `RECEIVED → VALIDATED → CONVERTED → FAILED`. The REST response was fine and the pipeline looked healthy up to the last step, but the downstream archive has no record of it. The `failure-injection` feature asserts exactly this, and the downstream check in the lifecycle feature fails if the archive step is broken.

## Design notes

- **Asynchronous by design.** Submission returns `202` and the pipeline runs on a worker thread, so the tests poll with Karate's `retry until` instead of sleeping for a fixed time.
- **Independent verification.** The checksum the tests expect is computed in the test code, not read back from the application.
- **Failure injection is part of the product.** Negative paths are tested the same way as the happy path, using deliberate faults instead of mocks.
- **Same suite, two targets.** One set of features runs in-process in `mvn verify` and against the real Docker image in CI.
- **Deliberate simplifications.** State is in memory. The SOAP endpoint is a SOAP 1.1 envelope handler without a WSDL. The "downstream system" lives in the same process, behind its own `/downstream` API.

## Project layout

```
src/main/java/...           application: model, service (pipeline, archive, faults), web (REST, SOAP, admin)
src/main/resources/static   status page
src/test/resources/features Karate features
src/test/resources/common   reusable Karate steps (reset, submit-and-wait)
src/test/java/...           JUnit runners for Karate, Playwright UI tests
.github/workflows/ci.yml    build, test, Docker smoke test
```

## License

[MIT](LICENSE)
