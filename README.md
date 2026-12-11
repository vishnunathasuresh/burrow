# burrow

<img src="assets/icon.png" width="64" height="64" alt="Burrow arch logo">

A quiet place for literature. Native Android, catalogue first, personal by default.

Burrow is in its first foundation milestone: real Open Library discovery, cover-led catalogues, book details, a local readlist and provider-backed series. A saved book does not require a downloaded file. Reading, downloads, audio and optional Hardcover integration follow in bounded milestones; see [roadmap](docs/ROADMAP.md).

## Build

JDK 21 and Android SDK 37.2/build-tools 36.0.0 are required. With mise, run `mise install` once. Set `ANDROID_HOME` or create an ignored `local.properties` with `sdk.dir=…`. The app targets Android 37 and supports Android 8.0+.

```sh
./gradlew spotlessCheck testDebugUnitTest :core:model:test lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

The first command uses mocked provider responses; routine CI never queries live services. Connected tests require an Android device/emulator. Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. This is a development build, not a signed public release.

## Project

- [Product](docs/PRODUCT.md) and [architecture](docs/ARCHITECTURE.md)
- [Design](docs/DESIGN.md), [provider/reference research](docs/PROVIDERS.md) and [roadmap](docs/ROADMAP.md)
- [Engineering instructions](AGENTS.md) and [decisions](docs/decisions/)

No accounts, analytics or mandatory server in the initial guest experience. Saved entries stay in the app's local Room database. Uninstalling/clearing app storage deletes them until explicit backup/restore is implemented. Z-Library and Mobilism are requested research targets, not currently functional sources. No reader format is claimed implemented by the catalogue demo.

GPL-3.0-only. Bundled fonts use SIL OFL; see [provider and dependency provenance](docs/PROVIDERS.md). Book metadata/covers retain their respective rights.
