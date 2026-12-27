# Ophav – produktarkitektur
Status: lokal Android-beta 0.3.0 med konfigurerbar, privat AI-serverprototype. Serveren skal deployes og live-testes. Offentlig betaling og flerbrugersikkerhed er ikke implementeret.

## Forskningsagent
Server-side modeladapter med konfigurerbart model-ID. Ingen API-nøgler i APK.
Afgræns opgaver til slægtsforskning. Arbejd i afgrænsede trin: plan, søgning, dokumentanalyse, sammenligning, rapport. Hvert trin har tids- og omkostningsbudget. Arkivadaptere må kun bruge tilladt adgang. Ingen omgåelse af login eller adgangsbegrænsninger.
Gem kilde-ID, URL, opslag, transskription, usikkerhed, dato og person-ID. Adskil observation, hypotese og godkendt faktum. Kræv godkendelse før ændring af stamtræ.
Personlig forskningshukommelse isoleres pr. bruger. Fælles metodebibliotek må kun indeholde godkendt, ikke-personlig viden. Versionsstyr prompts og evaluer ændringer før udrulning. Ingen automatisk modeltræning på private data.

## Betaling
Gratis lokal slægtsdatabase; køb af forskningskreditter via Google Play Billing for Play-distribueret app, under gældende regler. Server verificerer køb, håndterer dubletter, refunderinger og tilbagekaldelser. Append-only kreditbog med atomisk reservation, afregning og frigivelse. Vis maksimumspris og indhent accept før betalt arbejde. Ingen automatisk overskridelse. Registrer faktiske model- og værktøjsomkostninger. Pris og kreditpakker fastlægges efter målinger, moms og gebyrer.

## Test og release
1. Enhedstest: personrelationer, datoer, dubletter, GEDCOM roundtrip, kildeproveniens.
2. Agent-evaluering: kendte danske kilder, tvetydige personer, manglende fund, falske kilder, prompt injection fra arkiver, usikker transskription.
3. Betaling: testkøb, gentaget kvittering, refundering, afbrudt netværk, parallelle reservationer, utilstrækkelig saldo.
4. Sikkerhed: brugeradskillelse, hemmeligheder, adgangskontrol, sletning/eksport, samtykke før upload af persondata.
5. Android: installation, rotation, procesgenstart, offline, tilgængelighed, store stamtræer.
6. Lukket beta med syntetiske eller samtykkebaserede data. Ingen offentlig betalingsrelease før verificerede builds, beståede tests og gennemgang af databeskyttelse.

