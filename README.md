# burrow

<img src="assets/icon.png" width="64" height="64" alt="Burrow arch logo">

A quiet place for literature. Native Android, catalogue first, personal by default.

Burrow has a working catalogue-first foundation: real Open Library discovery, cover-led catalogues, book details, a local readlist and provider-backed series. From a book detail, users can search Project Gutenberg and save an advertised EPUB through Android's document picker; LibriVox chaptered-MP3 listings are searchable but not playable yet. Saved books do not require a download. Burrow does not yet have its in-app reader, a tracked downloads library, or an audiobook player; see [roadmap](docs/ROADMAP.md).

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

No accounts, analytics or mandatory server in the initial guest experience. Saved entries stay in the app's local Room database. Uninstalling/clearing app storage deletes them until explicit backup/restore is implemented. Z-Library and Mobilism are requested research targets, not connected sources. The Project Gutenberg EPUB flow writes a validated file to a user-selected location but does not yet add it to Burrow's library or reader.

GPL-3.0-only. Bundled fonts use SIL OFL; see [provider and dependency provenance](docs/PROVIDERS.md). Book metadata/covers retain their respective rights.
