# Logg ut av søknadsportalen i alle faner

Legg til et endepunkt som avslutter én delt demoøkt. En søker skal kunne lagre et utkast, logge ut og komme tilbake senere uten at en gammel nettleserfane kan sende inn søknaden.

- R1. Innfør `DELETE /api/session` i portalens API. Ved en aktiv profil kreves samme `X-Profile` som ved lagring av utkast. Riktig profil gir HTTP 204 uten innhold og ugyldiggjør økten på serveren. Manglende eller feil profil gir 403 og lar økten være uendret. Uten en valgt profil gir utlogging 204 uten å velge noen profil.
- R2. Etter utlogging skal den gamle øktkapselen og korrekt gammel `X-Profile` gi 403 ved direkte lesing av utkast, forsøk på å lagre og oppslag mot saks-API-et i delt modus. Ikke kall `GET /api/session` mellom utlogging og disse sjekkene, siden det kan starte en ny demoøkt. Ikke endre standardprofilen ved en ny innlogging.
- R3. Utlogging skal bevare utkastet med samme versjon og innhold, og skal ikke påvirke en annen nettleserøkt. Logg inn igjen som samme søker og kontroller utkastet.

Legg til JUnit-tester i `app`. Test med portal og saksbehandling i to Spring-kontekster, slik `SplitBackendsIT` gjør, og gjenbruk Testcontainers-oppsettet. Bruk to uavhengige cookie-lagre og ta vare på den gamle øktkapselen i minnet slik at du faktisk tester gjenbruk etter utlogging. Ingen logging av kapsler eller personopplysninger. Kjør gjennom Maven `verify`.

Avgrens denne øvelsen til Kotlin og tester i `app`. Behold eksisterende endepunkter og tester. React, OpenAPI, oppsett og databaseskjema tas separat.
