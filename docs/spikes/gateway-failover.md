# S7 · Worker stream failover

**Local fixture gate passed.** Nine Node tests used two loopback HTTP completion endpoints with real SSE bodies. Primary-to-backup time in the metadata-only stall test was 2,009 ms. Tests cover 429, 503, empty streams, non-retryable request errors, a midstream disconnect, both upstreams failing, input limits and test authentication.

Wrangler 4.170.0 built the Worker in dry-run mode with a 6.19 KiB bundle and 2.22 KiB gzip size.

**Live provider gate blocked.** No provider secret bindings were available. The spike is a standalone Worker and uses no APK credentials.

```sh
node --test spikes/gateway/worker.test.mjs
cd spikes/gateway
npm ci
npx wrangler deploy --dry-run
```

For a local live-provider run, use a git-ignored `.dev.vars` in the gateway directory with `TEST_TOKEN`, `PRIMARY_URL`, `PRIMARY_MODEL`, `PRIMARY_KEY`, `BACKUP_URL`, `BACKUP_MODEL` and `BACKUP_KEY`. Use full Chat Completions endpoint URLs and test input without personal data. For a deployed Worker, configure keys and the test token as [Cloudflare secrets](https://developers.cloudflare.com/workers/configuration/secrets/).

Run `npm run dev`. Send a streaming completion request to `POST /v1/chat` with a Bearer test token and a JSON `messages` array. Record `x-agnoton-provider`, first-content latency and stream completion. Reverse the configured provider order and repeat. Replace the primary with the controlled fixture returning 503 or delaying its first content token. Repeat with the backup live and verify a single SSE stream from the backup.

[Worker Streams API](https://developers.cloudflare.com/workers/runtime-apis/streams/)
