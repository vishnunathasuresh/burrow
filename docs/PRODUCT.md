# Burrow

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack

User-selected Kotlin, Jetpack Compose, Navigation Compose, Room/SQLite, OkHttp, Kotlin Serialization, Coroutines/Flow, DataStore and Coil. Readium for EPUB; Media3 for audiobooks. Native graphics; no web app shell. Manual constructor injection initially (ADR 0001).

## Users and purpose

A personal, quiet literary space for discovering, saving, reading and listening to books. General books first; fanfiction is a separate future domain. Discover a work before selecting an edition or file. No account or server required for core functionality.

## Confirmed direction

- Public open source, GPL-3.0-only, APK releases first. Play Store later.
- Phone first; usable larger-screen layouts. Dedicated tablet/foldable experience later.
- Four destinations: Home, Discover, Library, Readlist. Settings and downloads remain secondary.
- Nuvio's streaming-style interface closely applied to books: featured book, horizontal portrait-cover rows, metadata-first details, series navigation and secondary acquisition selection. Covers and rich catalogue data are product requirements.
- Open Library guest discovery and saving. Optional Hardcover connection is a V1 goal for richer catalogues, series and available imagery, with no personal activity synchronization by default.
- Z-Library and Anna's Archive are parallel first-priority acquisition research targets; Mobilism and other planned providers proceed alongside them. Multiple Z-Library domains need explicit mirror handling. These app integrations remain blocked until supported access and per-file authorization are verified; an old experimental adapter stays outside app registration. FMHY is a research directory, not an acquisition API. Project Gutenberg OPDS EPUB acquisition and LibriVox chapter-MP3 discovery are the first separate public-source integrations.
- Onboarding should include a neutral, optional reminder to support providers such as Z-Library and Anna's Archive if their integrations and support links are verified. Do not imply a source is integrated or pressure users to donate.
- V1 reading: EPUB and DRM-free AZW3 with themes, fonts, size and spacing, bookmarks/annotations and durable locators; basic PDF viewing; M4B audiobooks. Original AZW3 files remain unchanged; an explicit local derived reading copy is allowed after validation. MOBI is not a promised V1 format.
- Books in any language; interface translations deferred. Preserve language, translator and edition distinctions.
- Separate local profiles with independent personal state; first demo has one default profile, switching later.

## Personal ownership

Works, editions, actual files and personal activity are distinct. Readlists normally refer to works/series; progress and annotations refer to a specific publication/edition locator. Deleting a file must not remove a readlist entry. No uncertain automatic merges. Backup/restore and Goodreads import are planned, not first-demo capabilities.

## First milestone acceptance

Discover a real book from Open Library, open details, save without downloading, close/reopen and find the entry offline. Browse one actual provider-backed ordered series. Search Project Gutenberg from details, select a source edition, confirm local access rights and save a validated advertised EPUB through Android's document picker. Search LibriVox and accurately label chaptered MP3. Production catalogues must never be fixture-backed. Tracked local publication records, the in-app reader, M4B playback and Hardcover login remain subsequent bounded milestones within V1.

## Brand commitments

Lowercase burrow. Supplied asymmetric arch/tunnel logo; black, charcoal, warm paper and restrained neutrals. Quiet editorial typography and cover-led colour. Manrope interface; comfortable licensed serif for editorial/reading contexts. Intentional light and dark themes. Nuvio's catalogue hierarchy is binding; avoid a file-manager feel and generic Material You styling.

## Accessibility and performance

48 dp interaction targets, meaningful semantics, scalable typography, system Back, edge-to-edge insets, reduced-motion support. No continuous decorative effects. Physical midrange phone frame pacing, reader performance and battery validation remain release gates, not emulator claims.

## Future boundaries

Local recommendations initially use deterministic activity/genre/author rules. Fanfiction, advanced universes/orders, optional sync and more formats come later. No mandatory AI, paid subscription or infrastructure.
