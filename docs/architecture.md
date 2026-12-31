# How an application becomes a case

Startlån is a local simulation with fictional residents and municipal officers. It has no government affiliation. Anyone using the demo can switch profiles. Use synthetic data only, including in pictures. PostgreSQL and Kafka retain data across restarts in Docker volumes.

## Module map

| Maven module | Responsibility |
| --- | --- |
| `domain` | The loan case, household, finances, journal, transitions in `CaseFlow` and storage and contact ports |
| `application` | Application validation and conversion, case access rules, dialogue and role-specific views |
| `soknadsmottak` | Submission validation, photo encoding, Kafka topics and producer |
| `persistence` | PostgreSQL schema, Spring Data JPA case storage and JDBC adapters for pictures, drafts and submission references |
| `kontakt-adapter` | Contact lookup through [httpkt](https://github.com/httpkt/httpkt) |
| `kontaktregister` | Separate Spring Boot simulator on port 8091 |
| `frontend` | React, [OpenAPI](../frontend/openapi/startlaan.yaml), generated TypeScript types and static resources |
| `app` | Spring Boot wiring, sessions, HTTP endpoints, Kafka consumer and error handling. Runs as portal, case service or combined application |

## Runtime modes

The [Compose stack](../compose.yaml) serves React on loopback port 8090. Nginx forwards `/api/cases` and its descendants to the case service. The portal handles the session, drafts and submissions. Both processes run the same Maven artifact with separate Spring profiles and share an HTTP-only session cookie backed by Spring Session JDBC. The cookie identifies the server-side session. The caller cannot grant itself access with an `X-Profile` header. Only the case service seeds data and consumes application messages.

[Debugging either backend](../README.md#debug-in-intellij-idea) keeps React and infrastructure running. The combined JAR remains available through `./start.sh --local`. It serves the bundled React assets, handles both APIs and uses servlet sessions.

## Contact lookup

The case service checks access before calling `ContactPort`. Its [Kotlin adapter](../kontakt-adapter/src/main/kotlin/no/startlaan/contact/ContactRegistryClient.kt)
accepts only demo numbers and sends the number in the body of `POST /kontaktregister/oppslag`.
Spring shares one `HttpKt` client and its Jackson mapper across lookups. The transport connects
directly to the local simulator, refuses redirects and has a 500 ms connection timeout.
The one-second deadline includes reading the response body. If the register is unavailable or returns unusable data,
the contact endpoint responds with 503. The case itself remains readable.

## Drafts and asynchronous intake

```mermaid
flowchart TD
    UI[Applicant portal] -->|Autosave and resume| P[Portal API]
    P <--> D[(PostgreSQL portal schema)]
    UI -->|Application and optional pictures| I[Intake]
    I -->|Reserve ID for a draft version| D
    I -->|Submission keyed by case ID| K[Kafka]
    I -->|202 with ID after broker acknowledgement| UI
    K --> R[Registration]
    R -->|Case, first journal entry and picture bytes| C[(PostgreSQL case tables)]
    R -->|Delete matching draft version| D
    R -->|Failed record after error handling| F[Kafka failure topic]
    UI <-->|Read case and reply| A[Case API]
    O[Officer workspace] <-->|Review, ask and add notes| A
    A <--> C
    A -->|Officer lookup| S[Contact simulator]
```

1. `POST /api/session` selects a profile by ID or synthetic identifier. Draft requests, application submissions and journal writes require an `X-Profile` matching the session. This catches stale tabs. The server derives municipal scope from the selected profile.
2. The wizard saves partial fields, step and optional base64 pictures in one JSONB draft per applicant. `GET /api/draft` returns version zero when absent. Version zero creates a new draft. Further saves and deletes must match the current version. A database sequence prevents an old tab from deleting a recreated draft.
3. `POST /api/applications` accepts JSON or multipart with an `application` part and repeated `images` parts. The wizard supplies `X-Draft-Version`. A retry with the same version, form and pictures reuses the reserved case ID while the draft is current. If the case already exists, that retry returns its ID without publishing again, even after draft removal. Other stale versions and changed payloads for a reserved version return 409. Without this header each submission receives a new ID.
4. Intake accepts up to three PNG or JPEG pictures, each at most 1 MiB and 12 megapixels. It publishes the validated application and base64 images to `startlaan.soknader.v1`. For a new submission, HTTP 202 confirms broker acknowledgement. The case appears after consumption. If acknowledgement is uncertain, check the case list before retrying.
5. Registration validates the key, applicant and form, then decodes and checks pictures for a new case. One PostgreSQL transaction inserts the case, the first journal entry and binary attachments, and deletes only a matching draft version. The Kafka offset follows the database commit. Replay of an existing case ID for the same applicant leaves the case intact. The failure handler forwards rejected records to `startlaan.soknader.feil.v1` with a reason header. The original payload can include pictures.

## Dialogue and visibility

```mermaid
stateDiagram-v2
    [*] --> RECEIVED: Registration
    RECEIVED --> IN_REVIEW: Officer starts review
    IN_REVIEW --> AWAITING_REPLY: Officer asks
    AWAITING_REPLY --> REPLIED: Applicant replies
    REPLIED --> AWAITING_REPLY: Officer asks again
```

Officers see their municipality's cases. Applicants see their own. Access outside that scope returns 404. Case details contain picture metadata. A separate authorized request fetches each image by case ID and zero-based index. Contact lookup is officer-only and uses the local simulator. A failed lookup leaves the case readable.

`POST /api/cases/{id}/events` checks the case version. Each accepted event appends a journal entry in ordinal order and advances the version. Officers may add internal notes in any state without changing the status. The server excludes these notes from applicant responses. A stale write returns 409.

The case list currently loads full journals before producing summaries. Replacing that query without changing its output is a [refactoring exercise](../oppgaver/02-lesemodell.md). The workflow stops at dialogue. It makes no credit assessment or loan decision.
