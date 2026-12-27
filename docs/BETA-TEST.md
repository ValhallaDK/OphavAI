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
