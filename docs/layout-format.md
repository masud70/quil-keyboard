# Layout file format (schema version 1)

Layouts are JSON data files, so adding a language needs no code change (FR-14). Bundled layouts live in `app/src/main/assets/layouts/<id>.json`.

## How a file is checked

Every layout is loaded through `LayoutLoader.load`, which checks it in two steps:
- **Parsing is strict.** An unknown or misspelled property, a missing required property, or an unknown key type is an error.
- **`LayoutValidator` checks the meaning.** It checks required sheets and keys, that sheet links exist, and the per-type rules below.

`BundledLayoutsTest` runs both checks on every bundled file. The app build depends on that test, so a broken layout file fails the build.

## Top level

| Property | Required | Meaning |
|---|---|---|
| `schemaVersion` | yes | Must be `1` |
| `id` | yes | lower_snake_case, and must equal the file name |
| `name` | yes | Shown on the spacebar |
| `locale` | yes | BCP 47 tag, e.g. `en`, `bn`. Used for upper-casing |
| `kind` | yes | One of the three kinds below |
| `sheets` | yes | Map of sheet ID → `{ "rows": [[key, ...], ...] }` |
| `numberRow` | no | Row of keys shown above the letters when the number row is on. Always shown in password fields. Text layouts only |

The three kinds:
- `text` needs a `letters` sheet. Every sheet needs backspace, enter and space keys, and `letters` also needs shift if any of its letters has a capital. Scripts without capitals (Arabic, Hebrew) leave shift out.
- `numeric` needs a `main` sheet.
- `phone` needs a `main` sheet.

## Keys

A plain string is shorthand for a character key: `"q"` is the same as `{"type": "char", "value": "q"}`.

| Property | Default | Meaning |
|---|---|---|
| `type` | required | `char`, `shift`, `backspace`, `enter`, `space`, `sheet`, `language` (a globe key; the bundled layouts no longer use it), `emoji` (opens the emoji panel), or `spacer` |
| `value` | — | Text inserted by a `char` key; can be several characters, e.g. `".com"`. `char` keys only |
| `label` | — | Text drawn instead of the default |
| `width` | `1` | Width in key units, greater than 0 and at most 10. Short rows are centred |
| `popup` | `[]` | Long-press alternates (`char` only). The first one is drawn as a hint on the key |
| `target` | — | Sheet to switch to (`sheet` only; it must exist) |
| `variants` | `{}` | Replacement key for a field type: `email` or `url`. Variants can't contain variants |

Use a `spacer` (e.g. `{"type": "spacer", "width": 0.5}`) to indent a row. Touches on a spacer go to the nearest key.

## Example

```json
{
  "type": "char", "value": ",",
  "variants": { "email": "@", "url": "/" }
}
```

This key types a comma in normal fields, `@` in email fields and `/` in URL fields (FR-03).
