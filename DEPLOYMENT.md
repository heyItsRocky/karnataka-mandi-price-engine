# Deployment

The same Java engine runs in three places: the console (primary), a local web demo, and
a container on Railway (public, read-only). This file documents the deployed part so the
build can be reproduced or rolled back in minutes.

## What is deployed

| Item | Value |
|---|---|
| Public URL | https://web-production-cc7b9721.up.railway.app |
| Health check | `/healthz` → `ok` |
| Platform | Railway, Docker builder, region from the service settings |
| Source | GitHub `heyItsRocky/karnataka-mandi-price-engine`, branch `main` |
| Runtime | `eclipse-temurin:25-jre`, `-Xmx300m -XX:MaxMetaspaceSize=96m` |
| Data | 69 MB SQLite snapshot from the GitHub Release `data-v1`, SHA-256 checked at build |
| Mode | read-only; the process never writes to the database or the filesystem |

Railway auto-deploy is **off** for this service. Deploys are triggered explicitly with
the CLI (below) or with **Deploy** in the dashboard, so a commit alone does not change
the live site.

## How the image is built

`Dockerfile` is multi-stage:

1. **build** — `eclipse-temurin:25-jdk`; copies `src/` and `lib/`; runs
   `javac -encoding UTF-8 -Xlint:all -d out` over every source file.
2. **database** — `curlimages/curl`; downloads `karnataka.db` from the `data-v1`
   release and verifies its SHA-256 (`511757fd…0dd21`). A corrupted download fails the
   build instead of shipping bad data.
3. **runtime** — `eclipse-temurin:25-jre`; copies the compiled classes, the JDBC
   driver, `web/`, and the verified database; exposes port 8080 and starts
   `cropprice.WebMain` with `--mandi-db agmarknet/karnataka.db --web web`.

`railway.json` sets the Dockerfile builder and the health check (`/healthz`, 300 s
timeout, restart on failure, max 3 retries).

## Deploy from this machine

```bash
cd "$HOME/Projects/Java Project"

# one-time: the CLI reads the token already stored in ~/.railway
npx -y @railway/cli@latest status

# deploy the latest commit on main (not the local working tree)
npx -y @railway/cli@latest redeploy --from-source --yes

# watch it
npx -y @railway/cli@latest deployment list --json
```

`--from-source` is required: plain `redeploy` rebuilds the previous image without
pulling new code.

## Verify a deploy

```bash
B=https://web-production-cc7b9721.up.railway.app
curl -fsS "$B/healthz"                      # ok
curl -fsS "$B/api/meta"                     # rows, dateTo, generatedAt (server start)
for p in / /explore.html /districts.html /about.html; do
  curl -s -o /dev/null -w "%{http_code} $p\n" "$B$p"
done
```

A deploy is good when `/healthz` is `ok`, all four pages return 200, and
`generatedAt` is after the deploy started. In the browser, open each page once and check
the console for errors; the pages must show the nav bar and populated tables.

## Roll back

The pre-UI build (single page, verified) is preserved twice:

- branch `backup/pre-ui`
- tag `backup-pre-ui`
- commit `6c411c9`

Three ways back, fastest first:

1. Railway → Deployments → the deployment built from `142546a` → **Redeploy** (no build
   of new code, ~1 minute).
2. `git switch backup/pre-ui` and `./serve.sh --port 8080` — local, no network.
3. `npx -y @railway/cli@latest redeploy --commit 6c411c9 --yes`.

The console demo is unaffected by any web deploy: `./run.sh --demo` reads the local
database and never touches HTTP.

## Local run

```bash
./serve.sh --mandi-db agmarknet/karnataka.db --port 8080
```

First start compiles, then loads 257,381 records (about 60–90 s on this laptop); the
server prints `Web demo ready: http://localhost:8080` when it is listening. `PORT` is
honoured when `--port` is absent, which is what the container uses.

## API surface

| Endpoint | Purpose |
|---|---|
| `GET /healthz` | plain-text liveness probe used by Railway |
| `GET /api/meta` | dataset summary: rows, date range, districts, markets, crops, series, forecast-ready, min weeks, server start time |
| `GET /api/series` | legacy list of up to 400 forecast-ready series plus the default id |
| `GET /api/series?q=&district=&crop=&ready=true&limit=&offset=` | paged search over all 3,904 series; `limit` capped at 200 |
| `GET /api/history?id=` | daily and weekly observations for one series |
| `GET /api/insight?id=` | latest record, week-over-week movement, forecast and backtest metrics for one series |
| `GET /api/districts` | 31 districts with rows, markets, crops, series and forecast-ready counts |
| `GET /api/commodities` | 143 commodities with rows, markets, districts, series and last date |

All responses are JSON produced by `cropprice.Json`; dates are ISO `yyyy-MM-dd`; numbers
are written as JSON numbers, and non-finite doubles become `null` because JSON has no
NaN/Infinity.

## If a deploy fails

- Build fails at the database stage → the release asset or its checksum changed; the
  previous deployment keeps serving because Railway only switches on a healthy build.
- Build passes, health check fails → `railway logs` shows the startup error; the most
  common cause is a missing `web/` folder in the image (it is copied by the Dockerfile)
  or a port mismatch (`PORT` is read by `WebMain`).
- Site loads but a page is empty → open the browser console; the page shows the API error
  in the red banner instead of a blank screen.
