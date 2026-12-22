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

## 3. Record the new level and check

Write `ConfigBridge integration level: 2` in a comment beside your ConfigBridge code. Then run the
checklist at the end of [INTEGRATE.md](INTEGRATE.md#checklist).
