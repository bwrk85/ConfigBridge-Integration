# Add ConfigBridge to your app

Your app describes its own settings as a form, so the server needs no changes and no registration.

## What happens

1. The user opens a ConfigBridge website on a computer. It shows a QR code.
2. Your app scans it, shows the server's host name and asks before sending.
3. Your app uploads an encrypted copy of its settings and the form that describes them.
4. The user edits, presses Save and confirms the list of changes.
5. Your app collects **only the changes**, asks the user to apply them, stores them and acknowledges.

**The result is never the whole form.** A setting the user did not edit is not sent back, even if your
app filled it in for them. Your app must remember what it sent. Read
[Only changes come back](#only-changes-come-back) before designing how settings are stored.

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

### Choose a control for every setting

Make the page work like your app's own settings screen. Go through each setting and set `type` and,
where it helps, `display` as listed in [docs/form-schema.md](docs/form-schema.md):

| If in your app it is | Send |
| --- | --- |
| A switch | `checkbox` with `"display": "toggle"` |
| A tick box | `checkbox` |
| A few choices shown together | `select` with `"display": "radio"` |
| A drop-down, or many choices | `select` |
| Several choices at once | `lines` with `"display": "checkboxes"` |
| A password, token or key | `secret` |
| A date | `text` with `"display": "date"` and a `dateFormat` |
| A time | `text` with `"display": "time"` and a `timeFormat` |
| A slider | `number` with `"display": "slider"`, `min` and `max` |
| Long text | `text` with `"display": "multiline"` |
| A colour, email, web address or phone number | `text` with that `display` |

Put related settings in groups, and use `"collapsible": true` where your app has sections that open
and close, or where the page would otherwise be long.

**Follow your app's menus.** Where one settings screen sits inside another, nest the groups with `id`
and `parent` ([Sub menus](docs/form-schema.md#sub-menus)). Send everything in the order your app shows
it, and add `sort` where the app sorts a list ([Order and sorting](docs/form-schema.md#order-and-sorting)).

**Dates.** Send the value as `YYYY-MM-DD` and set `dateFormat` to what your app shows, such as
`DD/MM/YYYY`. Convert the returned value back to how you store it.

### Match your app's look

Add `theme` to the payload, using the colours and font your app already defines. Take them from its
theme files or stylesheet; do not invent them. Anything left out keeps the standard look. See
[Theme](docs/form-schema.md#theme) for the rules.

**Read each set of colours from its own mode**, not from whichever mode the app is in now: day
colours go in `light` and night colours in `dark`. An app that only has a dark look sends only `dark`.
**Send all seven colours** in each set. Any you leave out come from the standard page, and the mix can
fail the contrast rules, which drops the whole set.

A web app can read its CSS. Call this once with each of its stylesheet's light and dark values in force
(for example, on an element that carries the theme's class):

```js
function colours(element) {
  const css = getComputedStyle(element);
  const colour = (name) => css.getPropertyValue(name).trim();   // must be #rgb or #rrggbb
  return {
    background: colour('--page'), surface: colour('--card'), border: colour('--border'),
    text: colour('--text'), mutedText: colour('--muted'),
    accent: colour('--brand'), accentText: colour('--brand-text'),
  };
}
payload.theme = { light: colours(lightElement), dark: colours(darkElement), font: ['Inter', 'sans-serif'] };
```

`--page` and the other names stand for your own. An Android app can read day and night resources,
whichever the phone is using:

```kotlin
fun colours(context: Context, night: Int): JSONObject {
    val config = Configuration(context.resources.configuration)
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    val themed = context.createConfigurationContext(config)
    fun hex(id: Int) = "#%06X".format(themed.getColor(id) and 0xFFFFFF)
    return JSONObject()
        .put("background", hex(R.color.background)).put("surface", hex(R.color.surface))
        .put("border", hex(R.color.outline)).put("text", hex(R.color.on_surface))
        .put("mutedText", hex(R.color.on_surface_variant))
        .put("accent", hex(R.color.primary)).put("accentText", hex(R.color.on_primary))
}

payload.put("theme", JSONObject()
    .put("light", colours(context, Configuration.UI_MODE_NIGHT_NO))
    .put("dark", colours(context, Configuration.UI_MODE_NIGHT_YES)))
```

If the colours are defined in code (Jetpack Compose), take them from the light and dark colour schemes.

[examples/all-options.json](examples/all-options.json) is a complete payload using every option.

### Only changes come back

The result lists the settings the user **altered**, and nothing else. Take this payload, where the app
suggested an address it found and the user typed only the key:

```json
{ "sent":     { "url": "http://192.168.1.10:8080", "apiKey": "" },
  "returned": [ { "path": "/apiKey", "op": "set", "value": "abc123" } ] }
```

The address is not returned. The app still has to save it.

- **Keep the `values` you sent** until you have stored the result and acknowledged. Save them in
  encrypted storage with the session, as your app may be closed while the user edits.
- **The final form is what you sent with the changes applied on top.** A missing path means
  "unchanged", never "empty" or "removed". Only `"op": "remove"` removes a value.
- **Save what you pre-filled.** Anything you put in the form that your app has not stored yet, such as
  a suggested, detected or generated value, must be saved from your copy when the user does not change
  it. For settings you already store, apply the changes to the stored ones.
- **Put every value the page shows in `values`.** A field's `default`, an unticked box for a missing
  value and the first option of a menu with no value are shown, but not returned unless changed.
- **An empty list of changes is a normal result.** The user accepted the form as it was, so your
  pre-filled values still need saving.
- **Check `required` settings against the final form**, not against the list of changes.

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
securePrefs.put("configbridge-sent", payload.toString())  // only changes come back: keep this
session.upload(payload)                               // also reports app.name and the level, unencrypted
securePrefs.put("configbridge", session.save())      // now holds the sealed upload
showCode(session.matchingCode)                        // the web page shows the same 4 digits

val changes = session.awaitChanges(keepWaiting = { screenIsOpen })
    ?: return                                         // stopped waiting: restore() later
if (!askUser("Apply ${changes.size} changes?")) return session.cancel("declined")

val sent = JSONObject(securePrefs.get("configbridge-sent"))
val form = sent.getJSONObject("form")
// Your function: the stored settings, plus every value you pre-filled that is not stored yet.
val before = withPrefilled(currentSettings, sent.getJSONObject("values"))
val updated = applyChanges(before, withoutReadOnly(changes, form), formPaths(form))
store(updated)                                        // check types; store durably
session.acknowledge()                                 // only now does the server delete them
securePrefs.remove("configbridge")
securePrefs.remove("configbridge-sent")
```

If your app was closed while the user was editing, call `ConfigBridgeSession.restore(saved)`, read
your copy of what you sent, and carry on from `awaitChanges`.

The server's owner keeps a usage log. It records each visitor's IP address and, if the app reports
it, the app's name and integration level. The Kotlin client reports `app.name`; use `upload(payload, reportName = false)`
to keep it private. Settings are never logged.

### Guided, multi-step setup

Use this when setting something up needs the user to act: read instructions, open a page, copy a
value into another program, paste one back. Add `instructions`, `links`, `readOnly`, `required` and
`format` to the form ([Guided setup](docs/form-schema.md#guided-setup)). Plain settings editing needs
none of this.

```kotlin
val guided = session.maxSteps() > 1          // false: an older server, so show the guidance in your app
session.upload(step1)                        // with "flow": { "more": true }
saveTogether(session.save(), step1)          // the session and the form you sent, in one write
val changes = session.awaitChanges() ?: return   // only what was altered on this step
val form = step1.getJSONObject("form")
val before = withPrefilled(currentSettings, step1.getJSONObject("values"))
val answers = applyChanges(before, withoutReadOnly(changes, form), formPaths(form))
store(answers)                               // first: the next send deletes the result from the server
val step2 = buildStep2(answers)              // your next form, with the merged values in its "values"
session.prepareNextStep(step2)
saveTogether(session.save(), step2)
session.sendNextStep()                       // same QR code, same matching code
// … awaitChanges() again, and after the last step:
session.acknowledge()
```

**Each step returns only what was altered on that step.** A value you pre-filled on step 1 that the
user left alone is not in step 1's result, and no later step returns it either. After every step,
including the last:

1. Apply that step's changes to the `values` you sent for **that step**, as in
   [Only changes come back](#only-changes-come-back).
2. Store the merged result, including untouched pre-filled values. An empty list is a normal step.
3. Build the next form from the merged values, also when you send the same step again with `errors`.
4. Replace your saved copy with the next form, together with the session. If your app restarts, use
   that copy to read the result.

A `ConfigBridgeException` from `sendNextStep` with code `cancelled` means the user closed the page.
[Several steps](docs/protocol.md#several-steps) lists the other codes. Try it without a phone with
`node examples/fake-app.mjs "<QR link>" examples/guided-setup-1.json examples/guided-setup-2.json`.

**Record the integration level.** Put this comment beside your ConfigBridge code, so it can be
updated later with [UPDATING.md](UPDATING.md):

```
ConfigBridge integration level: 10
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
- [ ] Every setting uses the control that matches your app, and dates show in your app's format.
- [ ] The page has your app's colours, in light and dark. If it looks standard, first check that the
      server is newer than version 0.0.6, then the contrast rules.
- [ ] A setting you did not edit is unchanged afterwards.
- [ ] A value your app pre-filled and you did not edit is saved, including when you press Save without
      editing anything, and after your app was closed and reopened.
- [ ] Declining on the phone shows "declined" on the page.
- [ ] Pressing Cancel on the page shows a message in your app.
- [ ] Scanning the same code twice shows "already used".
- [ ] Closing your app during editing, then reopening it, still collects the changes.
- [ ] No key, token or setting is written to your logs.
- [ ] The comment with the integration level is in your code.
