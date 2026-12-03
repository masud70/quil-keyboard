# Theme file format (schema version 1)

A theme is a JSON file. Built-in themes live in `app/src/main/assets/themes/<id>.json`. Themes made in the theme editor are stored in the app's settings with the same fields. The import/export feature (FR-45) will use this format as well.

## How a file is checked

Every theme is loaded through `ThemeLoader.load`, which checks it in two steps:
- **Parsing is strict.** An unknown or misspelled property, or a missing required property, is an error.
- **`ThemeValidator` checks values.** It checks the schema version, the ID, value ranges, the font and the background picture.

`BundledThemesTest` runs on every built-in theme and checks four things:
- the file is valid
- it is listed in `BuiltInThemes.all`
- it is in canonical form, which is exactly what `ThemeLoader.write` produces (2-space indent, every field present), so a theme saved and loaded again is unchanged
- key labels meet WCAG AA contrast against keys (4.5:1), and the high-contrast theme meets AAA (7:1)

The app build depends on that test, so a broken theme file fails the build.

## Example

```json
{
  "schemaVersion": 1,
  "id": "sand",
  "name": "Sand",
  "colors": {
    "background": "#EFE6D6",
    "key": "#FBF6EC",
    "functionKey": "#E2D6C0",
    "keyPressed": "#D4C5A9",
    "label": "#3B3226",
    "hint": "#7A6C57",
    "accent": "#8A5A2B",
    "accentLabel": "#FFFFFF",
    "popupBackground": "#FBF6EC",
    "keyBorder": "#B9A888"
  },
  "keyBorderWidthDp": 1.0,
  "cornerRadiusDp": 4.0,
  "font": "serif",
  "backgroundImage": null
}
```

## Fields

| Property | Meaning | Allowed values |
|---|---|---|
| `schemaVersion` | Format version | `1` |
| `id` | Unique ID. Must match the file name for built-in themes. Themes made in the editor start with `custom_` | lower_snake_case |
| `name` | Shown in the theme list | Not blank |
| `colors` | See below | `#RRGGBB`, or `#AARRGGBB` for transparency |
| `keyBorderWidthDp` | Border drawn around each key | 0–4 |
| `cornerRadiusDp` | Key corner roundness | 0–24 |
| `font` | Key label font (FR-44) | `system`, `serif`, `monospace`, `hind_siliguri`, `noto_sans_bengali` |
| `backgroundImage` | Picture behind the keys (FR-43), or `null` | See below |

### Colours

| Colour | Where it is used |
|---|---|
| `background` | Behind the keys |
| `key` | Letter and symbol keys, and the space bar |
| `functionKey` | Shift, backspace and symbols (`?123`) |
| `keyPressed` | A key while it is held down |
| `label` | Letters and icons on keys |
| `hint` | The small long-press hint on keys, and the language name on the space bar |
| `accent` | The Enter key, and the selected long-press alternate |
| `accentLabel` | The icon or label on the Enter key, and the selected alternate's text |
| `popupBackground` | The key preview bubble and the long-press popup |
| `keyBorder` | Key borders. Only drawn when `keyBorderWidthDp` is above 0 |

### Background picture

```json
"backgroundImage": { "file": "bg_3f2c9a1e-....jpg", "dim": 0.3 }
```

- `file` is a plain file name in the app's private `files/backgrounds/` folder. Paths and `..` are rejected.
- `dim` darkens the picture so the keys stay readable: from 0 (none) to 0.9.

The theme editor crops the picture to the keyboard's shape and saves only the cropped part, at most 1440 pixels wide. The keyboard centre-crops it if the keyboard's height changes later.

When a theme is saved or deleted, the settings app deletes picture files that no theme uses any more.

## Fonts

The two Bangla fonts are bundled in `app/src/main/assets/fonts/` under the SIL Open Font Licence 1.1. Their licence files sit next to them. `system`, `serif` and `monospace` use the phone's own fonts.
