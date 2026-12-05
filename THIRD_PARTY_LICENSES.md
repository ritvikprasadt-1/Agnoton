# Third-party licences

The Phase 0 Android app uses Google AndroidX libraries under Apache-2.0. The [AndroidX source and licences](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt) cover Activity, Compose, Material 3, their AndroidX dependencies, and WebKit in debug builds. The Kotlin runtime is [Apache-2.0](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt).

The source-built app icon and scene fixtures are Agnoton assets. Roamies informed the interaction audit and its code and artwork are absent from the project. [Roamies licence](https://github.com/KenKaiii/Roamies/blob/main/LICENSE)

Gradle, the Android SDK, ktlint, detekt, Wrangler and Node are build and test tools. Their packages are outside the Android app. The Worker has no runtime package dependency.

Phase 1 adds AndroidX Navigation, Lifecycle, DataStore and SplashScreen (Apache-2.0), the Kotlin serialization runtime ([Apache-2.0](https://github.com/Kotlin/kotlinx.serialization/blob/master/LICENSE.txt)), and OkHttp and Okio ([Apache-2.0](https://github.com/square/okhttp/blob/master/LICENSE.txt)). JUnit is used only in local tests. The orb artwork uses original Compose drawing code.

Phase 2 uses AndroidX WebKit (Apache-2.0) for the app's local asset origin. The renderer bundles KaTeX, Rough.js and gifenc under MIT, and Math.js under Apache-2.0. Mermaid is a development tool that generates the built-in SVG graphics. The APK ships those graphics and their notices. KaTeX emits MathML using system fonts. Its SIL Open Font License font files are excluded from the app. The asset build inspects the actual bundle dependencies for MIT, Apache-2.0 and BSD licences and writes their notices into the APK. Ajv, esbuild and Playwright are used in builds or tests.

- [KaTeX](https://github.com/KaTeX/KaTeX/blob/main/LICENSE)
- [Mermaid](https://github.com/mermaid-js/mermaid/blob/develop/LICENSE)
- [Rough.js](https://github.com/rough-stuff/rough/blob/master/LICENSE)
- [gifenc](https://github.com/mattdesl/gifenc/blob/main/LICENSE.md)
- [Math.js](https://github.com/josdejong/mathjs/blob/develop/LICENSE)

Studio adds Konva for the vector editor and Three.js for interactive 3D and GLB. Both are MIT. The bundle retains their notices, and the adaptive launcher artwork is original to Agnoton.

- [Konva](https://github.com/konvajs/konva/blob/master/LICENSE)
- [Three.js](https://github.com/mrdoob/three.js/blob/dev/LICENSE)

Phase 4 uses jsoup 1.21.2 under MIT to extract text from HTML. The offline snapshot WebView receives escaped text. [jsoup licence](https://jsoup.org/license)

Phase 6 adds AndroidX Room and WorkManager (Apache-2.0). KSP runs at build time. [AndroidX license](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt)

Phase 7 uses LiteRT-LM 0.16.1 and the optional SmolLM2 360M checkpoint, both Apache-2.0. Model weights download separately. Android and Termux supply optional speech and Python services, respectively. [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) · [SmolLM2](https://huggingface.co/litert-community/SmolLM2-360M-Instruct)

Phase 2B adds optional revision-pinned [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) and [Gemma 4 E4B](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm) Apache-2.0 checkpoints. The APK contains catalog metadata only. FunctionGemma and EmbeddingGemma are listed with `LicenseRef-Gemma` and remain unavailable for download through Agnoton pending an approved licensing decision. GGUF entries are informational until their runtime and manifests are qualified.
