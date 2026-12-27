import test from 'node:test';
import assert from 'node:assert/strict';
import { buildModelRequest, parseModelResponse, validateResearch, makeOpenAIProvider } from './research.mjs';
import { makeServer } from './server.mjs';

const INPUT = { question: 'Find vielsen for en fiktiv forfader', context: 'Sogn: Sæby, ca. 1840', mode: 'plan' };
const SECRET = 'private-test-token-12345678901234567890'; // synthetic, never deployed

function output(mode = 'plan') {
  return { answer: 'En plan', mode, citations: [], webCalls: 0, model: 'test-model', inputTokens: 10, outputTokens: 20, incomplete: false };
}

test('Research payload strictly validates fields and caps input', () => {
  assert.deepEqual(validateResearch(INPUT), INPUT);
  assert.throws(() => validateResearch({ ...INPUT, question: 'a'.repeat(701) }));
  assert.throws(() => validateResearch({ ...INPUT, context: 'a'.repeat(4001) }));
  assert.throws(() => validateResearch({ ...INPUT, mode: 'tool' }));
  assert.throws(() => validateResearch({ ...INPUT, model: 'untrusted-model' }));
});

test('Model receives Danish specialist instructions; plan has no tools and disabled storage', () => {
  const request = buildModelRequest(INPUT, 'test-model');
  assert.equal(request.model, 'test-model');
  assert.equal(request.store, false);
  assert.equal(request.max_output_tokens, 3000);
  assert.equal(request.tools, undefined);
  assert.match(request.instructions, /ingen arkivsøgning/i);
  assert.equal(JSON.parse(request.input[0].content).research_question, INPUT.question);
});

test('Web mode caps tools and restricts archive domains', () => {
  const request = buildModelRequest({ ...INPUT, mode: 'web' }, 'test-model');
  assert.equal(request.tools[0].type, 'web_search');
  assert.equal(request.max_tool_calls, 4);
  assert.ok(request.tools[0].filters.allowed_domains.includes('rigsarkivet.dk'));
  assert.ok(!request.tools[0].filters.allowed_domains.includes('example.com'));
});

test('Structured output only exposes permitted citation metadata when a search completed', () => {
  const text = 'Ophav 🌳 Se kirkebog';
  const response = {
    status: 'completed', model: 'test-model',
    usage: { input_tokens: 123, output_tokens: 456 },
    output: [
      { type: 'web_search_call', status: 'completed' },
      { type: 'message', content: [{ type: 'output_text', text, annotations: [
        { type: 'url_citation', url: 'https://soeg.rigsarkivet.dk/', title: 'Rigsarkivet', start_index: 8, end_index: 19 },
        { type: 'url_citation', url: 'https://rigsarkivet.dk.evil.example/', title: 'Unsafe', start_index: 0, end_index: 4 },
        { type: 'url_citation', url: 'javascript:alert(1)', start_index: 0, end_index: 4 }
      ] }] }
    ]
  };
  const result = parseModelResponse(response, 'web');
  assert.equal(result.webCalls, 1);
  assert.equal(result.citations.length, 1);
  assert.equal(result.citations[0].title, 'Rigsarkivet');
  assert.equal(result.answer.slice(result.citations[0].start, result.citations[0].end), 'Se kirkebog');
  assert.equal(result.inputTokens, 123);
  assert.equal(parseModelResponse(response, 'plan').citations.length, 0);
  response.output[0].status = 'failed';
  assert.equal(parseModelResponse(response, 'web').citations.length, 0);
});

test('Incomplete result is marked; failed or empty answer throws', () => {
  const output = [{ type: 'message', content: [{ type: 'output_text', text: 'Delvist svar' }] }];
  assert.equal(parseModelResponse({ status: 'incomplete', output }, 'plan').incomplete, true);
  assert.throws(() => parseModelResponse({ status: 'failed', output }, 'plan'));
  assert.throws(() => parseModelResponse({ status: 'completed', output: [] }, 'plan'));
});

test('Provider sends secret only server-to-server and disables redirects', async () => {
  const provider = makeOpenAIProvider({
    apiKey: 'fake-openai-key', model: 'test-model',
    fetchImpl: async (url, opts) => {
      assert.equal(url, 'https://api.openai.com/v1/responses');
      assert.equal(opts.headers.Authorization, 'Bearer fake-openai-key');
      assert.equal(opts.redirect, 'error');
      assert.equal(JSON.parse(opts.body).model, 'test-model');
      return { ok: true, json: async () => ({
        status: 'completed', output: [{ type: 'message', content: [{ type: 'output_text', text: 'Plan' }] }]
      }) };
    }
  });
  assert.equal((await provider(INPUT)).answer, 'Plan');
});

async function withServer(config, callback) {
  const server = makeServer({ token: SECRET, provider: async i => output(i.mode), ...config });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const root = 'http://127.0.0.1:' + server.address().port;
  const post = (body, token = SECRET) => fetch(root + '/v1/research', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token },
    body: JSON.stringify(body)
  });
  try { await callback(root, post); }
  finally { server.closeAllConnections(); await new Promise(resolve => server.close(resolve)); }
}

test('HTTP server rejects unauthenticated, invalid and disabled modes before provider', async () => {
  let calls = 0;
  await withServer({ provider: async i => { calls++; return output(i.mode); } }, async (root, post) => {
    assert.equal((await fetch(root + '/health')).status, 200);
    assert.equal((await post(INPUT, 'bad')).status, 401);
    assert.equal((await post({ ...INPUT, question: '' })).status, 400);
    assert.equal((await post({ ...INPUT, context: 'a'.repeat(25000) })).status, 413);
    assert.equal((await post({ ...INPUT, mode: 'web' })).status, 403);
    assert.equal(calls, 0);
    const ok = await post(INPUT);
    assert.equal(ok.status, 200);
    assert.equal((await ok.json()).answer, 'En plan');
    assert.equal(calls, 1);
  });
});

test('Server enforces hourly quota and restores after window', async () => {
  let time = 0;
  await withServer({ hourlyLimit: 1, now: () => time, webEnabled: true }, async (_, post) => {
    assert.equal((await post({ ...INPUT, mode: 'web' })).status, 200);
    assert.equal((await post(INPUT)).status, 429);
    time += 60 * 60 * 1000 + 1;
    assert.equal((await post(INPUT)).status, 200);
  });
});

test('Provider error is sanitized without exposing response payload or credentials', async () => {
  await withServer({ provider: async () => { throw new Error('SENSITIVE'); } }, async (_, post) => {
    const response = await post(INPUT);
    assert.equal(response.status, 502);
    assert.ok(!(await response.text()).includes('SENSITIVE'));
  });
});

test('Abortable provider respects server deadline', async () => {
  await withServer({ timeoutMs: 20, provider: (_, signal) => new Promise((_, reject) => {
    signal.addEventListener('abort', () => reject(new Error('aborted')), { once: true });
  }) }, async (_, post) => {
    assert.equal((await post(INPUT)).status, 504);
  });
});
