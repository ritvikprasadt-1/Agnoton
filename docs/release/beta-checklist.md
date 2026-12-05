# Agnoton beta checklist

| Gate | Evidence required |
| --- | --- |
| Preview compile, lint, tests | GitHub Agnoton build and smoke checks |
| Production Power signature and update channel | Owner-authorized release run with the same private key across updates, matching certificate fingerprint and APK hash |
| Play policy review | Check the Play checklist, validate production AAB and its signing identity, then complete Data safety and the foreground-service declaration |
| Offline end-to-end | On OPPO CPH2495 and another phone, complete the airplane-mode script including real microphone and Termux |
| Battery and secure windows | Eight-hour idle on OPPO and Samsung, record settings, WorkManager delivery and a lock/call check |
| Baseline profile and frames | App startup rules captured on Android 16 and added to the build. Measure frames and startup on the production package with a matched Macrobenchmark run. |
| Accessibility | TalkBack, Reduce Motion, contrast and 200% font size on both editions |
| Beta reliability | At least 99.5% crash-free beta sessions. Collect owner-approved beta results over a stated interval and publish the numerator and denominator. |
| Store material | Review [listing copy](listing.md) and publish [the privacy policy](privacy-policy.md) at a public URL before submission |

The eight-hour physical run, production startup benchmark, physical TalkBack pass and beta reliability percentage remain open. Use `scripts/beta-device-check.sh <package> <evidence-dir>` on an authorized test device to collect startup, frame, process exit and memory diagnostics. Calculate beta-wide reliability from a measured session sample. [Emulator results](../spikes/offline-beta.md)
