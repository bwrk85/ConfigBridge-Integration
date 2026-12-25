# Update an app that already uses ConfigBridge

Updates are backward compatible: an updated app also works with an older server. They are optional,
unless a level below is marked **critical**.

## Critical updates

Now and then a change, such as a security fix, cannot work with older apps. Its level is then marked
**critical**, and servers running it refuse apps below that level with `update_required`. Their users
are told to update the app. Apply the update, then release a new version of your app. No level is
critical yet.

## 1. Find the level your app is at

Search your code for `ConfigBridge integration level` and `CONFIGBRIDGE_INTEGRATION_LEVEL`. If you
find neither, but the app uses ConfigBridge, it is at **level 1**.

## 2. Apply every level above yours, in order

### Level 2: report the app's name and level, and handle `update_required`

The server's owner can now see which apps use the server, and your app can tell its user when a
future critical update makes it too old.

- **Kotlin client:** replace your copy of `io/configbridge` with
  [the current one](clients/android/src/main/kotlin/io/configbridge). Keep the same package, or
  reapply your package name. No other changes to the upload call: `upload()` reports `app.name` and the level. If you edited
  your copy, carry those edits over. Show the message of a `ConfigBridgeException` whose code is
  `update_required`.
- **Your own client:** add `?level=2&app=` and the percent-encoded `app.name` to the address of the
  settings upload. Before uploading, if `GET info` has a `minimumLevel` above yours, cancel with
  `update_required` and tell the user to update the app. Show the server's message if the upload is
  refused with `update_required`. See [docs/protocol.md](docs/protocol.md#integration-levels).

The name and level are sent unencrypted. If your app's privacy notes say what leaves the phone, add
the name. To keep it private, use `upload(payload, reportName = false)` or leave `app` out. Send the
level either way.

### Level 3: choose how each setting looks, and match your app's colours

The page can now show switches, radio buttons, groups of tick boxes, date and time boxes, sliders,
colour pickers, large text boxes and your app's colours and fonts.

**Raising the number is not enough: apply these to the app's existing form.**

These show only on a server **newer than version 0.0.6**. You do not update the server, but ask its
owner which version it runs before testing: an older one shows the plain controls and standard colours.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge), as for level 2. Your own
   client: send `level=3`.
2. **Controls.** Go through **every** setting in your form and change it to the control that matches
   the app's own screen, using [the table in INTEGRATE.md](INTEGRATE.md#choose-a-control-for-every-setting).
   Keep every `path`. How the app **stores** a value does not change, but the form's `type` and the
   value you upload may: convert when building the form and convert back when applying changes. For
   example, a date stored as a number is sent as `"type": "text"` with `YYYY-MM-DD`, and an Android
   colour integer as `#rrggbb` (restore its transparency yourself, and check what was typed). Ticked
   boxes always come back as text, even if the option values are numbers. Remove any `placeholder`
   from date and time boxes: the page writes its own.
3. **Dates and times.** For each, send `YYYY-MM-DD` or `HH:MM`, set `dateFormat` or `timeFormat` to
   what the app shows, and convert the returned value back to how the app stores it. Keep checking
   what comes back: an older server accepts any text.
4. **Theme.** Add `theme` from the app's own colours and font, as in
   [Match your app's look](INTEGRATE.md#match-your-apps-look). Include dark colours if the app has them.
5. **Tell the app's owner** which control you chose for each setting, the date format, and where the
   theme colours came from.

An older server ignores all of this and shows the plain controls.

### Level 4: guided, multi-step setup

The page can now show instructions, links and values to copy, check required fields and formats, and
take several forms in one session. An app that only lets the user edit its settings needs nothing
here beyond the new client and level.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge). Saved sessions from level 3
   restore unchanged. Your own client: send `level=4`, and for several steps follow
   [docs/protocol.md](docs/protocol.md#several-steps).
2. **Only if your app has a setup with manual steps**, build it as in
   [INTEGRATE.md](INTEGRATE.md#guided-multi-step-setup). Check `maxSteps` first: a server without it
   ignores the instructions and checks.
3. **Keep checking what comes back**, and ignore changes to read-only paths.

### Level 5: sub menus and sorting

The page can now show menus inside menus, and sort any of them.

**These show only on a server newer than version 0.1.0.** An older one ignores them and shows every
group on one level in the order sent, with every setting editable.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge). Nothing else changes, and saved
   sessions restore unchanged. Your own client: send `level=5`.
2. **Menus.** Compare your form with the app's own settings screens. Where the app has a screen or
   panel inside another, give the outer group an `id` and the inner one `parent`
   ([Sub menus](docs/form-schema.md#sub-menus)). Keep every `path`.
3. **Order.** Send everything in the app's own order. Where the app sorts a list, add `sort`
   ([Order and sorting](docs/form-schema.md#order-and-sorting)).
4. **Tell the app's owner** which menus you nested and how each is sorted.

### Level 6: keep what you sent, because only changes come back

The server has not changed: the result has only ever held the settings the user altered. Apps that
expected every field back have lost pre-filled values, so check yours. This works with every server.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge). Only the level changes, and
   saved sessions restore unchanged. Your own client: send `level=6`.
2. **Read [Only changes come back](INTEGRATE.md#only-changes-come-back)** and check the code that
   handles the result against every point in it, including each step of a guided setup.
3. **Keep a copy of what you send** in encrypted storage until you acknowledge, and build the final
   settings from it as described. Never treat a missing path as empty.
   With several steps, do this on **every** step, starting with the first: see
   [Guided setup](INTEGRATE.md#guided-multi-step-setup). No later step returns what an earlier one
   left out.
4. **Test it.** Pre-fill a value you have not stored, press Save without touching it, and confirm the
   app has it.

### Level 7: the page lists the changes before sending them

The server now shows the user what they changed and asks them to confirm. **Apps need no change for
this.** It works on servers newer than version 0.1.2.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge). Only the level changes, and
   saved sessions restore unchanged. Your own client: send `level=7`.
2. **Decide who reviews.** Leave the page's list on unless your app already shows the changes clearly
   before applying them and the owner prefers one review. Then add `"review": false` to the payload
   ([Checking changes](docs/form-schema.md#checking-changes-before-they-are-sent)). Either way, keep
   asking on the phone before applying.
3. **Help search.** Give settings and groups clear titles and hints: forms with more than 10
   settings can now be searched.

### Level 8: encrypted backup and restore

The page can now save the settings it shows to a password-protected file, and fill a later session
from one. **Apps need no change for this.** It works on servers newer than version 0.1.2.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge). Only the level changes. Your
   own client: send `level=8`.
2. **Give your app an `id`** in `app`, so a backup is only restored into your app.
3. **Leave out what belongs to one phone**, such as a device ID or a sign-in token for this install:
   add `"backup": false` to the field ([Backup](docs/form-schema.md#backup-and-restore)).

### Level 9: show-when rules and file fields

The page can now show a setting only when it matters, and take a small file.

**Both need a server with `features` in `GET info` (newer than version 0.1.2).** Check it before
using them: the Kotlin client has `session.features()`.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge). Saved sessions restore
   unchanged. Your own client: send `level=9`.
2. **Show-when.** Where your app shows a setting only after another is chosen, add `showIf`
   ([Show-when rules](docs/form-schema.md#show-when-rules)). Without `showIf` in `features`, do not
   mark such a setting `required`.
3. **Files.** Where your app imports a certificate, key or config file, and `features` has `file`,
   add a `file` field ([Files](docs/form-schema.md#files)). Send only its name and size. When a
   change arrives, decode `data` from base64, check it, and never use `name` as a path.
4. **Tell the app's owner** which settings are now conditional and which files can be sent.

### Level 10: test connection buttons

The page can now ask your app to check settings before they are saved.

**Needs `actions` in `features`.** Without it, leave the buttons out.

1. **Client.** Kotlin: replace your copy of `io/configbridge` with
   [the current one](clients/android/src/main/kotlin/io/configbridge). `awaitChanges` and `poll` take
   an optional `onTest`; calls without it behave as before. Your own client: send `level=10`, and
   follow [Test requests](docs/protocol.md#test-requests).
2. **Buttons.** Where your app can check something, such as that a server answers with a key, add
   `actions` to that group ([Test buttons](docs/form-schema.md#test-buttons)).
3. **Ask before testing.** Show the address on the phone before the first test of a session, and
   again when it changes. Save nothing during a test.
4. **Tell the app's owner** which buttons you added and what each contacts.

## 3. Use the new features, and match your app's layout

Look at every new feature in the levels you applied, including optional ones, and use each one that
suits your app's design. Then compare the page with your app's own settings screens and keep its
layout as close to them as you can: the same sections, groups, order, names and kinds of control.
People find a setting faster where they expect it. Keep every `path`. Tell the app's owner what you
used, and what you left out and why.

## 4. Record the new level and check

Write `ConfigBridge integration level: 10` in a comment beside your ConfigBridge code. Then run the
checklist at the end of [INTEGRATE.md](INTEGRATE.md#checklist).
