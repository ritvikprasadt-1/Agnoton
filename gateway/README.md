# Brain Gateway v0

Use Workers Free with a SQLite Durable Object. The Worker issues signed device sessions, streams OpenAI-compatible completions through two configured providers, and reserves a conservative daily cost before contacting either provider.

## Run locally

From the repository root, install the pinned Wrangler version.

```sh
npm ci --prefix spikes/gateway
node --test gateway/worker.test.mjs spikes/gateway/worker.test.mjs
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
| `ALLOW_PAID` | Defaults to off. Set true only after approving a priced provider and its budget. |
| `SMART_PRIMARY_*` and `SMART_BACKUP_*` | Optional second provider pair under the same worst-case budget |

The free-tier setup uses zero for both spend fields, and requires separately verified free provider plans. The gateway accepts at most 32 KiB of input and requests at most 128 output tokens per attempt. Set the reservation before selecting models with paid usage. A reserved amount stays consumed for the day even when the request is interrupted. The UTC limits are 20 replies per device, 80 replies per IP bucket, 200 replies across the gateway, and 20 new sessions per IP bucket.

## Connect an app

1. Run a configuration check with `GET /v1/config` and verify that `available` is true.
2. In Agnoton, save the root HTTPS URL in **Settings → Brain Gateway** and enable cloud chat.
3. In **Doctor**, select **Check gateway**. Send a generic prompt from Chat and look for the Fast or Smart badge on the reply.
4. Verify primary and backup live using a test deployment that intentionally returns a primary 503. Revert to the intended provider configuration after the test.

The Android app calls `POST /v1/session` without a provider key and writes the signed session into Keystore-encrypted data. Then it uses `POST /v1/chat` with the session as a bearer token. Cloud settings apply to text chat only. The gateway keeps no message log in this version. Choose provider agreements that match the prompts you intend to send.

## Preview a deployment

```sh
spikes/gateway/node_modules/.bin/wrangler deploy --dry-run --config gateway/wrangler.jsonc
```

The checked-in configuration leaves the Worker without a public development subdomain. Set up an authorized HTTPS route in the Cloudflare account before deploying, and check both secret bindings and spend reservations before accepting traffic.

[Workers deployment](https://developers.cloudflare.com/workers/wrangler/commands/#deploy) · [SQLite Durable Objects on the Free plan](https://developers.cloudflare.com/durable-objects/platform/pricing/)
