# S4 · LiteRT-LM and Gemma

**Blocked.** Target-phone measurement is pending. Samples collected 0.

Load the pinned Gemma 4 E2B LiteRT-LM model on the target phone using an Android sample harness. Record model revision, checksum, backend, available RAM, device and OS. Run three cold loads and a fixed 128-token generation five times with the phone unplugged. Log load latency, first-token latency and generated tokens per second. Sample `adb shell dumpsys meminfo <package>` and `adb shell dumpsys thermalservice` before and during the run. Record peak PSS, thermal status, failed loads and sustained throughput after a five-minute continuous run.

[LiteRT-LM Kotlin API](https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md) · [Google Gemma 4 E2B Android example](https://github.com/google-ai-edge/litert-samples/tree/main/samples/litert/qualcomm/gemma4/cpu_gpu)
