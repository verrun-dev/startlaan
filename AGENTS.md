# Working on the Startlån demo

This repository is a local, synthetic case-management exercise for Verified Run. It has no government affiliation. Keep changes within the requested exercise and preserve the other exercises as future work.

## Boundaries

- Use only the supplied demo profiles and fabricated documents. Keep identifiers, financial details, images and Kafka payloads out of logs and issue reports. Never connect to a real population or contact registry.
- Keep HTTP, PostgreSQL and Kafka on loopback. Session switching is a demo convenience. Anyone with access can select any profile. Do not deploy this system or use it for loan decisions.
- Never clear a developer's Compose volumes to make a test pass. Use disposable Testcontainers for integration tests.
- Keep business rules in `domain` and use cases in `application`. Both are framework-free Kotlin. Depend on ports for persistence and contact lookup. See the [module map and flows](docs/architecture.md).
- Enforce case access and journal visibility on the server. Check the active profile, municipality or applicant ownership, and the relevant version before writes. Preserve existing journal entries, including hidden notes.
- Preserve compatibility with queued submissions. Keep Kafka replay safe, attachment validation on both sides and draft cleanup conditional on the submitted version.
- For public API changes, update `frontend/openapi/startlaan.yaml` and the typed React client together unless the exercise explicitly stages the contract work separately. Never edit generated types, build output or installed packages. Keep both UI languages in sync. For UI changes, run `mvn -B -ntp -pl frontend clean verify` and inspect `frontend/target/vitest-reports/TEST-frontend.xml`.

## Verification

Use JDK 21, Maven, Node.js 22 with npm, and a running Docker engine. From the repository root in Bash, run the smallest relevant module first, then verify the reactor. For a domain change, use the following sequence.

```sh
source scripts/java21.sh
mvn -B -ntp -pl domain -am test
./verify.sh
```

The script selects JDK 21 and runs `mvn -B -ntp clean verify`. Maven also runs npm, generates TypeScript from OpenAPI, type-checks and bundles the UI. Testcontainers starts its own PostgreSQL and Kafka instances. No running demo is required.

Inspect the Maven reactor summary and the modules' `target/surefire-reports` and `target/failsafe-reports`. Confirm the intended tests ran without failures, errors or skips. Add regression tests, including rejected operations and unchanged state. For async behavior, wait for observable results with a timeout. For UI changes, smoke-test the packaged app with `./start.sh --built` after verification. Report any unchecked behavior.

## Deliberately open work

Choose only the requested task in [oppgaver](oppgaver/). The journal filter, list query projection, document request, logout and worklist are separate exercises. Respect each brief's scope and acceptance criteria. For a behavior-preserving refactor, first characterize the existing public behavior and run the same assertions before and after the change.
