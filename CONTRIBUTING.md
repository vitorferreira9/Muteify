# Contributing to Muteify

Thanks for helping. This guide covers how to set up the project, what a good change looks
like, and how releases are made.

## Reporting bugs and asking for features

Use the [issue templates](https://github.com/vitorferreira9/Muteify/issues/new/choose).
For a bug, include the Muteify version, the device and Android version, and the link you
imported if the bug is about importing. Remove anything personal from logs and
screenshots before you post them.

## Development setup

1. Install JDK 17 or newer and the Android SDK, with platform 37.2 and build tools 37.
2. Clone the repository and open it in Android Studio, or use the command line:

   ```sh
   ./gradlew testDebugUnitTest assembleDebug
   ```

3. Install the debug APK on a device or emulator. `adb install -r` keeps the app's data
   between installs.

`connectedDebugAndroidTest` runs the Room tests on a device, and then **uninstalls the
app**, which deletes that device's library. Use a test device for it.

## Making a change

- Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) first. It explains the layers and the
  main decisions.
- Keep pull requests small and focused on one thing.
- Follow the existing style: Kotlin official code style, Compose for all UI, and no new
  dependency without a good reason.
- Add or update unit tests for logic such as parsers, matching and text handling.
- Make sure `./gradlew testDebugUnitTest assembleDebug` passes. CI runs the same command
  on every pull request.
- For UI changes, add before and after screenshots to the pull request.
- Database changes need a Room migration and an exported schema in `app/schemas/`.

Label your pull request (`feature`, `bug`, and so on): the labels group the generated
release notes.

## Releases

Write commit messages (or squash-merge titles) as
[Conventional Commits](https://www.conventionalcommits.org): `feat:` for a new feature
(minor version), `fix:` for a bug fix (patch version), `feat!:` or a `BREAKING CHANGE:`
footer for a major version. `chore:`, `docs:`, `refactor:` and `test:` make no release.

On every push to `main`,
[`.github/workflows/release-please.yml`](.github/workflows/release-please.yml) updates a
pull request titled `chore(main): release x.y.z` with the next version and
`CHANGELOG.md`. Merging it creates the tag and the GitHub release, then calls
[`.github/workflows/release.yml`](.github/workflows/release.yml) to build the APK. The
current version is kept in `.release-please-manifest.json`.

A version tag can still be pushed by hand, which runs the same build:

```sh
git tag v1.2.0
git push origin v1.2.0
```

The release build:

1. derives `versionName` (`1.2.0`) and `versionCode` (`major × 10000 + minor × 100 +
   patch`) from the tag;
2. runs the unit tests and builds a minified, signed release APK;
3. attaches `Muteify-1.2.0.apk` and its SHA-256 checksum to the release (a tag pushed by
   hand gets a new release with notes generated from merged pull requests).

A tag with a suffix, such as `v1.3.0-beta.1`, becomes a pre-release, which installed apps
do not update to.

Installed apps find new versions through `releases/latest` of the GitHub API
(`data/update/AppUpdater.kt`). They need the APK asset (`*.apk`) and its `*.apk.sha256`
file on the release, so keep those names. To test the updater, build a debug APK with
`-PupdateApi=<url>` pointing to a JSON file shaped like GitHub's release response;
debug builds without it never look for updates.

### Signing

The release key is never committed. The workflow reads it from these repository secrets:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | the keystore file, base64-encoded |
| `KEYSTORE_PASSWORD` | the keystore password |
| `KEY_ALIAS` | the key alias |
| `KEY_PASSWORD` | the key password |

To sign release builds locally, create a git-ignored `keystore.properties` in the project
root:

```properties
storeFile=/absolute/path/to/muteify-release.jks
storePassword=...
keyAlias=muteify
keyPassword=...
```

Without it, `assembleRelease` produces an unsigned APK. Android only installs an update
signed with the same key as the installed app, so a lost key means users must uninstall
before they can update.

## License

By contributing, you agree that your contributions are licensed under the
[GPL-3.0](LICENSE).
