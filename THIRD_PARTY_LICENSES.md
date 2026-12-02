# Third-party licences

The Phase 0 Android app uses Google AndroidX libraries under Apache-2.0. The [AndroidX source and licences](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt) cover Activity, Compose, Material 3, their AndroidX dependencies, and WebKit in debug builds. The Kotlin runtime is [Apache-2.0](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt).

The source-built app icon and scene fixtures are Agnoton assets. Roamies informed the interaction audit and its code and artwork are absent from the project. [Roamies licence](https://github.com/KenKaiii/Roamies/blob/main/LICENSE)

Gradle, the Android SDK, ktlint, detekt, Wrangler and Node are build and test tools. Their packages are outside the Android app. The Worker has no runtime package dependency.

Phase 1 adds AndroidX Navigation, Lifecycle, DataStore and SplashScreen (Apache-2.0), the Kotlin serialization runtime ([Apache-2.0](https://github.com/Kotlin/kotlinx.serialization/blob/master/LICENSE.txt)), and OkHttp and Okio ([Apache-2.0](https://github.com/square/okhttp/blob/master/LICENSE.txt)). JUnit is used only in local tests. The orb artwork uses original Compose drawing code.
