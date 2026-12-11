# 0005: Integrate Gutenberg EPUB acquisition and LibriVox catalog search

Date: 2026-12-11

## Decision

Use Project Gutenberg's official OPDS 1.x search feed for the first book-acquisition flow. Search returns catalogue candidates only. Resolve a direct file link only after the user selects an edition and EPUB format; accept only exact HTTPS links on the official Gutenberg host whose OPDS record advertises the expected EPUB media type and filename. Pace catalogue requests, disable redirects, bound XML responses, and reject DTD/external entities. After a rights confirmation that explicitly names Gutenberg's U.S. rights statement and asks the user to check local law, stream and validate the file before saving to a SAF location.

Integrate LibriVox's public JSON feed for on-demand audiobook discovery. Preserve its chapter links and label the results chaptered MP3. Do not represent its ZIP as M4B or claim playback/download support before a compatible audio path exists.

## Rationale

Bookfetch CLI demonstrates an official Gutenberg OPDS search→detail→format selection flow. The official feed is explicitly intended for machine-to-machine discovery; a live checked search returned *Crime and Punishment* and its record advertised EPUB3 and Kindle/Mobipocket, not AZW3. The feed is expected to sunset in 2027, so the provider stays isolated behind the source contract. LibriVox provides a first-party metadata API and actual chapter MP3 URLs, which match audiobooker/audiobook-dl data models but not Burrow's currently selected M4B playback target.

The full Standard Ebooks OPDS feed requires membership; the anonymous full-feed probe returned 401. Z-Library's EAPI lacks a public stable officially authorized contract, and Mobilism's supported access was not verified. Those sources remain outside app registration. Neither a named GitHub project nor a returned result establishes the right to access a specific file.

## Consequences

- Users can discover Gutenberg editions from a book detail and save an advertised EPUB through Android's document picker.
- This foreground SAF flow does not yet create a Burrow local-publication record, reader session, WorkManager job, resume state or process-death recovery.
- The file has only bounded envelope validation; it is not a malware scan or a replacement for the eventual Readium/parser security boundary.
- There is no LibriVox player in this milestone, and M4B availability is not fabricated.
- Revisit OPDS2 or another official Gutenberg feed before the current XML OPDS sunset; test provider terms and rate behavior before broadening use.
- The app includes no Python/Go runtime or upstream source copy. Source revisions, paths and license provenance stay in `data/providers/NOTICE.md`.
