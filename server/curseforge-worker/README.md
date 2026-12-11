# CurseForge Worker

Forwards WoW Foreverywhere's CurseForge API calls and adds the API key from a Worker secret, so release APKs never contain a key. Responses are not cached. Downloads are not proxied (`edge.forgecdn.net` needs no key).

Allowed through to `https://api.curseforge.com`: `GET /v1/mods/search` and `GET /v1/categories` only when `gameId` is `1`, `GET /v1/mods/<id>`, `GET /v1/mods/<id>/description`, and `POST /v1/mods`. A `POST /v1/mods` body over 16 KB (16384 bytes) is rejected with 413. Everything else is 404. `GET /health` returns 200 `ok`.

`User-Agent` must start with `WoWForeverywhere/`. When `APP_TOKEN` is non-empty, the request must also send that value in `X-Foreverywhere-Token`. Leave `APP_TOKEN` empty until release builds send it. Each client IP (`CF-Connecting-IP`) is limited to 300 requests per 60 seconds. The Workers free plan includes 100,000 requests per day.

## Deploy

```bash
npm install
npx wrangler login
npx wrangler secret put CURSEFORGE_API_KEY
npx wrangler deploy
curl https://<worker>.workers.dev/health
```

Then build the app with this line in `~/.gradle/gradle.properties` or `local.properties`:

```
CURSEFORGE_PROXY=https://<worker>.workers.dev
```
