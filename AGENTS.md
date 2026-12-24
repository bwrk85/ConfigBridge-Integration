# Instructions for coding assistants

To add ConfigBridge to an app, follow [INTEGRATE.md](INTEGRATE.md) from top to bottom, including its
checklist. If the app already uses ConfigBridge, follow [UPDATING.md](UPDATING.md) instead. Everything you need is in this repository. You do not need to change or redeploy the
ConfigBridge server.

**Only the settings the user altered come back**, never the whole form. Keep what you sent, including
anything you pre-filled, and design storage around that
([Only changes come back](INTEGRATE.md#only-changes-come-back)).

Do not stop at connecting the app. Make the page suit it: choose a control for every setting
([how](INTEGRATE.md#choose-a-control-for-every-setting)), follow the app's menus and order, send the app's date and time formats, and
send its own colours and font as `theme` ([how](INTEGRATE.md#match-your-apps-look)).
