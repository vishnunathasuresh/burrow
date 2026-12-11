# Architecture

## Current boundaries

`core:model` is pure Kotlin: work identity, external identifiers, series relationships, reading states and provider contracts. `data:catalogue` owns Open Library parsing, rate-limited HTTP, Room metadata/cache/readlists and repository flows. `data:providers` is a pure JVM source module. The app wires its official Project Gutenberg OPDS search/selected-EPUB flow and LibriVox metadata search into book details; experimental Z-Library and pending Mobilism adapters are not registered or queried by the app. `app` owns navigation, feature state, document export, and reusable design/motion packages. Add modules when actual ownership or build isolation warrants them; do not create empty modules for the entire roadmap.

Dependencies point app → catalogue → model. No Android types in domain models. Manual application-scoped constructor injection keeps the initial graph inspectable; Hilt may replace it when lifecycle/worker/service injection creates a clear benefit.

## Identity and persistence

Work IDs are stable internal UUIDs derived from namespaced external identity at first import; external identifiers remain explicit. Do not treat title or downloaded path as identity. Future cross-provider matches attach mappings to the same internal work only after sufficient evidence. Editions/translations and local publication hashes retain separate identities.

Room stores metadata snapshots, cached provider responses, default profile, saved work state and saved series. A catalogue refresh never changes personal readlist state. Schema JSON is checked in. No destructive migration fallback. Personal state is excluded from automatic Android cloud/device backup; explicit portable backup is a later milestone.

## Catalogue requests

An interchangeable metadata contract supplies catalogue pages, search, work details and series. No acquisition requests occur while browsing covers. Request fields are selected in batches. One app-scoped limiter allows one Open Library JSON request/second; no invented contact identity. Covers use returned IDs and Coil's independent bounded cache. Requests have cancellation, timeout, body-size limits and structured failure; no response bodies/credentials are logged.

Cached responses are emitted first, refreshed only when stale or explicitly requested. Successful cache TTL is 24 hours (Burrow policy). Offline failures retain cached entries with a visible status. Search is debounced, cancellable and paginated; cancelled requests must not replace a newer query. Provider failures are surfaced per row, not as a blank whole app.

## Series

Flexible work↔series memberships, not a mandatory universe hierarchy. Preserve the provider's ordered member list; display explicit position labels only when supplied, never array indexes as source numbers. Open Library currently caps series membership at 100; show recorded coverage, not a completeness promise. Standard order first; alternate orders require sourced relationships.

## Future subsystems

Acquisition uses a separate versioned, Android-free contract with provenance, edition/language/format, access requirements and confidence. The engine provides bounded concurrent result fan-out and deferred per-edition link resolution. The app includes Project Gutenberg OPDS (user-triggered search, then selected EPUB resolution and validation) and LibriVox metadata (chapter MP3 results are labeled, not playable). Its SAF flow requires explicit user confirmation of local access rights. A user statement is not independent proof; source rights text and territorial uncertainty remain visible. Z-Library stays an experimental adapter outside app registration because its API/access authorization are unverified; Mobilism remains pending. OPDS1/2 for user catalogues and constrained declarative integrations remain future work; no untrusted APK or arbitrary remote execution. Bound concurrency per source, isolate failures, and cancel work when its consumer leaves.

The current foreground Gutenberg flow downloads a selected EPUB to a private temporary file, validates it, and copies it to a user-selected SAF document. It is not tracked in the Burrow library, has no WorkManager job ledger/resume/recovery/deduplication, and process death during SAF copy can leave a partial destination. The underlying downloader's final hard-link publication is a one-way commit: cancellation racing just after publication can leave a complete temp file for a future job ledger to reconcile. Durable imports still need WorkManager, hashes, and recovery. Reader uses Readium locators, global defaults/per-book overrides. AZW3 import is a separate feasibility gate; preserve original bytes and version derived copies to protect annotations. Basic PDF is a distinct capability. Media3 owns M4B audio/session integration; no fabricated ebook/audio synchronization.
