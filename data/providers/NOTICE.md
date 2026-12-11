# Provider provenance

Burrow's Kotlin implementation in this module is an original, narrow native adapter implementation. No reference source files were copied.

The following repositories informed endpoint and data-flow selection; no upstream source files or runtime components are redistributed here. Entries include the reviewed commit and applicable license as provenance.

* `heartleo/zlib` at `3a865e936c8c`, MIT: `internal/zlibrary/eapi.go`, `domain_policy.go`, `domain_probe.go`, `download.go`, and `docs/eapi.md` informed `ZLibraryProvider.kt`'s search, deferred link resolution and explicit-origin constraints. No Go source copied. Burrow intentionally omits account login, cookie handling, mirror discovery, challenge workarounds and automatic access-domain probing. The EAPI docs describe the API as unofficial and without a public stable officially authorized contract. https://github.com/heartleo/zlib
* `LeMetadatarr/audiobooker` at `651af6ad64e8`, MIT: `search.py`, `base.py`, `scrappers/librivox.py`, and `cache.py` informed `Acquisition.kt`'s isolated fan-out and `LibriVoxProvider.kt`'s catalog/chapter fields. No Python implementation copied. https://github.com/LeMetadatarr/audiobooker
* `jo1gi/audiobook-dl` at `8f81c499a9d1`, GPL-3.0: `audiobook_dl/audio_book.py`, `audiobook_dl/downloader.py` and its registered service adapters informed chapter/edition requirements only. No Python/GPL implementation copied; no service adapter was adopted. https://github.com/jo1gi/audiobook-dl
* `soffits/bookfetch-cli` at `5b0f9575a55e`, MIT: `bookfetch/interfaces.py`, `bookfetch/protocol.py`, `bookfetch/net.py` and individual source adapters informed normalized candidates and the unified transfer-validation boundary. No Python implementation copied. Shadow-library adapters use different, weaker download paths than its open providers; Burrow does not adopt challenge bypass or browser automation. https://github.com/soffits/bookfetch-cli

## Prototype status and limits

`data:providers` is a pure JVM prototype, not wired into the Android app. Z-Library uses an unofficial EAPI at a user-supplied HTTPS origin, has no login/session support, returns low-confidence candidates and resolves a file link only after selection. It does not determine copyright status or legal authorization. Mobilism is a pending status only. LibriVox returns catalog metadata and chapter URLs; ZIP-of-MP3 availability is not mislabeled as M4B. No live provider access or book file download was used for tests.

`AuthorizedDownloader` requires caller-supplied authorization provenance and rejects redirects, unsafe origins and oversized files. That provenance is a user statement, not independent verification. Format checks validate only a bounded envelope; they are not full EPUB/AZW3/PDF/M4B parsers or malware scans. The current implementation writes to a private filesystem path, not Android SAF, has no WorkManager ledger, resume/recovery, deduplication or process-death handling. Publication is atomic via a no-overwrite hard link. Cancellation racing immediately after publication can leave a complete file; a future durable download ledger must reconcile this one-way commit.

The Z-Library EAPI is unofficial and the configured origin does not establish source identity, access permission or per-file authorization. The prototype requires an explicit user authorization statement for the exact edition and resolved URL before download. This confirmation does not independently establish rights; no adapter claims rights merely from provider metadata.
