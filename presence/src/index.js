// Vantage check-in server.
//
// POST /sync  {"me": "<your uuid>", "see": ["<uuid>", ...], "rank": {"o": "HT3", "k": {"SWORD": "LT2"}}, "mod": true}
//   -> {"online": ["<uuid>", ...], "tiers": {"<uuid>": {"o": ..., "k": {...}}}, "mods": ["<uuid>", ...]}
//   "online" lists the players from "see" who checked in during the last ONLINE_MS.
//   "tiers" holds the Vantage Rank tiers those online players chose to share. Leaving "rank" out stops sharing.
//   "mods" lists the online players from "see" who have Mod Mode on. Clients only show the Mod Mode tag for players
//   who are staff in roles.json, so turning it on from a non-staff account shows nothing.
//
// Only Minecraft UUIDs (and shared tiers) are kept, for a few minutes, so a restart doesn't forget who's online.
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

// Cloudflare unloads a Durable Object after a minute or two with no requests, which wiped everyone from memory and
// made logos vanish until each player checked in again. Who's online is now also kept in the object's storage
// (written at most once a minute per player) and read back when it starts up again.
const PERSIST_MS = 60 * 1000;

export class Presence {
  constructor(state, env) {
    this.storage = state.storage;
    this.seen = new Map(); // uuid -> last check-in time
    this.ranks = new Map(); // uuid -> shared tiers
    this.mods = new Set(); // uuids with Mod Mode on
    this.saved = new Map(); // uuid -> {t, r} as last written to storage
    this.lastSweep = 0;
    this.ready = null;
  }

  load() {
    if (!this.ready) {
      this.ready = (async () => {
        const now = Date.now();
        const all = await this.storage.list({ prefix: "p:" });
        const stale = [];
        for (const [key, v] of all) {
          const id = key.slice(2);
          if (!v || typeof v.t !== "number" || now - v.t > ONLINE_MS) { stale.push(key); continue; }
          this.seen.set(id, v.t);
          if (v.r) this.ranks.set(id, v.r);
          if (v.m) this.mods.add(id);
          this.saved.set(id, v);
        }
        if (stale.length) await this.storage.delete(stale.slice(0, 128));
      })();
    }
    return this.ready;
  }

  async fetch(request) {
    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: "bad json" }, 400);
    }
    await this.load();
    const now = Date.now();
    const me = clean(body && body.me);
    if (!me) return json({ error: "bad uuid" }, 400);
    this.seen.set(me, now);
    const rank = cleanRank(body.rank);
    if (rank) this.ranks.set(me, rank);
    else this.ranks.delete(me);
    const mod = body.mod === true;
    if (mod) this.mods.add(me);
    else this.mods.delete(me);

    const was = this.saved.get(me);
    const rankJson = rank ? JSON.stringify(rank) : null;
    if (!was || now - was.t > PERSIST_MS || (was.r ? JSON.stringify(was.r) : null) !== rankJson || !!was.m !== mod) {
      const v = rank ? { t: now, r: rank } : { t: now };
      if (mod) v.m = true;
      this.saved.set(me, v);
      await this.storage.put("p:" + me, v);
    }

    if (now - this.lastSweep > 60000) {
      const gone = [];
      for (const [id, t] of this.seen) if (now - t > ONLINE_MS) {
        this.seen.delete(id);
        this.ranks.delete(id);
        this.mods.delete(id);
        if (this.saved.delete(id)) gone.push("p:" + id);
      }
      for (let i = 0; i < gone.length; i += 128) await this.storage.delete(gone.slice(i, i + 128));
      this.lastSweep = now;
    }

    const online = [];
    const tiers = {};
    const mods = [];
    const see = Array.isArray(body.see) ? body.see.slice(0, MAX_SEE) : [];
    for (const raw of see) {
      const id = clean(raw);
      if (!id) continue;
      const t = this.seen.get(id);
      if (t !== undefined && now - t <= ONLINE_MS) {
        online.push(id);
        const r = this.ranks.get(id);
        if (r) tiers[id] = r;
        if (this.mods.has(id)) mods.push(id);
      }
    }
    return json({ online, tiers, mods });
  }
}
