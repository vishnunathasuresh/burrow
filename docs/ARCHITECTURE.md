# Architecture

## Current boundaries

`core:model` is pure Kotlin: work identity, external identifiers, series relationships, reading states and provider contract. `data:catalogue` owns Open Library parsing, rate-limited HTTP, Room metadata/cache/readlists and repository flows. `app` owns navigation, feature state and reusable design/motion packages. Add modules when actual ownership or build isolation warrants them; do not create empty modules for the entire roadmap.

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

Acquisition uses a separate versioned, Android-free contract with provenance, edition/language/format, access requirements and confidence. Native adapters, OPDS1/2 and constrained declarative integrations; no untrusted APK or arbitrary remote execution. Bound concurrency per source, isolate failures, and cancel work when its consumer leaves.

Downloads use WorkManager with atomic completion, storage/size/hash validation, safe archive extraction, bounded retries and recovery. Reader uses Readium locators, global defaults/per-book overrides. AZW3 import is a separate feasibility gate; preserve original bytes and version derived copies to protect annotations. Basic PDF is a distinct capability. Media3 owns M4B audio/session integration; no fabricated ebook/audio synchronization.
