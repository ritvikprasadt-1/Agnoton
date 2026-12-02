# Agnoton

Agnoton is an Android-first personal agent for visual explanations, phone and web tasks, and an always-available companion. The Phase 0 app launches an offline Compose shell in two editions.

| Edition | Application ID |
| --- | --- |
| Play | `com.agnoton.app` |
| Power | `com.agnoton.app.power` |

## Build

Use JDK 21, Android platform 36 and Android build-tools 35.0.0. The minimum Android version is API 26.

```sh
./gradlew check
./gradlew -Pphase0SmokeSigning=true :app:assemblePlayRelease :app:assemblePowerRelease
bash scripts/emulator-smoke.sh
```

The smoke script expects one booted Android emulator or an authorized test phone. The signing flag uses the Android debug key for local installation. Store distribution requires owner-controlled signing.

## Phase 0

[Product brief](AGENTS.md) · [Audit](docs/AUDIT.md) · [Progress](docs/PROGRESS.md) · [Spike reports](docs/spikes/) · [Decision records](docs/decisions/)

The build has two Android modules and a standalone Worker spike.

```mermaid
flowchart LR
  App[Android Play and Power app] --> Design[Compose theme and tokens]
  App -. debug editions .-> Scene[Offline WebView scene spike]
  Client[Test client] --> Worker[Gateway spike]
  Worker --> Primary[Primary completion provider]
  Worker --> Backup[Backup completion provider]
```
