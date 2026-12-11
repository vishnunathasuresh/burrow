# Roadmap

## M0–M1: foundation and first real catalogue slice — complete

Research/provenance, GPL license, build/version catalogue, CI, native design tokens and four-destination shell. Open Library cover-led rows/search/pagination, real details, Room cache/readlist, offline reopening and one actual ordered series. Deterministic tests and hosted Android interaction checks pass. APK artifact is produced in CI. The supplied Kotlin/Compose starter informed the UI while its unsafe or fabricated backend behavior was excluded.

## M2: source safety prototype and reader/import — in progress

A pure JVM acquisition contract/prototype exists in `data:providers`, separate from the app: bounded provider fan-out, LibriVox metadata parsing, experimental explicit-origin Z-Library EAPI search/link resolution, disabled pending Mobilism placeholder, private-path download validation and format envelope checks. It has unit tests only and is not wired to the app. It does not make provider availability or authorization claims. Do not release its Z-Library adapter until terms and per-result authorization are verified. Build the durable import/job/UI path only after that gate.

## M2 reader and safe import

Readium EPUB imports, locators/restoration, bookmarks/annotations, themes/fonts/spacing. AZW3 local parsing → derived EPUB feasibility spike (original retained); test varied real DRM-free fixtures before promising fidelity. Basic PDF viewer, page navigation/zoom/resume. Harden untrusted files and interrupted imports. Do not delay this work on unresolved source integrations.

## M3: richer catalogue and acquisition

Optional Hardcover native OAuth/PKCE with registered public client ID, live series/trending/imagery tests and explicit cache policy. Independent source contract and edition matching, OPDS1/2, acquisition queue. Z-Library first requested adapter and Mobilism research targets; release only after maintainable permitted integration and per-result authorization are verified. Explicit mirror configuration; no cross-host credential forwarding. Anna's Archive later. No silent source substitution.

## M4: audio

M4B, embedded chapters, background Media3 service/session, mini-player/expanded player, bookmarks, sleep timer, speed, focus/headset controls and durable independent listening progress. MP3/multi-file support can follow; M4B is the confirmed V1 priority.

## M5: V1 completeness

Profile switching/isolation, collection management, series saves/progress/Up Next, catalogue row customization, local FTS search, Goodreads import, explicit backup/restore, deterministic recommendations, accessibility, release signing and APK publication. Validate offline flows and database migrations.

## Release gates

Physical midrange Android performance/motion profiling; reader and file security review; replayable restore/migration evidence; provider terms/rights audit; licenses/notices; no secret credentials. APK release first, Play Store later.

## Later

MOBI/advanced format fidelity, advanced universes/alternate orders, optional external library servers/sync, fanfiction/AO3 in an independent domain. No required LLM or account.
