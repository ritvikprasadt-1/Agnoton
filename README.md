# Agnoton

Agnoton is an Android-first personal agent for visual explanations, phone and web tasks, and an always-available companion. The app includes local chat, encrypted history, settings, an optional Brain Gateway and a visual Canvas.

| Edition | Application ID |
| --- | --- |
| Play | `com.agnoton.app` |
| Power | `com.agnoton.app.power` |

## Build

Use JDK 21, Node 24, Android platform 36 and Android build-tools 35.0.0. The minimum Android version is API 26.

```sh
./gradlew check
./gradlew -Pphase0SmokeSigning=true :app:assemblePlayRelease :app:assemblePowerRelease
./gradlew -PagnotonGatewayUrl=http://127.0.0.1:8788 :app:assemblePlayDebug
bash scripts/emulator-smoke.sh
```

The smoke script expects one booted Android emulator and Node 24. The debug APK uses the local gateway fixture. The signing flag uses the Android debug key for local installation. Store distribution requires owner-controlled signing.

## Test from an Android phone

Download the Play artifact, extract the ZIP, and open `app-play-release.apk`. Open **Canvas** and select **How satellites stay in orbit**. The CI preview installs beside the regular package and uses its own app storage. [Latest Phase 2 workflow runs](https://github.com/ritvikprasadt-1/Agnoton/actions/workflows/phase-zero.yml?query=branch%3Aphase-2)

## Project status

[Product brief](AGENTS.md) · [Audit](docs/AUDIT.md) · [Progress](docs/PROGRESS.md) · [Spike reports](docs/spikes/) · [Decision records](docs/decisions/)

The build has two Android modules, an offline scene renderer and a Worker for optional cloud chat and explainers. [Canvas guide](canvas/README.md) [Gateway runbook](gateway/README.md)

```mermaid
flowchart LR
  App[Android Play and Power app] --> Design[Compose theme and tokens]
  App --> Scene[Offline WebView canvas]
  App --> Worker[Brain Gateway]
  Worker --> Cache[Public scene cache]
  Worker --> Primary[Primary completion provider]
  Worker --> Backup[Backup completion provider]
  Worker --> Budget[Daily budget Durable Object]
```

## Studio preview

Use the Studio build on Android to try a rotatable pulsar lesson, 3D GLB export, plotted functions, searchable chapters and vector markup. The Studio test APK installs alongside the previous preview. Open the three-dot menu in Chat for commands, or tap the back arrow for history.

[Build master prompt](docs/prompts/BUILD_MASTER_PROMPT.md) · [Brain system prompt](docs/prompts/BRAIN_SYSTEM_PROMPT.md) · [Studio CI](https://github.com/ritvikprasadt-1/Agnoton/actions/workflows/phase-zero.yml?query=branch%3Astudio)
