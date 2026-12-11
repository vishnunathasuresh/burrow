# Working on Burrow

Read README.md and docs/{PRODUCT,ARCHITECTURE,DESIGN,PROVIDERS,ROADMAP}.md before changing direction. The user has approved project initiation and the initial catalogue milestone.

- Keep main releasable. Use a feature/integration branch per subsystem, focused commits and PRs; merge verified work to main. Maximum three active unmerged PRs.
- One primary implementation agent by default; delegate only independent work. Maximum two concurrent implementation agents. Preserve others' changes.
- The user now requests large independent work packages for Luna (`gpt-6-luna`), Terra (`gpt-6.1-terra`) for complex work/review, and Sol 6.1 (`gpt-6.1-sol`) for fixes and workflow design. Check availability; never silently substitute a different model.
- Use Kotlin/Compose, native Android interaction and the Gradle version catalogue. Use ui-sdk only if the user explicitly asks.
- Real metadata in production. Fixtures belong only in tests/previews. Books exist independently of files. Never fabricate series order, ratings, available editions or catalogue rankings.
- Personal state stays local. No mandatory account/server, bundled private credentials, analytics, automatic cloud backup or untrusted code loading.
- First acquisition research targets in parallel: Z-Library (including explicit mirror configuration) and Anna's Archive; Mobilism and the other authorized-source candidates continue in parallel. These are not shipped integrations until access, authorization and reliability are verified. Do not silently substitute a provider.
- Include an optional onboarding reminder about supporting providers such as Z-Library and Anna's Archive only if their integration and support links are verified; never pressure users or imply an unverified source is supported.
- No authentication bypass, DRM circumvention or unauthorized downloading. Never transfer credentials/cookies across unverified mirror hosts or log secrets.
- V1: customizable reflowable EPUB and DRM-free AZW3 (original retained; local derived reading copy allowed), basic PDF, M4B. Do not claim unsupported formats work.
- Run formatting, unit tests, lint and APK build. Use fixtures/MockWebServer for routine CI. Verify actual Android UI and persistence; report emulator vs physical-hardware evidence honestly.
- Use the T3 Device panel and its returned agent-device command for device UI interaction. No browser shells for the Android app.
- Record architectural changes in docs/decisions; update canonical documents rather than generating competing specifications.
