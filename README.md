# ConfigBridge

Set up a phone app from your computer. ConfigBridge shows a QR code, your app scans it, and the
app's settings appear in the browser. Edit them, press Save, and the app gets them back. Long API
keys never need typing on a phone.

Settings are encrypted on the phone and in the browser. The server cannot read them and writes
nothing to disk.

## Add ConfigBridge to your app

Start with [INTEGRATE.md](INTEGRATE.md). It is written for people and coding assistants. You need the
address of a running ConfigBridge server; its owner can give you that. You do not need to run one.

| You want to | Read |
| --- | --- |
| **Add ConfigBridge to an app** | [INTEGRATE.md](INTEGRATE.md) |
| Use the website | [docs/user-guide.md](docs/user-guide.md) |
| Write a client in any language | [docs/protocol.md](docs/protocol.md), [docs/form-schema.md](docs/form-schema.md) |

This repository holds only what you need to use the service. The server itself is private.

Licence for the contents of this repository: [MIT](LICENSE).
