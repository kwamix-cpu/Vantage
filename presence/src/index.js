// Vantage check-in server.
//
// POST /sync  {"me": "<your uuid>", "see": ["<uuid>", ...]}
//   -> {"online": ["<uuid>", ...]}   the players from "see" who checked in during the last ONLINE_MS
//
// Only Minecraft UUIDs are kept, in memory, for a few minutes. Nothing is stored on disk.
// One Durable Object holds the whole list so every request sees the same players.

const ONLINE_MS = 6 * 60 * 1000; // a client checks in every 3 minutes; two missed check-ins and you drop off
const MAX_SEE = 300;
const UUID = /^[0-9a-f]{32}$/;

function clean(id) {
  if (typeof id !== "string") return null;
  const s = id.toLowerCase().replace(/-/g, "");
  return UUID.test(s) ? s : null;
}

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "cache-control": "no-store" },
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/") return new Response("Vantage check-in server", { status: 200 });
    if (url.pathname !== "/sync") return json({ error: "not found" }, 404);
    if (request.method !== "POST") return json({ error: "POST only" }, 405);
    const len = Number(request.headers.get("content-length") || 0);
    if (len > 20000) return json({ error: "too big" }, 413);
    const stub = env.PRESENCE.get(env.PRESENCE.idFromName("global"));
    return stub.fetch(request);
  },
};

export class Presence {
  constructor(state, env) {
    this.seen = new Map(); // uuid -> last check-in time
    this.lastSweep = 0;
  }

  async fetch(request) {
    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: "bad json" }, 400);
    }
    const now = Date.now();
    const me = clean(body && body.me);
    if (!me) return json({ error: "bad uuid" }, 400);
    this.seen.set(me, now);

    if (now - this.lastSweep > 60000) {
      for (const [id, t] of this.seen) if (now - t > ONLINE_MS) this.seen.delete(id);
      this.lastSweep = now;
    }

    const online = [];
    const see = Array.isArray(body.see) ? body.see.slice(0, MAX_SEE) : [];
    for (const raw of see) {
      const id = clean(raw);
      if (!id) continue;
      const t = this.seen.get(id);
      if (t !== undefined && now - t <= ONLINE_MS) online.push(id);
    }
    return json({ online });
  }
}
