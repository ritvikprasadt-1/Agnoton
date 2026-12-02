# 0002 Use the same captured frames for MP4 and GIF

Render the S6 fixtures in an offline asset WebView in debug builds. For export, benchmark a shared frame capture path with a MediaCodec encoder and MediaMuxer for MP4. Evaluate a separate permissively licensed GIF encoder on the same frames because the Android muxer exposes no GIF output format. Adopt the production export pipeline after mobile performance and file playback tests. [Android MediaMuxer output formats](https://developer.android.com/reference/android/media/MediaMuxer.OutputFormat)
