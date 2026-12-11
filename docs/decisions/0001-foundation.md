# 0001 — Catalogue-first native foundation

Accepted 2026-12-11 after the user's initiation interview.

Use Kotlin/Compose, Navigation Compose, three meaningful modules and manual constructor injection. Room owns local data; Kotlin Serialization parses/persists snapshots; OkHttp and Coil handle requests/covers. Avoid speculative empty feature modules and Hilt code generation for a small graph. Keep domain and provider contracts Android-free.

Use Open Library anonymously for the first demonstration, one request/second with caching. It supplies real covers, works and series; it is not a universal TMDB-equivalent. Optional Hardcover in V1 addresses richer discovery and structured relationships, through native OAuth/PKCE (never a bundled personal token). Do not label genre queries as personalized or critically acclaimed.

Use GPL-3.0-only for application code. Respect independent asset/data rights and transitive notices. Public open source, APK first. Feature branches, focused commits, normal PR checks and merge to main when verified.

The first milestone stops at real discovery/details/save/offline persistence plus provider-backed series. Expanded reader formats, source integrations and Hardcover remain explicit later milestones; user approved catalogue/import/reader progress while Z-Library feasibility remains open.
