# Vantage check-in server

Lets every Vantage player see the grey Vantage logo on other Vantage players. Runs free on Cloudflare Workers.

## One-time setup

1. Make a free account at https://dash.cloudflare.com/sign-up
2. Install Node.js (https://nodejs.org) if you don't have it.
3. In this `presence` folder, run:

       npx wrangler login
       npx wrangler deploy

   The last line it prints is your server's address, like `https://vantage-presence.<your-name>.workers.dev`.
4. Put that address in `roles.json` at the top of the repo, under `"presence"`, and push it to main.
   Every Vantage client picks it up within 10 minutes; no new jar needed.

## What it keeps

Only Minecraft UUIDs of players who run Vantage, in memory, for 6 minutes after their last check-in.
Nothing is written to disk. The free plan allows 100,000 check-ins a day (one per player every 3 minutes).
