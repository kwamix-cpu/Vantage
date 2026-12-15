// Vantage check-in server.
//
// POST /sync  {"me": "<your uuid>", "see": ["<uuid>", ...], "rank": {"o": "HT3", "k": {"SWORD": "LT2"}}}
//   -> {"online": ["<uuid>", ...], "tiers": {"<uuid>": {"o": ..., "k": {...}}}}
//   "online" lists the players from "see" who checked in during the last ONLINE_MS.
//   "tiers" holds the Vantage Rank tiers those online players chose to share. Leaving "rank" out stops sharing.
//
// Only Minecraft UUIDs are kept, in memory, for a few minutes. Nothing is stored on disk.
// One Durable Object holds the whole list so every request sees the same players.

const ONLINE_MS = 6 * 60 * 1000; // a client checks in every 3 minutes; two missed check-ins and you drop off
const MAX_SEE = 300;
const UUID = /^[0-9a-f]{32}$/;
const TIER = /^(LT|MT|HT)[1-5]$/;
const KIT = /^[A-Z_]{1,24}$/;
const MAX_KITS = 24;

function cleanRank(r) {
  if (!r || typeof r !== "object") return null;
  const out = { k: {} };
  if (typeof r.o === "string" && TIER.test(r.o)) out.o = r.o;
  let n = 0;
  if (r.k && typeof r.k === "object") {
    for (const [kit, tier] of Object.entries(r.k)) {
      if (n >= MAX_KITS) break;
      if (KIT.test(kit) && typeof tier === "string" && TIER.test(tier)) {
        out.k[kit] = tier;
        n++;
      }
    }
  }
  return out.o || n > 0 ? out : null;
}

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
    this.ranks = new Map(); // uuid -> shared tiers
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
    const rank = cleanRank(body.rank);
    if (rank) this.ranks.set(me, rank);
    else this.ranks.delete(me);

    if (now - this.lastSweep > 60000) {
      for (const [id, t] of this.seen) if (now - t > ONLINE_MS) {
        this.seen.delete(id);
        this.ranks.delete(id);
      }
      this.lastSweep = now;
    }

    const online = [];
    const tiers = {};
    const see = Array.isArray(body.see) ? body.see.slice(0, MAX_SEE) : [];
    for (const raw of see) {
      const id = clean(raw);
      if (!id) continue;
      const t = this.seen.get(id);
      if (t !== undefined && now - t <= ONLINE_MS) {
        online.push(id);
        const r = this.ranks.get(id);
        if (r) tiers[id] = r;
      }
    }
    return json({ online, tiers });
  }
}
