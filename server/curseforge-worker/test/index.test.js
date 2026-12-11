import assert from "node:assert/strict";
import { describe, test } from "node:test";

import worker, { allowed } from "../src/index.js";

const UA = "WoWForeverywhere/1.5.0";

function baseEnv(extra = {}) {
  return { CURSEFORGE_API_KEY: "test-key", APP_TOKEN: "", ...extra };
}

async function call(path, { method = "GET", headers = {}, body, env = baseEnv() } = {}) {
  const calls = [];
  const previous = globalThis.fetch;
  globalThis.fetch = async (input, init) => {
    calls.push({ input, init });
    return new Response("{}", { status: 200 });
  };
  try {
    const request = new Request("https://worker.test" + path, {
      method,
      headers: { "User-Agent": UA, ...headers },
      body,
    });
    const response = await worker.fetch(request, env);
    return { response, calls };
  } finally {
    globalThis.fetch = previous;
  }
}

describe("curseforge worker", { concurrency: false }, () => {
  test("allowed matches only the app routes", () => {
    const at = (path) => new URL("https://worker.test" + path);
    assert.equal(allowed("GET", at("/v1/mods/search?gameId=1"), 0), true);
    assert.equal(allowed("GET", at("/v1/categories?gameId=1"), 0), true);
    assert.equal(allowed("GET", at("/v1/mods/search?gameId=2"), 0), false);
    assert.equal(allowed("GET", at("/v1/categories"), 0), false);
    assert.equal(allowed("GET", at("/v1/mods/42"), 0), true);
    assert.equal(allowed("GET", at("/v1/mods/42/description"), 0), true);
    assert.equal(allowed("GET", at("/v1/mods/42/files"), 0), false);
    assert.equal(allowed("POST", at("/v1/mods"), 16 * 1024), true);
    assert.equal(allowed("POST", at("/v1/mods"), 16 * 1024 + 1), false);
    assert.equal(allowed("GET", at("/health"), 0), false);
  });

  test("GET /health is 200 ok", async () => {
    const { response, calls } = await call("/health", { headers: { "User-Agent": "curl/8.7.1" } });
    assert.equal(response.status, 200);
    assert.equal(await response.text(), "ok");
    assert.equal(calls.length, 0);
  });

  test("search gameId=1 forwards x-api-key and drops the token header", async () => {
    const { response, calls } = await call("/v1/mods/search?gameId=1&searchFilter=quest", {
      headers: {
        Accept: "application/json",
        "X-Foreverywhere-Token": "app-token",
        "X-Unrelated": "nope",
      },
    });
    assert.equal(response.status, 200);
    assert.equal(calls.length, 1);
    assert.equal(String(calls[0].input), "https://api.curseforge.com/v1/mods/search?gameId=1&searchFilter=quest");
    const headers = new Headers(calls[0].init.headers);
    assert.equal(headers.get("x-api-key"), "test-key");
    assert.equal(headers.get("x-foreverywhere-token"), null);
    assert.equal(headers.get("x-unrelated"), null);
    assert.equal(headers.get("accept"), "application/json");
    assert.equal(headers.get("user-agent"), UA);
  });

  test("gameId=2 is 404", async () => {
    const { response, calls } = await call("/v1/mods/search?gameId=2");
    assert.equal(response.status, 404);
    assert.equal(calls.length, 0);
  });

  test("unknown path is 404", async () => {
    const { response, calls } = await call("/v1/games");
    assert.equal(response.status, 404);
    assert.equal(calls.length, 0);
  });

  test("bad user agent is 403", async () => {
    const { response, calls } = await call("/v1/mods/123", { headers: { "User-Agent": "curl/8.7.1" } });
    assert.equal(response.status, 403);
    assert.equal(calls.length, 0);
  });

  test("APP_TOKEN set and missing token is 403", async () => {
    const { response, calls } = await call("/v1/mods/123", { env: baseEnv({ APP_TOKEN: "s3cret" }) });
    assert.equal(response.status, 403);
    assert.equal(calls.length, 0);
  });

  test("matching token is accepted and not forwarded", async () => {
    const { response, calls } = await call("/v1/mods/123/description", {
      headers: { "X-Foreverywhere-Token": "s3cret", Accept: "application/json" },
      env: baseEnv({ APP_TOKEN: "s3cret" }),
    });
    assert.equal(response.status, 200);
    assert.equal(String(calls[0].input), "https://api.curseforge.com/v1/mods/123/description");
    const headers = new Headers(calls[0].init.headers);
    assert.equal(headers.get("x-foreverywhere-token"), null);
    assert.equal(headers.get("x-api-key"), "test-key");
  });

  test("missing key is 503", async () => {
    const { response, calls } = await call("/v1/mods/123", { env: baseEnv({ CURSEFORGE_API_KEY: "" }) });
    assert.equal(response.status, 503);
    assert.equal(await response.text(), "not configured");
    assert.equal(calls.length, 0);
  });

  test("rate limiter rejection is 429", async () => {
    let seen;
    const { response, calls } = await call("/v1/mods/search?gameId=1", {
      headers: { "CF-Connecting-IP": "203.0.113.9" },
      env: baseEnv({
        PER_IP: {
          limit: async ({ key }) => {
            seen = key;
            return { success: false };
          },
        },
      }),
    });
    assert.equal(response.status, 429);
    assert.equal(seen, "203.0.113.9");
    assert.equal(calls.length, 0);
  });

  test("POST body over 16 KB is 413", async () => {
    const { response, calls } = await call("/v1/mods", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: "x".repeat(16 * 1024 + 1),
    });
    assert.equal(response.status, 413);
    assert.equal(calls.length, 0);
  });

  test("POST body within 16 KB is forwarded", async () => {
    const payload = JSON.stringify({ modIds: [1] });
    const { response, calls } = await call("/v1/mods", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: payload,
    });
    assert.equal(response.status, 200);
    assert.equal(calls.length, 1);
    assert.equal(calls[0].init.method, "POST");
    assert.equal(new Headers(calls[0].init.headers).get("content-type"), "application/json");
    assert.equal(new TextDecoder().decode(calls[0].init.body), payload);
    assert.equal(new Headers(calls[0].init.headers).get("x-api-key"), "test-key");
  });
});
