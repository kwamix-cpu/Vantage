# Vantage stats page

This folder is the page that shared links open on:
**https://kwamix-cpu.github.io/Vantage/**

GitHub Pages serves it straight from `docs/` on the `main` branch, so any change merged
here goes live on its own. The mod links here by default (`ShareLinks.DEFAULT_PAGE`), so
there's nothing to set up in game.

Nothing is uploaded. The stats ride in the part of the link after `#`, which browsers
never send to a server. The page reads them from its own address, so it needs no backend,
and old links keep working.

## In game

* `/vantage link` copies a link to your last fight and posts it in chat (click `[open]`).
* `/vantage link stats` copies a link to your stats over every saved fight.
* `/vantage link session` does the same for this session only.
* In the menu, the **Page** button on a fight and **Share all stats** on the Fights page
  do the same.
* `/vantage site <address>` sends links to a different copy of this page, and
  `/vantage site default` goes back to this one.

Links are kept under 1,900 characters so they fit in one Discord message. When a fight
has too much detail, the replay path and then the event list are thinned to fit. The
headline numbers are always exact, and the page says when something was thinned.

## Pages settings (already done once)

Settings > Pages > Build and deployment: Source **Deploy from a branch**, branch **main**,
folder **/docs**. `.nojekyll` tells Pages to serve the files as they are.

## Changing the link format

`vantage.share.ShareCodec` writes the links and `index.html` reads them. If the layout
ever changes, bump `ShareCodec.VERSION` and keep the page able to read the old versions,
because links already shared still point here.
