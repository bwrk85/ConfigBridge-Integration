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
{ "configbridge": 1, "app": { "id": "…", "name": "…", "version": "…" }, "form": { }, "values": { } }
```

See [form-schema.md](form-schema.md). The result:

```json
{ "configbridge": 1, "changes": [
  { "path": "/services/exampleServer/apiKey", "op": "set", "value": "…" },
  { "path": "/services/exampleServer/port", "op": "remove" }
] }
```

`path` is a JSON Pointer (RFC 6901). Apply only paths that were in your form, refuse the segments
`__proto__`, `constructor` and `prototype`, create missing parent objects, and check each value's type.

## Calls an app makes

| Call | Token | Success |
| --- | --- | --- |
| `GET info` | none | 200 `{"protocolVersions":[1],"maxPayloadBytes":262144,"pollSeconds":2}` |
| `PUT sessions/{id}/settings` | app (this registers it) | 204. Body: the envelope |
| `GET sessions/{id}/result` | app | 200 envelope, or 204 if not saved yet |
| `POST sessions/{id}/result/ack` | app | 204. The server deletes the result |
| `POST sessions/{id}/cancel` | app, or none before the upload | 204. Body: `{}` or `{"reason":"declined"}` |
| `GET /healthz` (from the server root path) | none | 200 `ok` |

Cancel reasons: `declined`, `too_large`, `unsupported_version`. Others are ignored.

Check your upload against `maxPayloadBytes` (the size of the encrypted envelope). If it is too large,
cancel with `too_large` so the page can say why. If `info` itself is rate limited, send the upload anyway:
only a refused upload can show the reason on the web page.

Poll every `pollSeconds`. Give up after 15 network failures in a row.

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

Store the result before you acknowledge it. Treat `not_found` after a successful upload as expired.

## Errors

```json
{ "error": { "code": "rate_limited", "message": "…", "retryAfter": 30 } }
```

| Status | Code | Meaning |
| --- | --- | --- |
| 400 | `bad_request` | Not a version 1 envelope, or the upload was interrupted or too slow |
| 401 | `unauthorized` | Missing or wrong token |
| 404 | `not_found` | Unknown session |
| 409 | `already_used` | Another device uploaded first |
| 409 | `not_ready` | Wrong phase for this call |
| 410 | `collected`, `cancelled`, `expired` | The session has ended |
| 413 | `too_large` | The body exceeds `maxPayloadBytes` |
| 429 | `rate_limited`, `address_full`, `too_many_sessions` | A per-address limit. Honour `Retry-After` |
| 503 | `server_full` | A server-wide limit |

## Web apps

Browsers may call the app endpoints above only from origins the server owner lists in
`ALLOWED_ORIGINS`.

## Versions

New optional properties and field types do not change the version; ignore what you do not know. A
breaking change raises the number in the QR code, the API path, the envelope and the payload. A
server supports the current and previous versions.
