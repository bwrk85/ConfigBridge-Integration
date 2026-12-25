# ConfigBridge protocol, version 1

All text is UTF-8. "base64url" means without `=` padding.

## QR code

`https://host/path/#configbridge=1&s={sessionId}&k={key}`

| Part | Meaning |
| --- | --- |
| `configbridge` | Protocol version. Refuse versions you do not know. |
| `s` | Session id: 16 to 64 characters of `A-Z a-z 0-9 _ -`. |
| `k` | 32 random bytes made in the browser, base64url. |

Refuse addresses with a user name (`user@host`). Ignore unknown parameters. Require `https`, except for `localhost`, `127.0.0.1` and `10.0.2.2`.
The API base is the address up to and including its last `/`, followed by `api/v1/`. Show the host
to the user and ask before sending. Do not follow redirects.

## Encryption

AES-256-GCM, a fresh random 12-byte IV, a 128-bit tag appended to the ciphertext:

```json
{ "v": 1, "iv": "<standard base64>", "data": "<standard base64>" }
```

Additional authenticated data: `configbridge:1:{sessionId}:{direction}`, where `direction` is
`settings` (app to page) or `result` (page to app). Vectors:
[test-vectors/encryption.json](../test-vectors/encryption.json).

## Tokens and the matching code

- **App token:** 32 random bytes as base64url (43 characters), made by the app and stored before the
  upload. Send it as `Authorization: Bearer <token>`.
- **Page token:** issued to the browser. Apps never see it.
- **Matching code:** SHA-256 of `{sessionId}:{appToken}`; take the first 4 bytes as an unsigned
  big-endian number, modulo 10000, padded to 4 digits. Show it in your app.

## Payloads

The upload, before encryption:

```json
{ "configbridge": 1, "app": { "id": "…", "name": "…", "version": "…" }, "form": { }, "values": { }, "theme": { } }
```

`theme`, `flow` and `errors` are optional. See [form-schema.md](form-schema.md). The result:

```json
{ "configbridge": 1, "changes": [
  { "path": "/services/exampleServer/apiKey", "op": "set", "value": "…" },
  { "path": "/services/exampleServer/port", "op": "remove" }
] }
```

`changes` holds only the settings the user altered, and may be empty. Keep the `values` you sent and
apply the changes on top; see [Only changes come back](../INTEGRATE.md#only-changes-come-back).

`path` is a JSON Pointer (RFC 6901). Apply only paths that were in your form, refuse the segments
`__proto__`, `constructor` and `prototype`, create missing parent objects, and check each value's type.

## Calls an app makes

| Call | Token | Success |
| --- | --- | --- |
| `GET info` | none | 200 `{"protocolVersions":[1],"maxPayloadBytes":262144,"pollSeconds":2,"minimumLevel":1,"maxSteps":50,"features":["showIf","file","actions"]}` |
| `PUT sessions/{id}/settings?level={level}&app={name}` | app (this registers it) | 204. Body: the envelope. See below for `level` and `app` |
| `GET sessions/{id}/result` | app | 200 envelope, or 204 if not saved yet |
| `POST sessions/{id}/result/ack` | app | 204. The server deletes the result |
| `POST sessions/{id}/cancel` | app, or none before the upload | 204. Body: `{}` or `{"reason":"declined"}` |
| `GET /healthz` (from the server root path) | none | 200 `ok` |

`app` is the app's name, percent-encoded, the same as `app.name` in the payload. It travels
unencrypted so the server's owner can see in the usage log which apps use the server. The server
keeps at most 64 characters, drops control characters and never refuses an upload over it. Leave it
out and everything else works the same. Servers that predate it ignore it.

Cancel reasons: `declined`, `too_large`, `unsupported_version`, `update_required`. Others are ignored.

Check your upload against `maxPayloadBytes` (the size of the encrypted envelope). If it is too large,
cancel with `too_large` so the page can say why. If `info` itself is rate limited, send the upload anyway:
only a refused upload can show the reason on the web page.

Poll every `pollSeconds`. Give up after 15 network failures in a row.

## Several steps

A server whose `GET info` has `maxSteps` can take further forms into the same session, with no new QR
code, key or token. A server without it takes one. Read it before building the first form.

1. Upload the first form as usual, with `"flow": { "more": true }`, and collect the result.
2. Store the result. **Do not acknowledge it.**
3. `PUT sessions/{id}/settings?level={level}&step=2` with the same token and a new envelope. The
   server deletes the previous result and the page loads the new form.
4. Collect the result, and repeat with `step=3` and so on. After the last step, acknowledge.

From step 2 the authenticated data names the step: `configbridge:1:{sessionId}:{direction}:{step}`,
for example `…:settings:2` and `…:result:2`. Step 1 is as above. The matching code does not change.

Each result holds only what changed from the `values` of **that** step, and may be empty. A value you
pre-filled that was left alone is in no result, at that step or later. Merge each step's changes onto
the `values` you sent for it, check the merged settings, store them, and put what you have accepted
into the next form's `values`. To report a
problem, send the form again as the next step, with `errors` or a field's `error`.

Seal the envelope and store it with the step number before sending, so that a retry sends the same
bytes. After a restart, send a waiting upload before you poll.

| Answer to a step upload | Meaning |
| --- | --- |
| 204 | Sent, or this exact upload was already accepted |
| 400 `bad_request` | Not the next step number |
| 409 `not_ready` | The user has not saved the current step |
| 409 `already_used` | A different upload for this step. From step 2 on a server without `maxSteps`: store the result, acknowledge and start again |
| 409 `too_many_steps` | The session has had all `maxSteps` |
| 410 `cancelled` | The user cancelled or closed the page |
| 410 `expired` | The session ran out of time: start a new one at the step you had reached |

A step upload that is refused for size or a limit is shown on the page, like the first. After `too_large`,
send a smaller form as the same step number.

## Test requests

For a form with [test buttons](form-schema.md#test-buttons), on a server with `actions` in `features`.

1. Poll `GET sessions/{id}/result?tests=1` instead of `GET result`. When a test waits and nothing is
   saved, it answers 200 `{"test":{"n":1,"step":1,"envelope":{…}}}`. Otherwise it is as before. An
   older server ignores `tests`.
2. Open the envelope with the additional authenticated data
   `configbridge:1:{sessionId}:test:{step}:{n}`. The step is always named, also for step 1. It holds
   `{"configbridge":1,"action":"test-server","changes":[…]}`, with `changes` as in the result. Run
   each `n` once.
3. Seal `{"configbridge":1,"ok":true,"message":"…","errors":{"/path":"…"}}` with
   `configbridge:1:{sessionId}:test-answer:{step}:{n}`, and send it with the app token:
   `PUT sessions/{id}/test/answer?step={step}&n={n}`. 204 on success, 409 `not_ready` if the user has
   saved or asked again, which you can ignore.

A request and an answer are at most 16 KB each, and a session has up to 100 tests.

## Integration levels

`level` is the level of [UPDATING.md](../UPDATING.md) your client is at, as a whole number. It is sent
unencrypted. A server takes a missing or unreadable level as 1.

`GET info` gives `minimumLevel`; a server without it has no minimum. If yours is lower, do not upload:
cancel with `update_required` and tell the user to update the app. A first upload below the minimum
is refused with 403 `update_required`, and the web page says why. Show the error's `message` to the
user. If `info` fails because of rate limiting, upload anyway.

## Retries

Repeating an upload or acknowledgement with the same token and the same bytes succeeds. Keep the
sealed envelope and resend it unchanged: sealing again makes new bytes, which counts as a second
device.

## Session lifetime

| Phase | Lasts | Ends when |
| --- | --- | --- |
| waiting | 10 minutes | an app uploads |
| connected | 1 hour | the user saves |
| saved | 30 minutes | the app acknowledges |
| collected, cancelled, expired | 10 minutes | the record is deleted |

With several steps each form gets its hour again, and no new step is taken more than 12 hours after
the first upload.

Store the result before you acknowledge it. Treat `not_found` after a successful upload as expired.

## Errors

```json
{ "error": { "code": "rate_limited", "message": "…", "retryAfter": 30 } }
```

| Status | Code | Meaning |
| --- | --- | --- |
| 400 | `bad_request` | Not a version 1 envelope, or the upload was interrupted or too slow |
| 401 | `unauthorized` | Missing or wrong token |
| 403 | `update_required` | The app's integration level is below the server's `minimumLevel` |
| 404 | `not_found` | Unknown session |
| 409 | `already_used` | Another device uploaded first |
| 409 | `not_ready` | Wrong phase for this call |
| 410 | `collected`, `cancelled`, `expired` | The session has ended |
| 413 | `too_large` | The body exceeds `maxPayloadBytes` |
| 429 | `rate_limited`, `address_full`, `too_many_sessions` | A per-address limit. Honour `Retry-After` |
| 503 | `server_full` | A server-wide limit |

A server may block, for some minutes, an address that keeps being refused. It answers `rate_limited`
with a longer `Retry-After`. Requests carrying a valid token for a session in progress still work.
It also refuses, with 403 `forbidden`, a browser calling from a website that is not in
`ALLOWED_ORIGINS`.

## Web apps

Browsers may call the app endpoints above only from origins the server owner lists in
`ALLOWED_ORIGINS`.

## Versions

New optional properties, query parameters and field types do not change the version; ignore what you
do not know. A change that older apps cannot work with is a critical update: the server raises
`minimumLevel`, and refuses older apps with `update_required`. A new protocol version raises the number
in the QR code, the API path, the envelope and the payload, and a server supports the current and
previous versions.
