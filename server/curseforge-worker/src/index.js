// Forwards the app's CurseForge requests with the API key added, so the key never ships in the APK.
// Only the requests the app makes are allowed, all for World of Warcraft (game id 1). Nothing is cached:
// CurseForge's API terms don't allow storing its data. No Cache API, no KV.
const UPSTREAM = "https://api.curseforge.com";
// Caddy's `request_body max_size 16KB` is 16384 bytes. Larger POST /v1/mods bodies are 413.
const MAX_POST_BYTES = 16 * 1024;
const FORWARDED_HEADERS = ["Accept", "Content-Type", "User-Agent"];

/** Pure route check. POST /v1/mods is allowed only when [bodyLength] is at most 16 KB. */
export function allowed(method, url, bodyLength) {
  const path = url.pathname;
  if (method === "GET" && (path === "/v1/mods/search" || path === "/v1/categories")) {
    return url.searchParams.get("gameId") === "1";
  }
  if (method === "GET" && /^\/v1\/mods\/[0-9]+(\/description)?$/.test(path)) return true;
  if (method === "POST" && path === "/v1/mods") return bodyLength <= MAX_POST_BYTES;
  return false;
}

export default {
  async fetch(request, env) {
    if (env.PER_IP) {
      const { success } = await env.PER_IP.limit({ key: request.headers.get("CF-Connecting-IP") || "" });
      if (!success) return new Response("rate limited", { status: 429 });
    }

    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") return new Response("ok", { status: 200 });

    // ponytail: buffers the whole POST. Workers' request-size cap is the ceiling; stream and cancel past 16KB if that cap grows.
    const body = request.method === "POST" ? await request.arrayBuffer() : null;
    const bodyLength = body ? body.byteLength : 0;
    if (request.method === "POST" && url.pathname === "/v1/mods" && bodyLength > MAX_POST_BYTES) {
      return new Response("payload too large", { status: 413 });
    }
    if (!allowed(request.method, url, bodyLength)) return new Response(null, { status: 404 });

    const userAgent = request.headers.get("User-Agent") || "";
    if (!userAgent.startsWith("WoWForeverywhere/")) return new Response(null, { status: 403 });
    const appToken = env.APP_TOKEN || "";
    if (appToken && request.headers.get("X-Foreverywhere-Token") !== appToken) return new Response(null, { status: 403 });
    if (!env.CURSEFORGE_API_KEY) return new Response("not configured", { status: 503 });

    const headers = new Headers();
    for (const name of FORWARDED_HEADERS) {
      const value = request.headers.get(name);
      if (value) headers.set(name, value);
    }
    headers.set("x-api-key", env.CURSEFORGE_API_KEY);

    return globalThis.fetch(new URL(url.pathname + url.search, UPSTREAM), {
      method: request.method,
      headers,
      body: bodyLength ? body : undefined,
    });
  },
};
