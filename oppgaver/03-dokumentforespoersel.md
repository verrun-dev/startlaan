# Be søkeren om dokumentasjon innen en frist

En saksbehandler skal kunne be om for eksempel en lønnsslipp innen en bestemt dato. Søkeren skal se forespørselen i journalen og kunne svare med en tekstmelding. Lever dette som én backend-feature på tvers av flere Maven-moduler.

## Milepæl 1 – regler for forespørsel

- R1. Modellér forespørselen i `domain` med dokumentbeskrivelse og frist. Beskrivelsen skal ha 1–200 tegn etter trimming, uten kontrolltegn. Godta frister fra i morgen til og med 30 kalenderdager frem. Bruk innsendt dato fra applikasjonsklokken i Oslo.
- R2. Gjenbruk saksflyten for `QUESTION`. Bare saksbehandler kan spørre, fra `IN_REVIEW` eller `REPLIED`. Lag én journalpost med teksten «Dokumentasjon ønskes innen 2027-02-15. Lønnsslipp» med faktisk dato og beskrivelse. Saken går til `AWAITING_REPLY`. Test dato- og tekstgrenser, roller og statuser med JUnit og faste datoer.

## Milepæl 2 – forespørsel og svar i samme sak

Bygger på milepæl 1.

- R3. Koble reglene til `application` og `app`. Legg til `POST /api/cases/{id}/document-requests` med JSON-feltene `description`, `deadline` (ISO-dato) og `version`. Bruk sesjonens profil og kontroller `X-Profile`. Returner oppdatert saksdetalj med HTTP 200.
- R4. Feil inndata gir 400, feil rolle eller profil 403, sak utenfor eget område 404 og gammel versjon eller ny forespørsel mens man venter på svar 409. Avviste kall skal aldri endre journal eller versjon.
- R5. Søkeren svarer via eksisterende `POST /api/cases/{id}/events` med `REPLY`. Tillat svar også etter fristen. Bevar forespørselen, legg til svaret én gang, vis `REPLIED` og hold interne notater skjult for søkeren.

Legg til MockMvc-tester med PostgreSQL og Kafka via eksisterende Testcontainers-oppsett. Følg en søknad fra `POST /api/applications` til lagret svar og les saken på nytt. Dekk også avviste handlinger og kontroller uendret journal. Kjør testene gjennom Maven `verify`.

Avgrens til Kotlin-kode og tester. Bruk eksisterende journalformat uten å tolke friteksten i ettertid. Filopplasting i svar, varsling, eget fristregister, SQL, Kafka-format, OpenAPI og React er utenfor denne oppgaven.
