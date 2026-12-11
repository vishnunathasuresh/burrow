# Providers and provenance

Research checked against upstream documentation/source on 2026-12-11. An active repository or a named source is not proof that an integration works. No reference application code has been copied.

## Metadata

| Provider | Evidence and feasibility | Burrow decision |
| --- | --- | --- |
| [Open Library](https://openlibrary.org/developers/api) | Anonymous search/work/edition/series APIs; 1 JSON request/sec, 3/sec with real app/contact identity. Cache; no scraping/bulk harvesting. [Licensing](https://openlibrary.org/developers/licensing) asserts no new database rights, not blanket clearance for covers/book files. | First guest catalogue. Return field-limited batches, preserve identifiers/provenance, 24h response cache. |
| [Covers](https://openlibrary.org/dev/docs/api/covers) | S/M/L portrait covers; actual 320×500 large sample verified. Prefer returned cover IDs; ISBN lookups have extra limits. No promised landscape backdrops. | Coil memory/disk cache, title-bearing fallback. |
| [Trending](https://openlibrary.org/trending/daily.json?limit=12) | Live JSON works; ranking is Open Library activity. Dedicated public endpoint documentation is sparse. | Label “Trending on Open Library”; isolate parsing/failures and retain cached rows. Genre searches are not personalized/critics' picks. |
| [Series](https://openlibrary.org/series/OL327402L.json) | Doctor Who, New Series Adventures: 26 recorded members. [Seeds](https://openlibrary.org/series/OL327402L/seeds.json) are sorted by provider positions; [work #1](https://openlibrary.org/works/OL5709594W.json) contains explicit series/position. Current cap 100. | Preserve source order; positions only if supplied. Example entry point is curated; all displayed membership/content is fetched. Missing relationships remain missing. |
| [Hardcover](https://github.com/hardcoverapp/hardcover-docs/blob/main/src/content/docs/api/OAuth.mdx) | Authenticated API; native public clients/PKCE without private client secret. [Books schema](https://github.com/hardcoverapp/hardcover-docs/blob/main/src/content/docs/api/GraphQL/Schemas/Books.mdx) documents trending, covers/header images, similarity and structured series. Actual image/series coverage needs credentialed tests. Free guide: 5,000 fields/day, 60/minute, burst 10; beta terms may change. Indefinite caching rights not established. | Optional V1 integration, not shipped first demo. Register a public client ID; never bundle a PAT. Keep core guest flow and personal activity local. |
| [Google Books](https://developers.google.com/books/docs/v1/using) | App key/OAuth required; keyless probe failed. [Discovery schema](https://www.googleapis.com/discovery/v1/apis/books/v1/rest) includes series metadata, but coverage/access remain unverified. [Terms](https://developers.google.com/books/terms) and cache restrictions need review. | Supplemental candidate only; not a durable offline dependency yet. |

## Acquisition

No acquisition adapter is shipped in the first catalogue milestone. [FMHY](https://fmhy.net/reading) is a heterogeneous source directory, not a unified API or authorization assertion.

| Requested source | Evidence / unresolved constraints |
| --- | --- |
| Z-Library — first target | FMHY links multiple domains and an apps page. Available [Android API documentation](https://github.com/baroxyton/zlibrary-eapi-documentation) explicitly calls itself unofficial. Supported third-party interface, automation terms and per-file authorization have not been verified. Official pages were inaccessible (503/reset/redirect loop). No claim that no API exists. |
| [Mobilism](https://forum.mobilism.org/) — books | Official pages returned 403; terms and account contract unverified. [App developer case study](https://demigos.com/case-mobilism/) establishes an internal app API existed, not a public integration contract. RaveBSD claims account-based source support; not independently exercised. External file hosts add separate reliability/auth boundaries. |
| Anna's Archive — later | Directory/reference research only. No Burrow integration, authentication, rights or reliability claim. |
| [Gutendex](https://gutendex.com/), [Gutenberg](https://www.gutenberg.org/), [Standard Ebooks](https://standardebooks.org/) | Public-domain EPUB candidates; jurisdiction, feed access terms and retrieval policies must be evaluated before shipping. They do not silently replace the requested first provider. |
| [LibriVox](https://librivox.org/), Loyal Books | Authorized audio candidates; verify API/format/chapter availability and territory rights. M4B priority may require import rather than every catalogue supplying that format. |
| Global Grey, Faded Page, Unglue.it, permitted Internet Archive files, Baen Free Library | Candidate-specific access/rights/formats and interfaces remain research gates, not working integrations. |
| OPDS1/2, Calibre, Audiobookshelf, Shelfmark | User-configured authorized catalogues/server integrations planned. Optional; no mandatory infrastructure. Verify authentication, pagination, lending/DRM handling and capabilities independently. |

Mirrors: separately verify provider identity, HTTPS origin and permitted access. Never move cookies/authorization between origins automatically, follow arbitrary login redirects with credentials, or treat a successful host response as identity proof. Credentials, when implemented, are per verified account origin and excluded from logs/backups. Download hosts and account hosts are distinct capabilities. Unreachable source failure must not block other providers.

## Reference audit

| Reference | Licence | Inspected architecture / relevance |
| --- | --- | --- |
| [Nuvio Mobile](https://github.com/NuvioMedia/NuvioMobile) | GPL-3.0 | Current Kotlin/Compose branch; inspected HomeScreen, HomePosterCard and MetaDetailsScreen. Featured area, configurable catalogue rows, continuation and metadata/details separated from source selection. Design/architecture reference, no code copied. |
| [Shelf](https://github.com/tn3w/Shelf) | MIT | Kotlin/Compose, local catalogue packs, custom parsers, constrained JSON acquisition recipes. HTTPS/body limits and host-bound headers are useful patterns. |
| [Readana](https://github.com/TBLgGamin/readana) | MIT | Compose/Readium/Room, typed parallel BookSource searches, WorkManager/.part/Range, import reuse. Built Gutenberg module is not registered: not proof of working provider support. |
| [Grimoire](https://github.com/Operation-Grimoire/grimoire) | Apache-2.0 | Novel/chapter domain, Compose/Room/Hilt, EPUB/TXT and TTS. Installed APK extension architecture exceeds Burrow's chosen plugin scope. |
| [Vayana](https://github.com/rjwarrier/Vayana) | GPL-3.0 | Local-first Kotlin EPUB reader; normal/e-ink modes. Reference project, not integrated or built here. |
| [Liseur](https://github.com/chmouel/liseur) | MIT, fonts OFL | Readium, Room, OkHttp, WorkManager/DataStore; local EPUB and OPDS/server capability matrix. Useful local/sync separation. |
| [HandyReader](https://github.com/EucWang/HandyReader) | GPL-3.0 | Kotlin/JNI libmobi integration exists; converter paths do not establish turnkey faithful EPUB conversion. |
| [Episteme](https://github.com/Aryan-Raj3112/episteme) | AGPL-3.0-only | Kotlin Multiplatform/Compose; OSS offline Android omits network permission. Do not attribute Play-only online features to OSS. No code reuse planned. |
| [Theorem](https://github.com/fundaments-work/Theorem) | MIT | Tauri/React/TypeScript/Rust; product reference, unsuitable as Burrow's native stack. |
| [Shelfmark](https://github.com/calibrain/shelfmark) | MIT | Python/Flask/Socket.IO acquisition/delivery server. Metadata versus release choice/queue patterns; not a reader/library base. |
| [RaveBSD](https://github.com/IdleEndeavor/RaveBSD) | Unlicense | Node24 ESM metasearch/downloader, optional browser, account/source config and API key. Current 2.0 has access modes/authentication; do not repeat stale “no auth” claims. |
| [Bookfetch CLI](https://github.com/soffits/bookfetch-cli) | MIT | Python CLI listing several source adapters; interface/availability claims unexercised. No runtime dependence. |
| [Audiobookshelf](https://github.com/advplyr/audiobookshelf) | GPL-3.0 | Self-hosted audio/podcast server, optional integration reference. |
| [Readium Kotlin](https://github.com/readium/kotlin-toolkit) | BSD-3-Clause | Native publication parsing/navigation, EPUB preferences/locators. No built-in AZW3. Chosen future EPUB foundation. |
| [FanFicFare](https://github.com/JimmXinu/FanFicFare/blob/main/LICENSE) | Component-specific Apache / GPLv3 | Python core/webservice Apache; calibre-plugin GPLv3. Future fanfiction adapter/writer reference only. |
| [libmobi](https://github.com/bfabiszewski/libmobi) | LGPL-3.0-or-later | AZW3/KF8 parser/extractor with Android build support; packaging recovered content into EPUB remains work. v0.12 June 2024; do not call it rapidly maintained. |

All listed reference repositories existed and were non-archived at inspection. Most app references had recent 2026 activity; that is not a successful-build/security guarantee. Deeper subsystem reviews remain required before reuse.

## Bundled dependencies and assets

AndroidX/Compose/Room/Navigation/DataStore, Kotlin/Serialization/Coroutines, OkHttp/Okio and Coil use Apache-2.0 (retain transitive notices). JUnit uses EPL-1.0. Spotless/Gradle are build tools with their own licences. Manrope/Lora are SIL OFL 1.1; exact texts are in assets/brand. User-supplied PNG provenance is preserved; no third-party book covers or metadata are relicensed as Burrow artwork. Readium/libmobi/Media3 are researched future dependencies, not claimed integrated readers.

## Additional user-supplied search/download references

Actual source was reviewed on 2026-12-11; none was executed against a provider or used to download a book. Preserve applicable MIT/GPL copyright notices for any port, and document exact adapted paths in the source module NOTICE.

| Repository / inspected revision | Verified implementation | Burrow reuse boundary |
| --- | --- | --- |
| [audiobooker](https://github.com/LeMetadatarr/audiobooker), `651af6ad64e8`, MIT, Python | `search.py` federated fan-out/ranking; `base.py` narrators/chapters/editions; `scrappers/librivox.py` first-party JSON plus RSS; seven web adapters and optional YouTube adapters. `cache.py` uses .part/rename but no Range resume. | Native models, bounded source search and LibriVox metadata/track parsing. Do not reuse title/author-only identity, swallowed errors, optional stealth transports, desktop playback, or infer M4B from MP3 tracks. |
| [audiobook-dl](https://github.com/jo1gi/audiobook-dl), `8f81c499a9d1`, GPL-3.0, Python | URL-driven service resolver/downloader, not global search. Thirteen registered source adapters; RSS file exists but is unregistered. Ordered tracks, chapter/cover metadata, temporary files, retries and optional FFmpeg conversion. | Plain authorized audio metadata/chapter patterns. Exclude encrypted-stream processing, force-cookies helper, response-body debug logging and service adapters lacking a verified permitted interface. No FFmpeg/Python runtime assumed. |
| [heartleo/zlib](https://github.com/heartleo/zlib), `3a865e936c8c`, MIT, Go | EAPI search/details/download, pagination/errors, explicit `domain_policy.go`, `domain_probe.go` and `download.go`. HTTPS/exact-host rules, bounded probes, credential stripping on foreign download redirects, temporary completion/stall detection. Its [own EAPI guide](https://github.com/heartleo/zlib/blob/main/docs/eapi.md#stability) states no public stable officially authorized contract. | Primary Z-Library implementation reference for a Kotlin adapter. Port narrow models/origin policy/search parsing/download checks with attribution. Keep sessions bound to exact origins; do not copy `SetDomain` cookie reseeding or treat historical mirrors/probe success as trust. No Range-resume claim. |
| [bookfetch-cli](https://github.com/soffits/bookfetch-cli), `5b0f9575a55e`, MIT, Python | `protocol.py` stable source:id ebook/paper references, concurrent source search; open providers use API/OPDS. `net.py` checks redirects/hosts/type/size/checksum and commits .part atomically. Shadow-library adapters use different, weaker paths: Anna writes final file directly; Z-Library loads the whole body in memory and may depend on external Chromium/CDP. Only the first configured ZLIB_DOMAINS entry is used. | Use normalized results, host pacing and open-provider validation patterns. One native streaming pipeline for all Burrow adapters. No desktop browser dependency, challenge bypass, quota/account rotation or shared keys across mirrors. Do not describe the upstream protections as uniform. |

These references do not implement Mobilism. The requested Mobilism integration remains a distinct research task; do not fabricate a working search endpoint from a repository name. Source format availability and acquisition authorization must be verified for each result independently of metadata discovery.
