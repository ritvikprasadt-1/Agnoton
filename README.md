# Agnoton

Agnoton is an Android-first personal agent for visual explanations, phone and web tasks, and an always-available companion. The Phase 1 app includes a branded orb, local chat, encrypted history, settings and the optional Brain Gateway.

| Edition | Application ID |
| --- | --- |
| Play | `com.agnoton.app` |
| Power | `com.agnoton.app.power` |

## Build

Use JDK 21, Android platform 36 and Android build-tools 35.0.0. The minimum Android version is API 26.

```sh
./gradlew check
./gradlew -Pphase0SmokeSigning=true :app:assemblePlayRelease :app:assemblePowerRelease
./gradlew -PagnotonGatewayUrl=http://127.0.0.1:8788 :app:assemblePlayDebug
bash scripts/emulator-smoke.sh
```

The smoke script expects one booted Android emulator and Node 24. The debug APK uses the local gateway fixture. The signing flag uses the Android debug key for local installation. Store distribution requires owner-controlled signing.

## Test from an Android phone

Download the Play artifact, extract the ZIP, and open `app-play-release.apk`. Start with **Calculate 24 × 18** in Chat. [Play test APK](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/46870133914/artifacts/15597367972)

## Project status

[Product brief](AGENTS.md) · [Audit](docs/AUDIT.md) · [Progress](docs/PROGRESS.md) · [Spike reports](docs/spikes/) · [Decision records](docs/decisions/)

The build has two Android modules, a debug scene spike and a Worker for optional cloud chat. [Gateway runbook](gateway/README.md)

```mermaid
flowchart LR
  App[Android Play and Power app] --> Design[Compose theme and tokens]
  App -. debug editions .-> Scene[Offline WebView scene spike]
  Client[Test client] --> Worker[Gateway spike]
  Worker --> Primary[Primary completion provider]
  Worker --> Backup[Backup completion provider]
  Worker --> Budget[Daily budget Durable Object]
```
