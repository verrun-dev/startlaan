# Startlån

A fictional Norwegian municipal loan service for trying [Verified Run](https://github.com/verrun-dev/verrun) on a codebase with real module boundaries, asynchronous delivery and a database. Follow one household from an unfinished application to a conversation with a municipal case officer.

**Local demo only.** Use the supplied identities and fictional documents. Anyone with local access can switch roles. The application has no government affiliation, connects to no public registers and makes no loan decisions.

[Try the demo](#try-the-demo) · [Architecture and messages](docs/architecture.md) · [OpenAPI](frontend/openapi/startlaan.yaml) · [Three coding exercises](#try-verified-run)

## Try the demo

Install JDK 21, Maven 3.9, Node.js 22.12+ with npm, and Docker with Compose v2. Start Docker. Set `JAVA_HOME` to JDK 21 if the scripts cannot find it.

```sh
git clone https://github.com/verrun-dev/startlaan.git
cd startlaan
./start.sh
```

The first run downloads dependencies, packages two Spring Boot JARs and starts PostgreSQL and Kafka in Docker. React and the API share the same origin. No separate frontend server is needed.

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

Press Ctrl+C in the terminal to stop both JARs. Run `docker compose stop` to stop the containers. Docker volumes preserve cases, drafts and messages. The local ports are 8090 (application), 8091 (simulated register), 55432 (PostgreSQL) and 59092 (Kafka). See `target/startlaan.log` and `target/kontaktregister.log` for startup diagnostics.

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
    API --> Contacts[Simulated contact register]
```

Eight Maven modules share one repository. Pure Kotlin models the household, finances and journal. Application services use ports for storage and contact lookup. Spring Boot wires the REST endpoints, Spring Data JPA, JDBC and Kafka adapters. Intake is a module inside the application JAR. The contact simulator runs as a separate Spring Boot process.

The simulator accepts only predefined identifiers with a fictional day of birth, 32. Try Nora Berg in Trondheim while the application is running.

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

Run verification with Docker available. Testcontainers creates disposable databases and a broker independently of the demo volumes. Stop the demo JARs before rebuilding in the same working tree. Maven generates the React client types from [the contract](frontend/openapi/startlaan.yaml), type-checks the frontend and packages the static assets. Surefire runs unit and web tests. Failsafe runs the PostgreSQL and Kafka integration tests during `verify`. Inspect both `target/surefire-reports` and `target/failsafe-reports` in the modules.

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

If init creates a shared `.verrun/.gitignore`, include that file in the configuration commit too. The three Norwegian briefs are independent. Start with the first, then try either of the larger exercises from a clean working tree.

| Exercise | Command | What to verify |
| --- | --- | --- |
| [Filter a case journal](oppgaver/01-journalfilter.md) | `verrun feature oppgaver/01-journalfilter.md` | Restrict returned entries while keeping internal notes private. |
| [Refactor the list query](oppgaver/02-lesemodell.md) | `verrun refactor oppgaver/02-lesemodell.md` | Preserve the public response and municipal boundaries while replacing full journal loads with a projection across four modules. |
| [Request documents by a deadline](oppgaver/03-dokumentforespoersel.md) | `verrun feature oppgaver/03-dokumentforespoersel.md` | Add rules in the domain, connect the API and prove the request and reply flow. |

For the refactor, review the proposed plan for **PRESERVE** and characterization tests that run on both versions. Existing team policy still applies. If a multi-part run is interrupted, use `verrun feature --resume` in the original checkout. Inspect the delivered local branch and verification results before merging.

Other exercises include document upload in replies, a transactional outbox for submissions, and pagination across municipal queues. The current demo ends with dialogue. No external notification service is configured.
