# Roadmap

## M0–M1: foundation and first real catalogue slice — complete

Research/provenance, GPL license, build/version catalogue, CI, native design tokens and four-destination shell. Open Library cover-led rows/search/pagination, real details, Room cache/readlist, offline reopening and one actual ordered series. Deterministic tests and hosted Android interaction checks pass. APK artifact is produced in CI. The supplied Kotlin/Compose starter informed the UI while its unsafe or fabricated backend behavior was excluded.

## M2: source integration and reader/import — in progress

The app wires on-demand Gutenberg OPDS search, selected EPUB link resolution, rights confirmation and validated export through Android's document picker. LibriVox search surfaces its actual chaptered MP3 format but does not claim M4B playback. Z-Library and Anna's Archive are parallel first-priority research targets, with Mobilism and other candidates continuing alongside them; they remain outside app registration until terms, supported access and per-result authorization are verified. The transfer is foreground-only and the EPUB is not yet in Burrow's local library. Continue with durable imports/jobs, reader integration and audiobook playback. Gutenberg's public OPDS feed is expected to sunset in 2027; keep a replacement path available.

## M2 reader and safe import

Readium EPUB imports, locators/restoration, bookmarks/annotations, themes/fonts/spacing. AZW3 local parsing → derived EPUB feasibility spike (original retained); test varied real DRM-free fixtures before promising fidelity. Basic PDF viewer, page navigation/zoom/resume. Harden untrusted files and interrupted imports. Do not delay this work on unresolved source integrations.

## M3: richer catalogue and acquisition

Optional Hardcover native OAuth/PKCE with registered public client ID, live series/trending/imagery tests and explicit cache policy. Independent source contract and edition matching, OPDS1/2, acquisition queue. Z-Library and Anna's Archive are first-priority provider research targets in parallel with Mobilism and other candidates; release any integration only after maintainable permitted access and per-result authorization are verified. Explicit mirror configuration; no cross-host credential forwarding. Add an optional provider-support reminder to onboarding only after provider identity and support links are verified. No silent source substitution.

## M4: audio

M4B, embedded chapters, background Media3 service/session, mini-player/expanded player, bookmarks, sleep timer, speed, focus/headset controls and durable independent listening progress. MP3/multi-file support can follow; M4B is the confirmed V1 priority.

## M5: V1 completeness

Profile switching/isolation, collection management, series saves/progress/Up Next, catalogue row customization, local FTS search, Goodreads import, explicit backup/restore, deterministic recommendations, accessibility, release signing and APK publication. Validate offline flows and database migrations.

## Release gates

Physical midrange Android performance/motion profiling; reader and file security review; replayable restore/migration evidence; provider terms/rights audit; licenses/notices; no secret credentials. APK release first, Play Store later.

## Later

MOBI/advanced format fidelity, advanced universes/alternate orders, optional external library servers/sync, fanfiction/AO3 in an independent domain. No required LLM or account.
