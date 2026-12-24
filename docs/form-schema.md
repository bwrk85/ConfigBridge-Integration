# Form schema, version 1

The machine-readable version is [schema/form.schema.json](../schema/form.schema.json).

```
payload.theme?          → { light?, dark?, font?, headingFont?, fontSize?, cornerRadius? }
payload.flow?           → { more?, title? }
payload.errors?         → text
payload.form.sort?      → a word or list (Order and sorting)
payload.form.sections[] → { title?, instructions?, links?, sort?, groups[] }
group   → { title?, id?, parent?, sort?, instructions?, links?, collapsible?, open?, toggle?, toggleDisplay?, fields[] }
field   → { path, type, label, hint?, placeholder?, default?, maxLength?, options?, min?, max?, step?,
            display?, dateFormat?, timeFormat?, weekStart?, readOnly?, required?, format?, error? }
```

`path` and `toggle` are JSON Pointers into `values`. Each may be used once. `toggle` points at a
true/false value and draws an On/Off switch on the group.

`type` says what the value is. `display` only says how to show it, so a server that does not know a
`display` still lets the user edit the setting with the plain control.
[examples/all-options.json](../examples/all-options.json) uses every option below.

| You want | `type` | `display` | Value | Notes |
| --- | --- | --- | --- | --- |
| Text box | `text` | | string | |
| Large text box | `text` | `multiline` | string | Keeps line breaks |
| Password or key | `secret` | | string | Hidden, with Show and Hide |
| Date with a date picker | `text` | `date` | `YYYY-MM-DD` | `dateFormat`, `weekStart` |
| Time | `text` | `time` | `HH:MM`, 24 hour | `timeFormat`: `24h` (default) or `12h` |
| Colour with a picker | `text` | `color` | `#rrggbb` | |
| Email, web address, phone number | `text` | `email`, `url`, `phone` | string | Suits the keyboard. Not checked |
| Checkbox | `checkbox` | | true or false | |
| Toggle switch | `checkbox` | `toggle` | true or false | |
| Drop-down menu | `select` | | string, number or true/false | `options: [{ "value": …, "label": "…" }]` |
| Radio buttons | `select` | `radio` | as above | Up to 20 options, then a menu |
| Number box | `number` | | number | `min`, `max`, `step` |
| Slider | `number` | `slider` | number | Needs `min` and `max` |
| List, one per line | `lines` | | list of strings | |
| Several tick boxes | `lines` | `checkboxes` | list of strings | `options` as for `select`, but values come back as text |

### Groups

`collapsible: true` makes a group a menu that opens and closes. It starts closed unless `open` is
true. A group `toggle` is drawn as a switch; `toggleDisplay: "checkbox"` draws a tick box instead.

### Sub menus

Groups stay in one flat list. Give a group an `id`, and put `"parent": "<that id>"` on another group
**in the same section** to show it inside. Add `collapsible` to each menu that should open and close.

```json
"groups": [
  { "id": "network", "title": "Network", "collapsible": true, "fields": [] },
  { "parent": "network", "title": "Network proxy", "collapsible": true,
    "fields": [ { "path": "/network/proxy", "type": "text", "label": "Proxy address" } ] }
]
```

- A menu shows its own settings first, then its sub menus. A menu may have `fields: []`.
- A top group may have 3 levels of sub menus below it.
- A `parent` that is missing, in another section, in a loop or too deep is ignored, and the group is
  shown at the top. If two groups have one `id`, the first has it. Nothing is refused.
- A menu switched off with its `toggle` also switches off the `required` and `format` checks in its
  sub menus.
- A menu with something to correct, or with your app's `error`, is opened for the user.

**A server older than sub menus** ignores `id` and `parent` and shows every group on one level, with
every setting still editable. So give each group a title that makes sense by itself ("Network proxy",
not "Proxy"), and send sub menus straight after their parent. Such a server from version 0.1.0 still
checks `required` and `format` in a sub menu whose parent is switched off. Do not put those in a sub
menu of a switchable menu unless your app can live with that.

### Order and sorting

Sections, menus and settings are shown in the order you send them. To have the page sort them, add
`sort` to `form` (everything), to a section or to a group. A menu follows the sorting of the menu
above it unless it has its own, so each sub menu can be sorted differently.

| `sort` | Order |
| --- | --- |
| `app` | As sent. Use it to stop a menu following the sorting above it |
| `az`, `za` | By `title` or `label`. Numbers count as numbers, so 2 comes before 10. Untitled go last |
| `on-first` | Groups switched on, and ticked boxes. A group without a `toggle` counts if anything inside does |
| `required-first` | What has a `required` setting that can be edited |
| `attention-first` | What has your app's `error`, or a `required` setting still blank |

- Required settings in a menu that is switched off, or below one, do not count. An `error` always does.
- Give a list of up to 3 to sort by one and then another: `["on-first", "az"]`.
- Ties keep the order sent. Words the server does not know are ignored.
- A menu's settings and its sub menus are sorted separately; settings still come first.
- `form.sort` also orders the sections, by `title`. A section's own `sort` orders what is inside it.
  To sort only the sections, give `form.sort` and `"sort": "app"` on each section.
- Sorting happens when the form appears, so nothing moves while the user edits. With several steps,
  each new form is sorted afresh.
- A server older than sorting shows the order sent, so send the order you would most like.

### Dates

The value is always `YYYY-MM-DD`. `dateFormat` is only how the page shows it and accepts typing. Use
the order your app and its users expect, from these parts, with one each of day, month and year, and
space, `/`, `-`, `.` or `,` between them:

| Part | Shows | | Part | Shows |
| --- | --- | --- | --- | --- |
| `D` | 5 | | `MMM` | Mar |
| `DD` | 05 | | `MMMM` | March |
| `M` | 3 | | `YYYY` | 2027 |
| `MM` | 03 | | | |

Examples: `DD/MM/YYYY`, `MM/DD/YYYY`, `YYYY-MM-DD`, `D MMM YYYY`. The default, also used for a format
that breaks these rules, is `D MMMM YYYY`. Month names are English. `weekStart` is `monday` (default)
or `sunday`.

If your app stores timestamps or another form, convert to `YYYY-MM-DD` when building the form and back
when applying changes. A value that is not a date is shown as it is and left alone unless edited.
Clearing a date or time returns `""`. A date or time box ignores `placeholder` and shows an example
of its own format. In a `12h` box, an hour from 1 to 12 must be typed with am or pm.

### Guided setup

For settings that need the user to do something by hand. All of it is optional.

**Show these only to a server whose `GET info` has `maxSteps`.** An older one ignores everything in
this section, which leaves a form with no guidance.

| Key | On | What it does |
| --- | --- | --- |
| `instructions` | section, group | Text above the settings. Line breaks are kept. Cut off after 8,000 characters |
| `links` | section, group | `[{ "label": …, "url": … }]`, at most 10. `http` or `https`, including addresses on the user's network. Opens in a new tab, with the address shown under the label |
| `readOnly` | field | The value is shown with a Copy button and is never returned. A `secret` keeps Show and Hide, and can be copied while hidden |
| `required` | field | Blank blocks Save. A `checkbox` must be ticked |
| `format` | `text`, `secret` | `email`, `url`, `host`, `ipv4` or `port`. A blank optional field passes |
| `error` | field | What your app found wrong with this value. Disappears when the user edits it |
| `errors` | payload | What your app found wrong with the step as a whole |
| `flow` | payload | `{ "more": true, "title": "Step 1 of 3" }`. With `more`, the button reads "Save and continue" and the page waits for your next form. See [Several steps](protocol.md#several-steps) |

A link with another scheme, or with a user name in it, is shown as plain text. In a group switched
off with its `toggle`, `required` and `format` are not checked. A server older than these options
shows a `readOnly` setting as an editable box, so **ignore changes to read-only paths** (the Kotlin
client has `withoutReadOnly`). A `required` `select` with no value or default starts unchosen. `display`
still checks nothing: use `format` for that. There are no custom patterns: check anything else in
your app and send the form back with `error`.

[examples/guided-setup-1.json](../examples/guided-setup-1.json) and
[guided-setup-2.json](../examples/guided-setup-2.json) are two steps of one setup.

### Theme

Give the page your app's look with `theme`, at the top level of the payload. Every part is optional;
what you leave out looks as it normally does. Leave out `theme` for the standard page.

| Key | What it colours or sets | Matching CSS you might have | Android (Material 3) |
| --- | --- | --- | --- |
| `background` | The page | `body { background }` | `background` |
| `surface` | Cards and boxes | card background | `surface` |
| `text` | Text | `body { color }` | `onSurface` |
| `mutedText` | Hints | secondary text colour | `onSurfaceVariant` |
| `border` | Lines round cards and boxes | border colour | `outlineVariant` |
| `accent` | Buttons, switches, ticks | primary or link colour | `primary` |
| `accentText` | Text on a button | primary button text | `onPrimary` |
| `font`, `headingFont` | Text and headings | `font-family` | font family name |
| `fontSize` | Base size in pixels, 14 to 20 | `body { font-size }` | |
| `cornerRadius` | Rounded corners, 0 to 24 | `border-radius` | corner size |

Colours go in `light` and `dark`, matching the browser's setting. If your app has one look, give that
one set (`dark` for a dark app) and include `background` and `surface`: it is then used in both.

Rules, so that the page always stays readable:

- Colours are `#RGB` or `#RRGGBB`. CSS functions, names and transparency are not accepted.
- `text`, `mutedText` and `accent` need a contrast of at least 4.5:1 against both `background` and
  `surface`, and `accentText` against `accent`. A colour set that fails, after your colours are
  combined with the standard ones, is not used at all.
- Fonts are names, in order of preference, of fonts installed on the **computer**, not the phone.
  Nothing is downloaded. Use letters, digits, spaces and hyphens.
- The page does not accept CSS. The matching code, warnings, Save and Cancel keep their own font.


## Rules

- A default is shown when a value is missing. It is returned only if the user changes the field.
- Only changed fields are returned, so keep the `values` you sent
  ([Only changes come back](../INTEGRATE.md#only-changes-come-back)). Clearing text returns `""`;
  clearing a number returns a `remove`.
- A select keeps a current value that is not among its options, and tick boxes keep list entries that
  are not among theirs.
- A server older than these options ignores `display` and `theme`: a date is then a plain text box,
  so check what comes back.
- An unknown type shows its label only and is left unchanged.
- All text is shown as plain text.
- `min`, `max`, `step` and `maxLength` guide the browser. **Your app must still check every value.**
- Version 1 cannot add or remove repeated entries, such as a second server of the same kind.

## Limits

32 sections, 200 groups (sub menus included), 1,000 fields, 200 options per select, and 2,000 characters for each title,
label, hint and placeholder. The whole encrypted upload must fit the server's `maxPayloadBytes`
(256 KB unless changed).
