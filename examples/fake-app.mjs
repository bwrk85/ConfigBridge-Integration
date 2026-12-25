// A pretend app for trying a ConfigBridge server without a phone. Needs Node 22 or newer.
//
//   node fake-app.mjs https://your-server/            full round trip, playing the web page too
//   node fake-app.mjs "<QR link>" [payload.json …]    play the app against an open web page
//
// Several payload files are the steps of a guided setup: guided-setup-1.json guided-setup-2.json
//
// In the browser console, document.querySelector('#qr').dataset.link gives the QR link.
import { readFile } from 'node:fs/promises';

const encoder = new TextEncoder();
const b64 = (bytes) => Buffer.from(bytes).toString('base64');
const random = (n) => crypto.getRandomValues(new Uint8Array(n));

async function cipher(mode, key, sessionId, direction, iv, data) {
  const algorithm = { name: 'AES-GCM', iv, additionalData: encoder.encode(`configbridge:1:${sessionId}:${direction}`) };
  const imported = await crypto.subtle.importKey('raw', key, 'AES-GCM', false, [mode]);
  return new Uint8Array(await crypto.subtle[mode](algorithm, imported, data));
}
const seal = async (key, id, direction, value) => {
  const iv = random(12);
  const data = await cipher('encrypt', key, id, direction, iv, encoder.encode(JSON.stringify(value)));
  return JSON.stringify({ v: 1, iv: b64(iv), data: b64(data) });
};
const open = async (key, id, direction, envelope) => {
  const { iv, data } = JSON.parse(envelope);
  const plain = await cipher('decrypt', key, id, direction, Buffer.from(iv, 'base64'), Buffer.from(data, 'base64'));
  return JSON.parse(new TextDecoder().decode(plain));
};

async function call(base, method, path, token, body) {
  const response = await fetch(new URL(`api/v1/${path}`, base), {
    method, body, redirect: 'error', headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  const text = await response.text();
  if (!response.ok) throw new Error(`${method} ${path}: ${response.status} ${text}`);
  return response.status === 204 ? null : text;
}

// The integration level this pretend app is at. See UPDATING.md.
const LEVEL = 10;

export const examplePayload = {
  configbridge: 1,
  app: { id: 'example.fake', name: 'Example App', version: '1.0' },
  form: { sections: [{ title: 'Services', groups: [{
    title: 'Example Server', collapsible: true, toggle: '/service/enabled',
    fields: [
      { path: '/service/url', type: 'text', label: 'Address', placeholder: 'http://192.168.1.10:8080' },
      { path: '/service/apiKey', type: 'secret', label: 'API key' },
    ],
  }] }] },
  values: { service: { enabled: false, url: '', apiKey: '' } },
};

/** @param {object|object[]} payloads one form, or one for each step of a guided setup */
export async function roundTrip(target, payloads = examplePayload, log = console.log) {
  const steps = [payloads].flat();
  const url = new URL(target);
  const params = new URLSearchParams(url.hash.slice(1));
  url.hash = '';
  const base = new URL('./', url);
  if (steps.length > 1) {
    // A server without guided setup would ignore what the steps rely on.
    const { maxSteps = 1 } = JSON.parse(await call(base, 'GET', 'info'));
    if (steps.length > maxSteps) throw new Error(`This server takes ${maxSteps} step(s), not ${steps.length}.`);
  }
  let id = params.get('s');
  let key = id && new Uint8Array(Buffer.from(params.get('k'), 'base64url'));
  let pageToken;
  if (!id) {
    const created = JSON.parse(await call(base, 'POST', 'sessions'));
    ({ id, pageToken } = created);
    key = random(32);
  }
  const token = Buffer.from(random(32)).toString('base64url');
  const digest = new DataView(await crypto.subtle.digest('SHA-256', encoder.encode(`${id}:${token}`)));
  const changes = [];

  for (const [index, payload] of steps.entries()) {
    const step = index + 1;
    // The first step is as it always was. Later ones name the step in the address and in the encryption.
    const bound = (direction) => (step > 1 ? `${direction}:${step}` : direction);
    const stepQuery = step > 1 ? `&step=${step}` : '';
    const name = payload.app?.name;
    const query = `?level=${LEVEL}${name ? `&app=${encodeURIComponent(name)}` : ''}${stepQuery}`;
    await call(base, 'PUT', `sessions/${id}/settings${query}`, token, await seal(key, id, bound('settings'), payload));
    if (step === 1) log(`Uploaded. Matching code: ${String(digest.getUint32(0) % 10000).padStart(4, '0')}`);

    if (pageToken) {
      const on = step > 1 ? `?step=${step}` : '';
      await open(key, id, bound('settings'), await call(base, 'GET', `sessions/${id}/settings${on}`, pageToken));
      const edits = [{ path: '/service/apiKey', op: 'set', value: 'from-the-page' }];
      await call(base, 'PUT', `sessions/${id}/result${on}`, pageToken,
        await seal(key, id, bound('result'), { configbridge: 1, changes: edits }));
    } else log('Edit the settings on the web page and press Save.');

    let envelope;
    for (;;) {
      envelope = await call(base, 'GET', `sessions/${id}/result?tests=1`, token);
      const test = envelope && JSON.parse(envelope).test;
      if (envelope && !test) break;
      if (test) {
        // A real app runs the named check here. This one says it passed.
        const asked = await open(key, id, `test:${step}:${test.n}`, JSON.stringify(test.envelope));
        log(`Test asked for: ${asked.action}`);
        await call(base, 'PUT', `sessions/${id}/test/answer?step=${step}&n=${test.n}`, token,
          await seal(key, id, `test-answer:${step}:${test.n}`, { configbridge: 1, ok: true, message: 'The pretend test passed.' }));
      }
      await new Promise((resolve) => setTimeout(resolve, 2000));
    }
    const result = await open(key, id, bound('result'), envelope);
    log(`Changes received: ${JSON.stringify(result.changes, null, 2)}`);
    changes.push(...result.changes);
  }
  // Only the last step is acknowledged: sending a further step replaces the acknowledgement.
  await call(base, 'POST', `sessions/${id}/result/ack`, token);
  return changes;
}

if (import.meta.url === `file://${process.argv[1]}`) {
  const [target, ...files] = process.argv.slice(2);
  if (!target) {
    console.error('Usage: node fake-app.mjs <server address or QR link> [payload.json …]');
    process.exit(2);
  }
  const payloads = await Promise.all(files.map(async (file) => JSON.parse(await readFile(file, 'utf8'))));
  await roundTrip(target, payloads.length ? payloads : examplePayload);
}
