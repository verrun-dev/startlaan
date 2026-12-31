# Hent saksoversikten uten å laste hele journalen

Refaktorer på tvers av flere Maven-moduler med PRESERVE. I dag henter `CaseService.list` hele saker med journal gjennom `JpaCaseStore` før `CaseApi` reduserer dem til sammendrag. Behold all synlig oppførsel og eksisterende tester. Endre bare Kotlin-kode og Kotlin-tester.

## Milepæl 1 – egen leseport

- R1. Innfør en liten, rammeverksfri lesemodell og port i `domain` med separate oppslag for kommune og søker. Implementer porten i `persistence` med en JPA-projeksjon som henter én rad per sak. Bruk første journalposts tidspunkt etter postnummer, også når en senere post er tilbakedatert.
- R2. Velg bare oversiktsfeltene i én spørring per oppslag. Unngå innlasting av journaltekster, entitetsgrafer, bilder og ekstra oppslag per rad. Behold `CaseStore` for eksisterende brukere. Karakteriser dagens kommune- og søkerutvalg med nye PostgreSQL-tester gjennom eksisterende grensesnitt.

## Milepæl 2 – koble til saksoversikten

Bygger på milepæl 1.

- R3. La `application` velge oppslag ut fra aktiv profil og koble porten inn i `app`. `GET /api/cases` skal fremdeles gi saksbehandleren bare kommunens saker og søkeren bare egne saker, nyeste innsending først.
- R4. Bevar feltene `id`, `applicantName`, `municipality`, `submittedAt`, `status` og `requested` med samme verdier og typer. La detaljvisning, journal, lagring og versjonskontroll være uendret. Legg til MockMvc-tester med to kommuner, flere søkere, en tom liste og en sak med flere journalposter.

Bruk Maven `verify` og JUnit-rapportene. Nye karakteriseringstester i hver milepæl må kunne kjøres grønt både før og etter den milepælens endring. Bruk kun API-er som finnes ved starten av den aktuelle milepælen. Ingen endringer i databaseskjema, klient eller bygg.
