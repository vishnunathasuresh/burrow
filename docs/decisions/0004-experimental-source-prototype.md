# 0004: Keep the first source engine experimental and outside the app

Date: 2026-12-11

## Decision

Create a pure JVM source prototype with bounded provider fan-out, explicit per-source status, provenance-bearing candidates, and a single bounded download-validation pipeline. Do not wire Z-Library or Mobilism into Android screens, persist their accounts, or ship those integrations until source terms, supported access methods, and per-edition authorization are verified. This restriction does not prevent separately researched public-domain catalogues from being integrated with their own verified contracts.

Z-Library search is limited to an explicit HTTPS origin supplied by the user. Search results are low confidence and contain no direct download URL; link resolution happens only after the user selects a result. Credentials, cross-origin cookies, automatic mirror discovery, challenge workarounds, and redirects are excluded. Mobilism remains a pending entry with no invented endpoint. LibriVox chapter/ZIP metadata is not represented as M4B availability.

## Rationale

The user selected Z-Library and Mobilism as acquisition research priorities and asked us to inspect four source projects. The inspected Z-Library EAPI reference explicitly describes an unofficial interface without a stable, officially authorized public contract. Mobilism's official pages were inaccessible during research, and no supported integration API was established. Other requested repositories provide useful data-flow and robustness ideas, but do not resolve provider authorization. A tested boundary is useful while those gates remain open; a working-looking source UI would overstate the evidence.

## Consequences

- `data:providers` can be tested without Android and does not make the guest catalogue depend on acquisition services.
- The prototype tests parsing, error isolation, cancellation, bounded transfer and format envelopes with local fixtures only.
- Authorization provenance is an explicit user statement and is not proof of rights or provider approval.
- Envelope validation is not a full reader parser, malware scan, SAF integration, or durable download-job system.
- Before application integration, add the Android source-management and edition-selection flows, authorized provider verification, durable WorkManager state/recovery, and a security review.
- No source project code is copied; endpoint/data-flow adaptation and inspected paths are documented in `data/providers/NOTICE.md` and `docs/PROVIDERS.md`.
