# Form schema, version 1

The machine-readable version is [schema/form.schema.json](../schema/form.schema.json).

```
payload.form.sections[] → { title?, groups[] }
group   → { title?, collapsible?, toggle?, fields[] }
field   → { path, type, label, hint?, placeholder?, default?, maxLength?, options?, min?, max?, step? }
```

`path` and `toggle` are JSON Pointers into `values`. Each may be used once. `toggle` points at a
true/false value and draws an On/Off switch on the group.

| Type | Value | Notes |
| --- | --- | --- |
| `text` | string | |
| `secret` | string | Hidden, with a Show button |
| `checkbox` | true or false | |
| `select` | string, number or true/false | Needs `options: [{ "value": …, "label": "…" }]` |
| `number` | number | `min`, `max`, `step` |
| `lines` | list of strings | One per line |

## Rules

- A default is shown when a value is missing. It is returned only if the user changes the field.
- Only changed fields are returned. Clearing text returns `""`; clearing a number returns a `remove`.
- A select keeps a current value that is not among its options.
- An unknown type shows its label only and is left unchanged.
- All text is shown as plain text.
- `min`, `max`, `step` and `maxLength` guide the browser. **Your app must still check every value.**
- Version 1 cannot add or remove repeated entries, such as a second server of the same kind.

## Limits

32 sections, 200 groups, 1,000 fields, 200 options per select, and 2,000 characters for each title,
label, hint and placeholder. The whole encrypted upload must fit the server's `maxPayloadBytes`
(256 KB unless changed).
