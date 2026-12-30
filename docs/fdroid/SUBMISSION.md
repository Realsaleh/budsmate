# F-Droid submission notes

Prepared, not submitted yet. Submission needs the maintainer's approval.

## Inclusion check

- License: MIT, full text in LICENSE.
- No proprietary dependencies: pure Java, no Gradle, no Google Play services, no Firebase, no tracking or ads libraries. Only Android SDK build tools (aapt2, javac, d8, zipalign, apksigner).
- Anti-features: none. No ads, no tracking, no non-free network services. The only network use is an optional, manual update check against the GitHub releases API, triggered by the user from the About screen.
- Source is complete and builds from a clean checkout with `bash build.sh` (needs JDK 17 and Android SDK build-tools 34). Without signing secrets it produces a debug-signed APK; F-Droid signs with its own key as usual.
- Metadata: fastlane structure in `fastlane/metadata/android/` (en-US and fa), icon 512x512, screenshots, changelogs for versionCodes 14 and 15.

## fdroiddata merge request text

Title: New app: BudsMate (com.pixelspark.freebuds)

Body:

BudsMate is an unofficial companion app for Huawei FreeBuds earbuds: battery levels, noise cancelling, EQ, touch gestures, low latency, find-my-earbuds, a battery widget and history. It detects the earbud model over Bluetooth and shows only that model's features.

- Source: https://github.com/Realsaleh/budsmate
- License: MIT
- No proprietary dependencies, no tracking, no ads. Pure Java, builds without Gradle via build.sh.
- Fastlane metadata included in the repo (en-US, fa).
- I am the upstream developer.

Metadata file: `metadata/com.pixelspark.freebuds.yml` (copy of docs/fdroid/com.pixelspark.freebuds.yml).

## Remaining steps

1. Maintainer approval to submit.
2. Fork gitlab.com/fdroid/fdroiddata, add metadata/com.pixelspark.freebuds.yml, open MR with the text above.
3. Respond to reviewer feedback (build recipe may need tweaks, e.g. scandelete or sudo lines for SDK setup).
4. After inclusion, tag releases normally; AutoUpdateMode picks up new tags.
