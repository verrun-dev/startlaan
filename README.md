# Startlån

A fictional Norwegian municipal loan service for trying [Verified Run](https://github.com/verrun-dev/verrun) on a codebase with real module boundaries, asynchronous delivery and a database. Follow one household from an unfinished application to a conversation with a municipal case officer.

**Local demo only.** Use the supplied identities and fictional documents. Anyone with local access can switch roles. The application has no government affiliation, connects to no public registers and makes no loan decisions.

[Try the demo](#try-the-demo) · [Architecture and messages](docs/architecture.md) · [OpenAPI](frontend/openapi/startlaan.yaml) · [Five coding exercises](#try-verified-run)

## Try the demo

Start Docker Desktop with a recent Compose release (2.24.4 or later). Docker builds the demo with JDK 21, Maven and Node.js 22. No local build tools are required to run the full stack.

```sh
git clone https://github.com/verrun-dev/startlaan.git
cd startlaan
./start.sh
```

The first run downloads the build images and dependencies. One command starts React, the applicant API, the case API, the simulated contact register, PostgreSQL and Kafka. The browser uses a single origin. You can also run `docker compose up -d --build --wait` directly.

| Open | Try |
| --- | --- |
| [Resident portal](http://127.0.0.1:8090/#portal) | Choose **English** or **Norsk**, select **Bergen**, and sign in as **Ida Solberg**. Start a new application and select **Fill in example**. |
| [Case desk](http://127.0.0.1:8090/) | A fresh session starts in Trondheim. Switch profiles in the header, or open the matching case desk from the portal. The officer interface is in Norwegian. |
| [API contract](http://127.0.0.1:8090/openapi/startlaan.yaml) | Inspect the YAML used to generate the TypeScript client types during every Maven build. |

1. Enter the household and financial details. Choose **Save and close**, reload the page and continue on the same step. Switch languages without losing your work.
2. Add a fictional note and optionally up to three test images, PNG or JPEG, at most 1 MiB each. Review and submit. The receipt progresses from **Application sent** to **Application registered** after Kafka delivery and database commit.
3. Open the case and select **Switch to caseworker**. Select **Start behandling**, then **Spør søker** to ask a question. **Internt notat** records a staff-only note.
4. Switch back to the applicant and reply. Check the journal as the officer and try switching municipalities. A Trondheim officer cannot open the Bergen case.

The session is shared by tabs in the same browser profile. For two independent users, open a private window or another browser. Changing the language only translates interface text. Free text and messages keep their original wording.

Stop with `./start.sh stop`. Docker volumes keep cases, drafts and messages. To follow the services, run `docker compose logs -f portal sak`.

## Debug in IntelliJ IDEA

Open the root `pom.xml` as one Maven project, select JDK 21 as project SDK and let IntelliJ import the modules. Run a command below **before** clicking the matching Debug configuration. The scripts change which service handles the requests while the browser URLs stay the same.

| Run from the repository root | Debug configuration in IntelliJ | Docker runs |
| --- | --- | --- |
| `./start.sh` | None | All six services |
| `./start.sh sak` | **Startlån – Saksbehandling** on 8093 | Everything except the case API and Kafka consumer |
| `./start.sh portal` | **Startlån – Søknadsportal** on 8092 | Everything except the applicant API and intake |
| `./start.sh both` | Start **Startlån – Søknadsportal** and **Startlån – Saksbehandling** | React, contact simulator, PostgreSQL and Kafka |

The two [run configurations](.run) use the same `app` module and `no.startlaan.StartlaanApplicationKt`. To create one manually, choose Application, the `app` classpath and program arguments `--spring.profiles.active=sak` or `--spring.profiles.active=portal`. Stop the previous IntelliJ processes before switching modes. Return to `./start.sh` to run everything in Docker.

**Try a breakpoint.** In the portal, pause in `Portal.save` when the applicant saves a draft. In the case service, pause in `Registration.receive` after submitting. Continue the consumer to see the receipt update. Client requests to a stopped backend will fail until you start it.

The scripts layer [compose.debug-sak.yaml](compose.debug-sak.yaml) or [compose.debug-portal.yaml](compose.debug-portal.yaml) over [compose.yaml](compose.yaml). They stop the matching container first so a second Kafka consumer cannot take the message. Docker Desktop connects to the host via `host.docker.internal`. The local backends use loopback ports 55432 for PostgreSQL, 59092 for Kafka and 8091 for the contact register. Both read the same demo login from PostgreSQL.

## Inside the repository

```mermaid
flowchart LR
    Citizen[Resident portal · NO / EN] -->|Save and resume| Draft[(PostgreSQL · portal)]
    Citizen -->|JSON and images| Intake[Application intake]
    Intake -->|Typed JSON with base64 images| Kafka[Kafka]
    Kafka --> Register[Case registration]
    Register --> Data[(PostgreSQL · cases and journal)]
    Officer[Municipal case desk · NO] --> API[Case API]
    Citizen -->|Questions and replies| API
    API --> Data
    API -->|httpkt · JSON POST| Contacts[Simulated contact register]
```

Eight Maven modules share one repository. Pure Kotlin models the household, finances and journal. Application services use ports for storage and contact lookup. Spring Boot wires the REST endpoints, Spring Data JPA, JDBC and Kafka adapters. Intake is a module inside the application JAR. The contact simulator runs as a separate Spring Boot process.

The [contact adapter](kontakt-adapter/src/main/kotlin/no/startlaan/contact/ContactRegistryClient.kt) uses [httpkt](https://github.com/httpkt/httpkt) to send a JSON request and decode a typed response. The simulator accepts only predefined identifiers with a fictional day of birth, 32. Try Nora Berg in Trondheim while the application is running.

```sh
curl -sS -H 'Content-Type: application/json' \
  -d '{"fodselsnummer":"32019000001"}' \
  http://127.0.0.1:8091/kontaktregister/oppslag
```

See the [module map, delivery guarantees and case transitions](docs/architecture.md) for the JSONB draft, duplicate handling, tolerant Jackson readers and failure topic.

## Build and test

```sh
./verify.sh
./start.sh --built
```

For local verification install JDK 21, Maven 3.9, Node.js 22.12+ with npm and start Docker. Stop the Compose demo before using `./start.sh --built`, which runs the original combined JAR and contact register locally. Use Ctrl+C to stop them and `./start.sh stop` for the remaining containers. Testcontainers creates disposable databases and a broker independently of the demo volumes. Stop the demo JARs before rebuilding in the same working tree. Maven generates the React client types from [the contract](frontend/openapi/startlaan.yaml), type-checks the frontend and packages the static assets. Surefire runs unit and web tests. Failsafe runs the PostgreSQL and Kafka integration tests during `verify`. Inspect both `target/surefire-reports` and `target/failsafe-reports` in the modules.

The same Maven command runs the React tests in Vitest with jsdom. They cover saving and reopening an application, switching languages, validating child ages and handling a version conflict. The report is [generated during verification](frontend/pom.xml) at `frontend/target/vitest-reports/TEST-frontend.xml`. To run just the frontend, use `mvn -B -ntp -pl frontend clean verify`.

For a quick domain-only run with JDK 21, use `mvn -B -ntp -pl domain -am test`.

## Try Verified Run

Start with a clean clone and [Verrun](https://github.com/verrun-dev/verrun) 0.8.0b5. The repository intentionally leaves onboarding to you. Review the proposed Maven checks during init. The frontend runs inside Maven. Verrun 0.8.0b5 runs the build but only lists the JVM test reports by default. In versions with mixed Maven project detection, look for a separate `frontend-vitest` report. Finish provider setup when prompted or run `verrun setup` afterwards. Keep your local settings private.

```sh
verrun --version
verrun init
git add .verrun/verrun.toml
git commit -m "Configure Verified Run for the Startlån demo"
verrun check
```

If init creates a shared `.verrun/.gitignore`, include that file in the configuration commit too. The five Norwegian briefs are independent. Start with the first, then try either of the larger exercises from a clean working tree.

| Exercise | Command | What to verify |
| --- | --- | --- |
| [Filter a case journal](oppgaver/01-journalfilter.md) | `verrun feature oppgaver/01-journalfilter.md` | Restrict returned entries while keeping internal notes private. |
| [Refactor the list query](oppgaver/02-lesemodell.md) | `verrun refactor oppgaver/02-lesemodell.md` | Preserve the public response and municipal boundaries while replacing full journal loads with a projection across four modules. |
| [Request documents by a deadline](oppgaver/03-dokumentforespoersel.md) | `verrun feature oppgaver/03-dokumentforespoersel.md` | Add rules in the domain, connect the API and prove the request and reply flow. |
| [End a shared session](oppgaver/04-logg-ut.md) | `verrun feature oppgaver/04-logg-ut.md` | Reject an old session across both API processes while keeping the saved draft. |
| [Prioritize a municipal worklist](oppgaver/05-arbeidsliste.md) | `verrun feature oppgaver/05-arbeidsliste.md` | Verify queue order, privacy and municipality-specific counts through a case lifecycle. |

For the refactor, review the proposed plan for **PRESERVE** and characterization tests that run on both versions. Existing team policy still applies. If a multi-part run is interrupted, use `verrun feature --resume` in the original checkout. Inspect the delivered local branch and verification results before merging.

Other exercises include document upload in replies, a transactional outbox for submissions, and pagination across municipal queues. The current demo ends with dialogue. No external notification service is configured.
