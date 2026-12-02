# 0001 Start with two Android modules

Keep Android composition, flavour manifests and smoke entry points in `:app`. Put reusable Compose design tokens and the theme in `:core:design`. Add feature modules as working slices create boundaries. Target Android 16 (API 36), the Google Play requirement for phone apps on 2 December 2026, and keep min SDK 26. The Play and Power application IDs can install side by side. Use debug-key signing only with the explicit Phase 0 smoke flag. [Google Play target requirements](https://developer.android.com/google/play/requirements/target-sdk)

Pin a compatible Gradle, Kotlin and Compose set in the version catalog. Lint treats app and manifest warnings as errors. The three dependency-update suggestions are disabled so that a newly published version does not silently invalidate a verified toolchain.

The app follows the published Play target floor until the next target SDK has been tested. Android Lint’s newer-OS recommendation is disabled for the app while the published floor is API 36.
