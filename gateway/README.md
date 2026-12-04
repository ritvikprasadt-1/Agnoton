# Brain Gateway v0

Use Workers Free with a SQLite Durable Object. The Worker issues signed device sessions, streams OpenAI-compatible completions through two configured providers, and reserves a conservative daily cost before contacting either provider.

## Run locally

From the repository root, install the pinned Wrangler version.

```sh
npm ci --prefix spikes/gateway
node --test gateway/*.test.mjs spikes/gateway/worker.test.mjs
spikes/gateway/node_modules/.bin/wrangler dev --config gateway/wrangler.jsonc
```

For a live test, put environment values into the ignored `gateway/.dev.vars`. For a deployment, use Worker settings for ordinary variables and [Workers secret bindings](https://developers.cloudflare.com/workers/configuration/secrets/) for the signing key and provider keys.

| Binding | Value |
| --- | --- |
| `DEVICE_SIGNING_KEY` | Random secret at least 32 characters long |
| `PRIMARY_URL` and `BACKUP_URL` | Full HTTPS Chat Completions URLs |
| `PRIMARY_MODEL` and `BACKUP_MODEL` | Provider model IDs |
| `PRIMARY_KEY` and `BACKUP_KEY` | Separate provider credentials stored as secrets |
| `DAILY_SPEND_MICROS` | Total daily dollar cap in millionths of a dollar |
| `MAX_REPLY_SPEND_MICROS` | A conservative upper bound for the maximum input and output on both attempts |
| `SCENE_MAX_REPLY_SPEND_MICROS` | Separate worst-case reservation per scene miss across both possible provider attempts. Set zero only for verified free plans. Omit to leave cloud scenes disabled. |
| `ALLOW_PAID` | Defaults to off. Set true only after approving a priced provider and its budget. |
| `SMART_PRIMARY_*` and `SMART_BACKUP_*` | Optional second provider pair under the same worst-case budget |

The free-tier setup uses zero for both spend fields, and requires separately verified free provider plans. The gateway accepts at most 32 KiB of input and requests at most 128 output tokens per attempt. Set the reservation before selecting models with paid usage. A reserved amount stays consumed for the day even when the request is interrupted. The UTC limits are 20 replies per device, 80 replies per IP bucket, 200 replies across the gateway, and 20 new sessions per IP bucket.

## Connect an app

1. Run a configuration check with `GET /v1/config` and verify that `available` is true.
2. In Agnoton, save the root HTTPS URL in **Settings → Brain Gateway** and enable cloud chat.
3. In **Doctor**, select **Check gateway**. Send a generic prompt from Chat and look for the Fast or Smart badge on the reply.
4. Verify primary and backup live using a test deployment that intentionally returns a primary 503. Revert to the intended provider configuration after the test.

The Android app calls `POST /v1/session` without a provider key and writes the signed session into Keystore-encrypted data. Then it uses `POST /v1/chat` with the session as a bearer token. Cloud settings apply to chat and new explainer requests. The gateway keeps no message log in this version. Choose provider agreements that match the prompts you intend to send.

## Stream visual scenes

Call `POST /v1/scene` with the signed device token and a JSON body such as `{"topic":"Orbit","sharePublic":true}`. The response uses `application/x-ndjson` and ends in a validated `end` operation. The `scenes` flag in `GET /v1/config` checks the spend configuration. Each request consumes daily energy. A cache miss reserves the configured scene cost and requests at most 3,600 completion tokens per attempt.

Only explicit public requests can resolve Wikipedia articles and use the shared cache. The Worker keys the seven-day cache by schema and canonical article ID, replaces all model-supplied URLs with the resolved reference, and writes only complete scenes. An ungrounded request has no source link. The two SQLite Durable Objects bind automatically with the Wrangler migrations. Test against the provided HTTP fixtures before enabling a live route.

## Preview a deployment

```sh
spikes/gateway/node_modules/.bin/wrangler deploy --dry-run --config gateway/wrangler.jsonc
```

The checked-in configuration leaves the Worker without a public development subdomain. Set up an authorized HTTPS route in the Cloudflare account before deploying, and check both secret bindings and spend reservations before accepting traffic.

[Workers deployment](https://developers.cloudflare.com/workers/wrangler/commands/#deploy) · [SQLite Durable Objects on the Free plan](https://developers.cloudflare.com/durable-objects/platform/pricing/)

## Optional image model

Studio sends `POST /v1/illustration` with the signed session bearer token and `{"topic":"image brief","sharePublic":false}` after a user taps **Generate with image model**. Set `IMAGE_PROVIDER_URL` to the provider’s HTTPS image generation endpoint, set `IMAGE_PROVIDER_MODEL` and `IMAGE_MAX_REPLY_SPEND_MICROS`, and store `IMAGE_PROVIDER_KEY` as a Worker secret. Set `IMAGE_PROVIDER_SIZE` if the provider requires a size other than `512x512`. The adapter expects PNG or JPEG base64 in the first `data[].b64_json` field. It returns a bounded payload and charges the signed device quota and configured daily budget. Offline procedural artwork remains available when image generation is unavailable.
