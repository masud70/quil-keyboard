# Releasing the app

Releases are built and published by the **Release** workflow ([`.github/workflows/release.yml`](../.github/workflows/release.yml)). It builds the signed APK, attaches it to a GitHub release tagged `v<versionName>`, and marks that release **latest**, which is where the README and website download links point.

Language packs are published separately, to the `language-packs` release ([language-packs.md](language-packs.md)). That release is never marked latest.

## Each release

1. Raise `versionCode` (by 1) and `versionName` in [`app/build.gradle.kts`](../app/build.gradle.kts). Android only installs an update whose `versionCode` is higher than the installed one.
2. Push to `main`.
3. In the **Actions** tab, open **Release** and click **Run workflow**.

The workflow runs every check, builds the APK, verifies its signature, and publishes `quil-keyboard-<version>.apk` with install steps and checksums in the release notes. It stops without publishing if that version is already released or the signing key is missing. You can edit the release notes on GitHub afterwards.

## The signing key

Every release must be signed with the same key. Android refuses to install an update signed with a different key, so **if the key is lost, people can't update; they would have to uninstall, losing their settings and learned words.** Keep a backup of the key file and its password somewhere safe outside this computer, such as a password manager.

The key is not in the repository. Gradle reads it from two environment variables:

| Variable | Value |
|---|---|
| `QUIL_KEYSTORE` | Path to the key file (PKCS12, key alias `quil`) |
| `QUIL_KEYSTORE_PASSWORD` | Its password (the same for the file and the key) |

Without them, `assembleRelease` makes an unsigned APK, which can't be installed.

GitHub Actions gets them from two repository secrets, in **Settings → Secrets and variables → Actions**:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE` | The key file, base64-encoded |
| `RELEASE_KEYSTORE_PASSWORD` | Its password |

### Building a signed APK on your own computer

```sh
export QUIL_KEYSTORE=/path/to/release.jks
export QUIL_KEYSTORE_PASSWORD='…'
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

## Debug builds on the same phone

Debug builds are signed with this computer's debug key, so they can't be installed over a release build, or the other way round. Uninstall one before installing the other; that clears the app's settings and learned words.
