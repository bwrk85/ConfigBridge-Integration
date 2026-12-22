# Add ConfigBridge to your app

Your app describes its own settings as a form, so the server needs no changes and no registration.

## What happens

1. The user opens a ConfigBridge website on a computer. It shows a QR code.
2. Your app scans it, shows the server's host name and asks before sending.
3. Your app uploads an encrypted copy of its settings and the form that describes them.
4. The user edits and presses Save.
5. Your app collects **only the changes**, asks the user to apply them, stores them and acknowledges.

The server address comes from the QR code. Do not hard-code it.

## Step 1: describe your settings

Build this object each time. The full rules are in [docs/form-schema.md](docs/form-schema.md).

```json
{
  "configbridge": 1,
  "app": { "id": "com.example.app", "name": "Example", "version": "1.0" },
  "form": { "sections": [ { "title": "Services", "groups": [ {
    "title": "Example Server", "collapsible": true, "toggle": "/services/exampleServer/enabled",
    "fields": [
      { "path": "/services/exampleServer/url", "type": "text", "label": "Address", "placeholder": "http://192.168.1.10:8080" },
      { "path": "/services/exampleServer/apiKey", "type": "secret", "label": "API key", "hint": "Settings, then General" }
    ] } ] } ] },
  "values": { "services": { "exampleServer": { "enabled": false, "url": "", "apiKey": "" } } }
}
```

Include every setting a user might want to change. Use `secret` for keys and passwords. Send only
values the form shows: anything else leaves your phone for no reason.

## Step 2: add the client

**Android (Kotlin, minimum SDK 26).** Copy
[clients/android/src/main/kotlin/io/configbridge](clients/android/src/main/kotlin/io/configbridge)
into your app. It has no third-party dependencies. Add the `INTERNET` permission. For the scanner,
`com.google.android.gms:play-services-code-scanner` needs no camera permission.

```kotlin
// Every call blocks: run this off the main thread.
val link = ConfigBridgeLink.parse(scannedText) ?: return showError("Not a ConfigBridge code")
if (!askUser("Send your settings to ${link.host}? Only continue if you are using that screen yourself.")) return

val session = ConfigBridgeSession(link)
securePrefs.put("configbridge", session.save())      // encrypted storage
session.upload(payload)                               // also reports app.name and the level, unencrypted
securePrefs.put("configbridge", session.save())      // now holds the sealed upload
showCode(session.matchingCode)                        // the web page shows the same 4 digits

val changes = session.awaitChanges(keepWaiting = { screenIsOpen })
    ?: return                                         // stopped waiting: restore() later
if (!askUser("Apply ${changes.size} changes?")) return session.cancel("declined")

val updated = applyChanges(currentSettings, changes, formPaths(payload.getJSONObject("form")))
store(updated)                                        // check types; store durably
session.acknowledge()                                 // only now does the server delete them
securePrefs.remove("configbridge")
```

If your app was closed while the user was editing, call `ConfigBridgeSession.restore(saved)` and
carry on from `awaitChanges`.

The server's owner keeps a usage log. It records each visitor's IP address and, if the app reports
it, the app's name and integration level. The Kotlin client reports `app.name`; use `upload(payload, reportName = false)`
to keep it private. Settings are never logged.

**Record the integration level.** Put this comment beside your ConfigBridge code, so it can be
updated later with [UPDATING.md](UPDATING.md):

```
ConfigBridge integration level: 2
```

**iOS, desktop, web or anything else.** Implement [docs/protocol.md](docs/protocol.md) and check your
encryption against [test-vectors/encryption.json](test-vectors/encryption.json). Web apps also need
the server owner to list their origin in `ALLOWED_ORIGINS`.

## Step 3: handle refusals

Show the message for each of these. With the Kotlin client they arrive as `ConfigBridgeException.code`.

| Code | Tell the user |
| --- | --- |
| `already_used` | Another device used this code. Do not enter anything on that page. Start again. |
| `expired` | The code expired. Refresh the page and scan again. |
| `cancelled` | Cancelled on the web page. |
| `too_large` | Your settings are too large for this server. |
| `update_required` | This app is too old to work with this server. Update the app. If there is no update, contact its developer. |
| `rate_limited`, `address_full`, `server_full` | The server is busy. Try again after `retryAfter` seconds. |

Network failures arrive as a plain `IOException`. `upload()` is safe to call again after one.

## Step 4: update your app's help

Say where the option is, that the user needs a ConfigBridge server and its address, and to scan only
a screen they are using.

## Checklist

- [ ] Check your form without a phone: save your payload as `payload.json`, open the website, then run
      `node examples/fake-app.mjs "<QR link>" payload.json`.
- [ ] Scan, edit every field type you use, save and confirm the values arrive.
- [ ] A setting you did not edit is unchanged afterwards.
- [ ] Declining on the phone shows "declined" on the page.
- [ ] Pressing Cancel on the page shows a message in your app.
- [ ] Scanning the same code twice shows "already used".
- [ ] Closing your app during editing, then reopening it, still collects the changes.
- [ ] No key, token or setting is written to your logs.
- [ ] The comment with the integration level is in your code.
