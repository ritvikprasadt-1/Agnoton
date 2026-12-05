# Run 1 acceptance and device check

- M0 maps the two Android modules and both Node projects. Existing encrypted preferences decode the new flags as false.
- M1 covers streaming order, serialized generation, cancellation acknowledgement, deadlines and error mapping. The JVM adapter tests exercise mapping with an injected runtime.
- M2 resolves the verified E2B and E4B pins before packaging. Experimental entries remain informational. A trusted gateway config may submit `preferredLocalModels` to reorder known entries after an owner-initiated Doctor check with cloud enabled. It cannot replace the file hash, URL or license. Downloads use WorkManager and require Wi-Fi by default. An interrupted transfer resumes when the server supports the correct byte range.
- M3 exposes opt-in T0 chat and incremental JSON Lines Canvas generation. Tools describe a function and return a structured call. The app does not invoke it as a side effect of inference. Standard signed builds open empty chat and Canvas workspaces. Browser and explicit developer fixtures retain the previous 20-prompt corpus.

## OPPO CPH2495, Android 15

1. In Settings, open **Developer tools** and turn on **Show Model Lab**. Select **Model Lab**.
2. Select **Gemma 4 E2B IT**. Tap **Import file** and choose the official `gemma-4-E2B-it.litertlm` from Files, or use **Download on Wi-Fi**. Check that the app shows **Installed**. The approved file is 2,588,147,712 bytes and pin `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`. A differently quantized or older checkpoint needs a separately verified catalog entry.
3. Select GPU and tap **Load** to see the backend used. Enter a short prompt and tap **Generate**. Test Stop while tokens are visible. Try CPU if the device has a usable CPU backend and fails the GPU path.
4. Tap **Run benchmark**. Open **Downloads/agnoton-bench** in Files and check the device, backend, first-token latency and throughput fields. Keep MTP off for a baseline.
5. In Settings, switch on **Use Local Brain for chat and Canvas**. Enable airplane mode, turn off Wi-Fi, and ask a question in Chat. On a new Canvas board, ask for a new animation such as what happens to particles near a charged wire. Verify that the scene streams, plays and reopens from the drawer. Local-only generated scenes stay on the phone.
6. On Power, open **Device control → Background → Test private display** and record the result. This probe renders an Agnoton-owned window on a private display and checks the return frame. It exercises the supported Android API without relying on shell identity. External app launch, touch injection and window inspection require the separately recorded Shizuku qualification on the actual OEM build.

## Sources

- [Gemma 4 E2B official LiteRT checkpoint](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/2e12bfd869b2962984f97a1f2a26807316d534cc)
- [Gemma 4 E4B official LiteRT checkpoint](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/tree/f254b5ba6e36f7d89cc7892e268e9877bc20f0a0)
- [LiteRT-LM Kotlin integration](https://developers.google.com/edge/litert-lm/android)
