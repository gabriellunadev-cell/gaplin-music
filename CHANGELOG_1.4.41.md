# Gaplin Music 1.4.41

## Visual "Aurora"
- Add Aurora visual identity tokens (glass + gradients) in `GaplinDesign.kt`.
- Use a glass navigation bar and glass mini player.
- Use an aurora glow on the full player background.
- Use the aurora gradient on the Downloads search card.

## Search, downloads and performance
- Cancel stale YouTube searches so slow results cannot overwrite a newer query.
- Skip a download when the file is already downloaded (no duplicate after clearing history).
- Memoize download task mapping to avoid re-parsing task metadata on every recomposition.
- Explain out-of-disk-space download failures in plain language.
- Retry aborted and closed download connections as transient failures.

This build is a debug APK intended for installation testing.
