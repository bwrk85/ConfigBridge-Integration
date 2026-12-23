# ConfigBridge

Set up a phone app from your computer. ConfigBridge shows a QR code, your app scans it, and the
app's settings appear in the browser. Edit them, press Save, and the app gets them back. Long API
keys never need typing on a phone.

Settings are encrypted on the phone and in the browser. The server cannot read them and never
writes them to disk.

## Recommended prompt for a coding assistant

Open your app's project in your coding assistant and paste this. The server address is not part of
it: get that from the server's owner, and give it to the assistant when it asks.

```text
Add ConfigBridge to this app, so that its settings can be edited on a computer by scanning a QR code.

1. Get the instructions by cloning https://github.com/bwrk85/ConfigBridge-Integration.git into a
   temporary folder outside this project. If you cannot clone it, read the files from
   https://raw.githubusercontent.com/bwrk85/ConfigBridge-Integration/main/ starting with INTEGRATE.md.
   You do not need the repository added to your project settings.
2. Follow INTEGRATE.md from top to bottom, including its checklist. Tell me which checks you could
   not run.
3. Include every setting a user might want to change. If this app already has a web-based settings
   page, ConfigBridge replaces it: keep every setting it offers, and ask me before removing it.
4. Ask me for the ConfigBridge server address when you need it. Do not guess it, and do not write it
   into the code or any file you commit: the app reads it from the QR code.
5. You do not need to run, change or redeploy the ConfigBridge server.
6. Make the page suit this app: choose the control that matches each setting, use the app's date
   format, and theme it with the app's own colours and font. Tell me what you chose.
```

## Already added? Update to the latest patch

Open your app's project in your coding assistant and paste this.

```text
Update this app to the latest ConfigBridge patch.

1. Get the instructions by cloning https://github.com/bwrk85/ConfigBridge-Integration.git into a
   temporary folder outside this project. If you cannot clone it, read the files from
   https://raw.githubusercontent.com/bwrk85/ConfigBridge-Integration/main/ starting with UPDATING.md.
   You do not need the repository added to your project settings.
2. Follow UPDATING.md from top to bottom. Tell me which checks you could not run, and whether any
   update you applied is marked critical, so that I release a new version of the app.
3. Keep every setting and behaviour the app already has.
4. Look at every new feature the updates bring, including optional ones, and use each one that suits
   this app's design. Tell me what you used, and what you left out and why.
5. Keep the ConfigBridge page's layout as close as possible to this app's own settings screens: the
   same sections, groups, order, names and kinds of control, so that users recognise where
   everything is.
6. You do not need to run, change or redeploy the ConfigBridge server.
```

## Add ConfigBridge to your app

Start with [INTEGRATE.md](INTEGRATE.md). It is written for people and coding assistants. You need the
address of a running ConfigBridge server; its owner can give you that. You do not need to run one.

| You want to | Read |
| --- | --- |
| **Add ConfigBridge to an app** | [INTEGRATE.md](INTEGRATE.md) |
| **Update an app that already uses it** | [UPDATING.md](UPDATING.md) |
| Use the website | [docs/user-guide.md](docs/user-guide.md) |
| Write a client in any language | [docs/protocol.md](docs/protocol.md), [docs/form-schema.md](docs/form-schema.md) |

This repository holds only what you need to use the service. The server itself is private.

Licence for the contents of this repository: [MIT](LICENSE).
