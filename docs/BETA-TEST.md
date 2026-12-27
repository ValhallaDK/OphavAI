# Ophav 0.2.0 – beta-test
Test nye funktioner med fiktive personer før vigtige data.

1. Åbn appen med den eksisterende installation og kontrollér personer og kilder.
2. Opret en forskningsopgave på en person, tilføj et spørgsmål, vælg høj prioritet, tilføj søgeplan og resultat (også et negativt fund).
3. Start, afslut og genåbn opgaven. Kontrollér filtrene og at opgaven stadig findes efter appgenstart.
4. Afgræns forskningsværkstedet til en person, opret et foreslået spor, og kontrollér at det ikke længere foreslås.
5. Kopiér en forskningsbrief efter advarslen; indsæt den i en lokal notatapp. Ingen AI-forbindelse eller automatisk afsendelse skal ske.
6. Gem en test-sikkerhedskopi fra Hjem. Den er JSON og IKKE krypteret. Kontrollér optællingerne i gendannelsesdialogen og annullér.
7. Tilføj en ekstra testopgave, gendan testkopien og kontrollér at opgaven er fjernet og at personer, relationer, kilder og opgaver matcher kopien.
8. Prøv at gendanne en forkert fil; ingen eksisterende data må ændres.
9. Prøv GEDCOM-import/eksport som før. GEDCOM overfører grunddata; Ophavs JSON-kopi bevarer også kilder, opgaver og ID'er.
10. Betaling og serverbaseret AI er endnu ikke aktiveret.

GitHub Actions kører JVM-enhedstest før APK-bygning. De erstatter ikke fysisk Android-test.

## 0.3.0
- Kontrollér Ophav-ikonet i startmenuen og det nye mørkegrønne/guld-tema.
- Åbn Kilder → Danske arkiver og kontrollér eksterne links.
- Åbn Forskning → Ophav AI. Uden serveradresse/adgangskode skal start være deaktiveret. Indtast ikke API-nøglen i APK.
- Med en privat HTTPS-beta-server: gennemgå kontekst, godkend afsendelse og test plan og eventuelt web med fiktive historiske data. Gem resultatet som opgave og kontrollér at stamtræet ikke ændres.
- Hvis web er deaktiveret, skal serveren afvise webtilstand. Kontrollér fejl ved forkert adgangskode, netværksfejl og afbrudt svar.
- Betalingssystemet er stadig ikke aktiveret.

## 0.4.0 · ChatGPT uden server
- Åbn Forskning → Start AI-undersøgelse. Serverindstillinger vises ikke som standard.
- Udfyld et fiktivt historisk spørgsmål og gennemgå eventuelle personoplysninger. Vælg dyb søgning eller plan.
- Tryk Kopiér og åbn ChatGPT. Indsæt prompten i din egen ChatGPT, og send. Ingen automatisk API-forbindelse.
- Kopiér svaret, vend tilbage til Ophav, indsæt det og gem. Kontroller forskningsopgaven og at stamtræet er uændret.
- Kontroller fallback til chatgpt.com, hvis appen ikke er installeret, og at spørgsmål bevares ved rotation.
- Avanceret privat server er stadig tilgængelig; betalingssystemet er ikke aktiveret.

## 0.5.0 · Officielt Sign in with ChatGPT (privat lokal beta)
- Åbn Forskning → Start AI-undersøgelse → Continue with ChatGPT. Browseren åbner OpenAIs autorisationsside. Log ind med din egen konto og godkend eventuel brug af din plan. Ingen API-nøgle eller serveradresse kræves.
- Efter browserens besked vend tilbage til Ophav. Kontroller at den verificerede konto bliver vist. Vælg en tilgængelig model, indtast fiktive historiske oplysninger, godkend afsendelse og start. Test både plan uden web og websøgning. Kontrollér resultat og kildehenvisninger; gem derefter som opgave, ikke som verificerede fakta.
- Prøv afbrudt login, manglende samtykke, manglende netværk, en model uden web og eventuel brugsgrænse. Der må ikke gemmes et ufuldstændigt svar, og ingen anmodninger må skifte automatisk til en anden betalingsvej.
- Genstart appen og kontroller, at forbindelsen gemmes; test logout, gen-login til samme registrering og genstart under browserlogin (start nyt login om nødvendigt). Ingen tokens må optræde i Ophav-sikkerhedskopien.
- Dette er et lokalt, personligt testprojekt. Offentlig betalt eller serverhostet distribution via ChatGPT-plan kræver separat adgang/partnergodkendelse. Se https://developers.openai.com/siwc/token-sharing-open-source og https://developers.openai.com/cookbook/articles/sign-in-with-chatgpt.
- Der er kun én aktiv konto i denne beta. Log ud og nulstil forbindelsen for at skifte konto; administrer eller afbryd den tidligere forbindelse i ChatGPTs indstillinger. Betalingssystemet er stadig ikke aktiveret.


## 0.6.0 · Vedholdende dyb undersøgelse
- Start en AI-undersøgelse med historisk navn + by, uden årstal. Dyb undersøgelse er standard og bruger 3–4 AI-kald: to aktive søgerunder, ekstra søgning ved manglende kildecitationer, og én samlet rapport. Foreløbige fund og links vises undervejs. Vælg evt. hurtig undersøgelse (ét AI-kald) eller forskningsplan (ingen web).
- Vælg en konto/model med websøgning; kontrollér status for hver runde samt antal afsluttede webværktøjskald (registreret i API-svaret) og klikbare kildecitationer. En tekstpåstand tæller ikke som en udført søgning.
- Regression: afprøv en historisk person med et usædvanligt navn og et sted. Kontrollér både navnesøgning uden sted og alternative historiske kilder som adressebøger og PDF-registere. Et navn uden entydig identifikation er kun et spor.
- Test første runde uden fund, nye navne/steder i anden runde, model uden webadgang, afbrudt anmodning og brugsgrænse. Ingen skjult fallback til model uden web og intet ufuldstændigt svar gemmes automatisk. Kilder og noter gemmes på forskningsopgaven; stamtræet ændres ikke.
- Dyb undersøgelse kan bruge mere af din ChatGPT-brugsgrænse end hurtig undersøgelse. API-værktøjsadgang varierer mellem modeller og konti. Automatisk adgang til alle lukkede, billedbaserede eller ikke-indekserede arkiver er ikke implementeret.
- Hvis en senere runde afbrydes, vises tidligere fuldførte søgerunder som tydeligt markerede delresultater. Brugeren kan vælge at gemme dem eller fortsætte fra sporene; en afbrudt svarstrøm gemmes ikke.
