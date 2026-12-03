# Quil Keyboard website

The homepage at https://masud70.github.io/quil-keyboard/, built with Jekyll by GitHub Pages. This file is not published.

## Pages

| File | Page |
|---|---|
| `index.html` | Home page |
| `get-started.md` | Install, setup and everyday use |
| `languages.md` | List of supported languages, by region |
| `languages/<id>.md` | Typing guide for one language, named by its language id (`bn`, `hi`, …) |
| `privacy.md` | Privacy |
| `_layouts/default.html` | Header, footer and page frame shared by every page |
| `assets/css/style.css` | Styles, with light and dark mode |
| `assets/img/` | Icon, logo and screenshots (also used by the main README) |
| `_config.yml` | Site name, address and GitHub repository |
| `_data/languages.yml` | Every language, for the Languages page (generated, don't edit) |

## Making changes

1. Edit the Markdown or HTML files here.
2. Push to `main`. The **Website** workflow (`.github/workflows/pages.yml`) rebuilds the site and publishes it, usually within a minute or two. It only runs when something in `website/` changes, and it can also be started by hand from the **Actions** tab.

One-time setup: in the repository's **Settings → Pages**, set **Source** to **GitHub Actions**.

If the GitHub account or repository name changes, update `url`, `baseurl` and `repository` in `_config.yml`, and the links at the top of the main README.

## Language guides are tested

`LanguageGuidesTest` (run by `./gradlew check` and by CI) reads every guide and checks that:

- every language the keyboard offers has a guide in `languages/`;
- every row of a `| You type | You get |` table gives exactly that text on the keyboard;
- every pair in a `| Keys | Letter |` table converts as shown.

So if a guide gets an example wrong, or a keyboard change breaks an example, the build fails and points at the line. Other tables and text are not checked.

Keyboard-layout languages are written by `tools/languages/keyboards.py`, which also writes their guides and `_data/languages.yml`, the list the Languages page and home page show. A phonetic language needs a hand-written guide in `languages/`; run the script afterwards to add it to the list.

## Previewing locally

With Ruby and Jekyll installed: `jekyll serve --source website`, then open http://localhost:4000/quil-keyboard/.
