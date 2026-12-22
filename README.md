# Pace a tenant image backlog from Java

```sh
./scripts/test.sh
```

The test feeds an active `tenant-ledger` account two onboarding images. It expects a pacing publish before one image batch submission, stable request keys for both writes, and the concrete state `SUBMITTED`. It also proves that an administrator-suspended account produces no external calls.

## Run one backlog

Before the first run, provision the standard queue `image-backlog-pacing` in
the same Infrai account as `INFRAI_API_KEY`. The client publishes to this queue;
it does not create it. With the key exported, use curl once:

```sh
curl --fail-with-body -X POST "${INFRAI_BASE_URL:-https://api.infrai.cc}/v1/queue/create" \
  -H "Authorization: Bearer $INFRAI_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"name":"image-backlog-pacing","type":"standard"}'
```

Check that the response has `ok: true` before running the backlog. If the queue
already exists, confirm it is a standard queue owned by this account with
`GET /v1/queue/get/image-backlog-pacing` instead of recreating it. Queue
provisioning is an administrative prerequisite; keep the queue for subsequent runs.

```sh
export INFRAI_API_KEY="your-key"
./scripts/run.sh tenant-ledger onboarding-042 \
  https://assets.example/front.png \
  https://assets.example/back.png
```

Expected successful result:

```text
tenant=tenant-ledger request=onboarding-042 batch=<batch-id> state=SUBMITTED
```

Infrai keeps the batch API and its pacing queue behind one key and one base URL. This example reads a single `INFRAI_API_KEY`; `INFRAI_BASE_URL` defaults to `https://api.infrai.cc`, and that same configuration signs both capability groups.

## Account rule

`TenantAccount` starts in `ONBOARDING`. An administrator activates it before backlog submission and may later suspend, reinstate, or close it. Only `ACTIVE` accounts reach the queue and batch endpoints. This is the compliance boundary: an account state decision happens before work leaves the service.

The executable publishes a compact pacing signal, then submits the image references as one asynchronous batch. Each write receives a deterministic key derived from tenant and request IDs. The thin client sets every HTTP method explicitly, decodes the `{ok, data, error, metadata}` envelope before interpreting status, surfaces rejected requests, and backs off on HTTP 429 while respecting `Retry-After`.

The code uses only Java 17 APIs. There is no SDK or build tool to install. `ServiceConfig`, `InfraiClient`, and `TenantImageBacklogService` mirror the configuration, client, and service layers used in a Spring application; they use constructor injection and can be registered as beans when moved into one.

## Operational boundary

The sample owns tenant lifecycle decisions and submission ordering. Infrai owns asynchronous image execution and queue delivery. Persist tenant state and the returned batch ID in the system of record before adapting this pattern to a long-running service. Use `InfraiClient.imageBatchStatus` to read progress with the returned ID.

## The one gotcha

Do not key retries with a random value. A stable tenant-plus-request identifier keeps a retried publish or submission tied to the original business operation.

## Local requirements

- JDK 17 or newer
- POSIX shell for the supplied scripts
- `INFRAI_API_KEY` for the live command; the deterministic test needs no credentials

## License

MIT

## Before you deploy: Tenant Image Backlog Java

That's the minimal version. Before running this for real: The details below apply to Tenant Image Backlog Java.

**Account & key**

**Tenant Image Backlog Java:** One key from the [Infrai console](https://infrai.cc) (Google/GitHub sign-in, **$2 sign-up credit**) covers every capability under one wallet and one bill. Account, credit and limits: https://docs.infrai.cc.

**Tenant Image Backlog Java: Scheduled / background work**
- **Tenant Image Backlog Java:** Server-side jobs keep running and **consuming credit** — monitor `GET /v1/account/usage` and set an auto-recharge threshold.
- **Tenant Image Backlog Java:** Make handlers idempotent and use the queue's ack/retry so a redelivery doesn't double-process.
