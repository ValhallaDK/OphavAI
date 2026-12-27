# Ophav AI – privat beta
En Node.js 22+ backend uden eksterne npm-afhængigheder. Den modtager kun det spørgsmål og den redigerede kontekst, som brugeren godkender i appen. Ingen direkte læse- eller skriveadgang til stamtræet.

## Opsætning
1. Opret et separat OpenAI API-projekt og en API-nøgle på platform.openai.com. API-forbrug afregnes separat fra ChatGPT.
2. Vælg et tilgængeligt model-ID, der understøtter Responses API. Hvis websøgning aktiveres, skal modellen også understøtte web_search.
3. Konfigurér miljøvariabler på din server, helst i en secret manager. Generér en unik beta-adgangskode med mindst 32 tegn, fx `openssl rand -hex 32`. Nøgler må aldrig ligge i Git eller APK.
4. Via miljøet: angiv `OPENAI_API_KEY`, `OPENAI_MODEL`, `OPHAV_ACCESS_TOKEN`; angiv eventuelt `OPHAV_ENABLE_WEB_SEARCH=1`. Standard er ingen websøgning. `OPHAV_MAX_REQUESTS_PER_HOUR` er som standard 12, tidsgrænsen 90 sekunder, maksimalt 3000 output-tokens inklusive reasoning og fire indbyggede værktøjskald per websøgning.
5. Start fra repo-roden med `node server/server.mjs`, eller brug `node --env-file=server/.env server/server.mjs` med en privat lokal .env. Serveren lytter som standard på 127.0.0.1:8080.
6. Brug en HTTPS reverse proxy med gyldigt certifikat. Udstil kun den private beta bag autentifikation. Deaktiver proxylogning af kroppe og Authorization-headere, begræns trafik og hold API-projektets budget under opsyn. Angiv HTTPS-domænet og beta-adgangskoden i Ophav Forskning → Ophav AI.
7. Test først med fiktive historiske data. Ingen rigtig AI-forespørgsel er afsendt som del af den automatiske test.

## Forskningsformer
- **plan**: intet arkiv- eller webværktøj. Kun forskningsplan, begrænsninger og næste skridt.
- **web**: eksplicit opt-in; offentlige, arkivrelevante domæner; ingen login, ikke-indekserede dokumenter eller omgåelse af adgang. En afsluttet webhandling og URL-citationer læses fra providerens strukturerede output; AI-tekst er ikke bevis for et verificeret arkivfund. De angivne kildehenvisninger skal kontrolleres manuelt.

Kun én aktiv opgave ad gangen; timegrænsen er i hukommelsen og nulstilles ved genstart. Ingen brugerdatabase, betalingssystem eller automatisk upload af slægtsdata. `store:false` sendes til OpenAI; tjenesternes gældende databehandlingsvilkår og eventuelle tekniske logninger skal gennemgås inden en offentlig beta. Serveren er et single-user prototypetrin og ikke klar til offentlig udrulning eller betaling.

## API
- GET /health – status.
- POST /v1/research – JSON `{question, context, mode}`, Authorization: Bearer <beta-adgangskode>.
- Retur: answer, mode, citations (title/url/start/end), webCalls, model, incomplete, inputTokens, outputTokens.
- `npm test --prefix server` kører offline tests med simuleret provider.

Dokumentation: https://developers.openai.com/api/docs/quickstart og https://developers.openai.com/api/docs/guides/tools-web-search.
