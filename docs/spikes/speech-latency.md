# S5 · TTS and streaming STT

**Blocked.** Target-phone measurements are pending. Samples collected 0.

On the target phone, synthesize the same ten fixed utterances with pinned Piper and Kokoro voices. Log wall time, time to first audio and output duration for each utterance. Divide wall time by output duration for the real-time factor, and report p50 and p95. A factor below 1 means synthesis finishes faster than playback. Replay ten English and ten Hindi utterances through the streaming STT and VAD path. Time the first partial transcript from speech onset and the final transcript from speech end. Record model, voice, Android build and failed utterances. Keep the speech-chain result distinct from the 1.5 s cloud response target.

[sherpa-onnx Android speech examples](https://github.com/k2-fsa/sherpa-onnx/tree/master/android)
