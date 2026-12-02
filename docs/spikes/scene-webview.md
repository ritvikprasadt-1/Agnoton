# S6 · Offline Scene DSL rendering

**Partial.** The debug harness bundles three hand-written JSON Lines scenes, a bounded vocabulary for SVG attributes, animation and frame sampling in an offline WebView. The physical FPS and media export gates are pending.

Desktop Chromium rendered Orbit, Timeline and Graph at 60.0 fps over 240 frame intervals per scene. The p95 interval was 16.7 ms, 16.7 ms and 16.8 ms respectively. [Output](../evidence/scene-chromium.txt) · [Orbit](../evidence/orbit.png) · [Timeline](../evidence/timeline.png) · [Graph](../evidence/graph.png)

The browser measurement covers the scene assets. Android WebView performance and media export need phone evidence.

## Run on the target phone

```sh
./gradlew :app:installPlayDebug
adb shell am start -W -n com.agnoton.app/com.agnoton.app.SceneSpikeActivity
```

1. Disable Wi-Fi and mobile data. Open Orbit, Timeline and Graph for four seconds each. Capture the FPS, p95 frame interval and sample count printed on screen. Repeat three times on a 60 Hz display. Record device model, Android version and WebView version.
2. Capture a fixed-duration frame sequence and feed the same frames to the MP4 and GIF paths once the encoders are integrated. Decode both files, inspect frame count, dimensions, timestamps, duration and playback, and log wall time and output bytes.
3. Verify the app can read only bundled scene resources and that the release APK excludes the debug activity.

The debug harness currently renders scenes and measures frames. It has no capture or encoder path.

The documented Android MediaMuxer output formats support an MP4 container. The GIF path needs a separate encoder. [Android MediaMuxer output formats](https://developer.android.com/reference/android/media/MediaMuxer.OutputFormat)
