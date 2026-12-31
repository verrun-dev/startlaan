# Filtrer journalen på én sak

Som saksbehandler vil jeg kunne hente bare spørsmålene i en lang journal. Utvid Kotlin-API-et i `app` og legg til JUnit-tester i samme modul.

- R1. `GET /api/cases/{id}?journalType=QUESTION` skal bare vise synlige poster av den valgte typen i opprinnelig rekkefølge. Godta ett eksakt navn fra `EntryType`. Manglende parameter beholder hele dagens svar. Tom eller ukjent verdi gir HTTP 400.
- R2. Bruk eksisterende tilgangskontroll før filtrering. Andre kommuner og andre søkere får fortsatt 404. En søker som filtrerer på `INTERNAL_NOTE`, får en tom journal selv om saken har interne notater.
- R3. Bare feltet `journal` skal endres. Behold opprinnelig `submittedAt`, versjon, status og øvrige detaljer også ved null treff. Et senere ufiltrert oppslag skal vise samme historikk som før.

Bevis dette med MockMvc på eksisterende testoppsett og Maven `verify`. Bruk en sak med flere posttyper og begge roller. Avgrens oppgaven til backend. OpenAPI-kontrakten og brukergrensesnittet oppdateres separat.
