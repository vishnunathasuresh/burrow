# Design

## Direction authority

The user pins the world and first-surface experience: “Nuvio like catalogue and all … streaming like interface applied to books … follow closely”, plus “black, charcoal, grey and warm neutral palette”, lowercase wordmark and supplied organic arch. App screens are built directly in native Compose. No new aesthetic selection is needed.

## Surfaces

Home leads with a featured real book, then horizontally browsable cover rows and a real series invitation. Discover makes search and genres immediately available. Details give cover, title, author, description, subjects, provenance, series membership and a clear save action. Editions/sources will appear in a secondary sheet when functional. Library describes availability honestly; Readlist works without files. Empty states explain the next useful action; errors preserve usable cached content.

## Tokens

Manrope is the interface family; Lora supplies selected editorial headings. Fonts are bundled under SIL OFL 1.1. Type roles, neutral surfaces and semantic contrast derive from a single Compose theme. Spacing follows 4/8/12/16/24/32/48 dp; covers retain a 2:3 portrait ratio. Cover content supplies colour; no wallpaper-driven palette. Light warm paper and dark ink are equally designed, with a system/light/dark setting.

Native interaction conventions remain: 48 dp touch targets, keyboard search, Back, insets, scroll restoration and accessible text. Compact screens use four bottom destinations; larger widths use a navigation rail. Cover fallback carries the title, not a fake cover. Descriptions and missing metadata are never fabricated.

## Motion

Short, finite fades/size changes and spring-free calm transitions; system animator duration scale controls them. No automatic carousel, continuous shimmer, decorative blur or shader loop. The organic opening signature is reserved for the future reader entry; do not spend it on every navigation. Shared-element motion awaits measured reader/navigation implementation.

## Assets

Supplied PNGs are preserved byte-for-byte in assets/brand/originals and are the source for `scripts/generate_android_branding.py`. The script traces the white-on-transparent arch into one tight 66 dp VectorDrawable. Android adaptive icons place it on charcoal within the centered 66 dp safe zone and expose that same geometry as the themed monochrome layer. Legacy launcher PNGs are generated only for density compatibility; the app header uses the vector directly and tints it from the active light or dark theme. `t3code.json` points T3 Code to a white-on-charcoal export. Existing splash and overlay/bubble artwork is kept separate. Physical-device launcher mask and splash review remain a release check.
