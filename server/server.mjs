import http from 'node:http';
import { timingSafeEqual } from 'node:crypto';
import { pathToFileURL } from 'node:url';
import { validateResearch, makeOpenAIProvider } from './research.mjs';

const MAX_BODY_BYTES = 24000;
const WINDOW_MS = 60 * 60 * 1000;

function send(res, status, data) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff'
  });
  res.end(JSON.stringify(data));
}

function sameSecret(given, wanted) {
  if (typeof given !== 'string') return false;
  const a = Buffer.from(given);
  const b = Buffer.from('Bearer ' + wanted);
  return a.length === b.length && timingSafeEqual(a, b);
}

async function bodyJson(req) {
  if (!/^application\/json(?:\s*;|$)/i.test(req.headers['content-type'] ?? '')) {
    const error = new Error('Content-Type skal være application/json');
    error.status = 415;
    throw error;
  }
  let size = 0;
  const chunks = [];
  for await (const chunk of req) {
    size += chunk.length;
    if (size > MAX_BODY_BYTES) {
      const error = new Error('Anmodningen er for stor');
      error.status = 413;
      throw error;
    }
    chunks.push(chunk);
  }
  return JSON.parse(Buffer.concat(chunks).toString('utf8'));
}

export function makeServer({ token, provider, webEnabled = false, hourlyLimit = 12, now = Date.now, timeoutMs = 90000 }) {
  if (typeof token !== 'string' || token.length < 32 || !Number.isSafeInteger(hourlyLimit) || hourlyLimit < 1) {
    throw new Error('A strong OPHAV_ACCESS_TOKEN and valid hourlyLimit are required');
  }
  let timestamps = [];
  let pending = false;
  const server = http.createServer({ requestTimeout: 20000, headersTimeout: 10000 }, async (req, res) => {
    const route = req.url;
    if (req.method === 'GET' && route === '/health') return send(res, 200, { ok: true });
    if (req.method !== 'POST' || route !== '/v1/research') return send(res, 404, { error: 'Ukendt rute' });
    if (!sameSecret(req.headers.authorization, token)) {
      return send(res, 401, { error: 'Ugyldig adgangskode' });
    }
    const length = req.headers['content-length'];
    if (length && Number(length) > MAX_BODY_BYTES) return send(res, 413, { error: 'Anmodningen er for stor' });
    let input;
    try {
      input = validateResearch(await bodyJson(req));
    } catch (error) {
      if (!res.destroyed) send(res, error.status ?? 400, { error: error.status ? error.message : 'Ugyldige eller for lange forskningsoplysninger' });
      return;
    }
    if (input.mode === 'web' && !webEnabled) return send(res, 403, { error: 'Offentlig websøgning er ikke aktiveret på serveren' });
    const time = now();
    timestamps = timestamps.filter(t => t > time - WINDOW_MS);
    if (timestamps.length >= hourlyLimit) return send(res, 429, { error: 'Serverens timegrænse er nået. Prøv senere.' });
    if (pending) return send(res, 429, { error: 'En undersøgelse er allerede i gang' });

    pending = true;
    timestamps.push(time);
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    const onClose = () => { if (!res.writableEnded) controller.abort(); };
    res.on('close', onClose);
    try {
      const output = await provider(input, controller.signal);
      if (!res.destroyed) send(res, 200, output);
    } catch {
      if (!res.destroyed) send(res, controller.signal.aborted ? 504 : 502, {
        error: controller.signal.aborted ? 'AI-undersøgelsen overskred tidsgrænsen' : 'AI-tjenesten kunne ikke svare. Prøv igen senere.'
      });
    } finally {
      clearTimeout(timer);
      res.removeListener('close', onClose);
      pending = false;
    }
  });
  return server;
}

// Single-user/private beta only. Terminate TLS at a trusted reverse proxy.
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const provider = makeOpenAIProvider({
    apiKey: process.env.OPENAI_API_KEY,
    model: process.env.OPENAI_MODEL
  });
  const server = makeServer({
    token: process.env.OPHAV_ACCESS_TOKEN,
    provider,
    webEnabled: process.env.OPHAV_ENABLE_WEB_SEARCH === '1',
    hourlyLimit: Number(process.env.OPHAV_MAX_REQUESTS_PER_HOUR || 12)
  });
  const host = process.env.HOST || '127.0.0.1';
  const port = Number(process.env.PORT || 8080);
  server.listen(port, host, () => console.log('Ophav beta server listening'));
}
