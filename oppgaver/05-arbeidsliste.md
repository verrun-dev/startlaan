# Forbedre saksbehandlers innsyn i saker

Som kommunal saksbehandler trenger jeg en prioritert arbeidsliste. Vis saker der en innbygger nylig har svart, før nye søknader og saker under behandling. Ingen endringer i eksisterende oversikt eller journal.

## Milepæl 1 – prioritering og tilgang

- R1. Lag en egen operasjon i `application` som tar en aktiv profil og bruker eksisterende leseport i `domain`. Bare saksbehandlere kan bruke operasjonen. Avgrens til egen kommune før gruppering og telling. Bruk bare syntetiske data i testene.
- R2. Ta med `REPLIED`, `RECEIVED` og `IN_REVIEW` i den rekkefølgen. Utelat `AWAITING_REPLY`. Innenfor hver gruppe vises eldste relevante tidspunkt først, deretter saks-ID i stigende rekkefølge. For `REPLIED` brukes siste svar i journalrekkefølge. For de to andre brukes første journalpost. Et internt notat skal ikke flytte saken i køen.
- R3. Returner bare antall per inkludert status og én rad per sak med saks-ID, status og relevant tidspunkt. Ta med nullverdier i tellingene for tomme grupper. Ingen navn, økonomi, journaltekst eller bilder. Dekk like tidspunkt, interne notater, flere svar, tom liste, annen kommune og søkerprofil med JUnit og faste tidspunkt.

## Milepæl 2 – arbeidsliste på saks-API-et

Bygger på milepæl 1.

- R4. Legg til `GET /api/cases/worklist` i `app`. Bruk samme sesjon som dagens saksoversikt. Returner HTTP 200 med feltene `counts` og `items`. Hver rad har bare `id`, `status` og `waitingSince` som ISO-tidspunkt. En søker får 403. En saksbehandler i en annen kommune ser kun sin egen kommunes tall og rader.
- R5. Test gjennom MockMvc med PostgreSQL og eksisterende Testcontainers-oppsett. Følg én sak fra mottatt via behandling, spørsmål og svar. Kontroller at den forsvinner mens man venter på svar og kommer først i riktig gruppe etter svaret. To påfølgende lesinger skal ikke endre journal, status eller versjon. Eksisterende liste- og detaljoppslag beholder dagens svar.

Bruk kun Kotlin og Kotlin-tester. Behold alle eksisterende tester. Kjør testene gjennom Maven `verify`. Unngå nye avhengigheter, skjemaendringer, migreringer, jobber og Kafka-endringer. Dette er en backendøvelse. OpenAPI og React følger i egne oppgaver.
