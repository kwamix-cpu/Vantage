# Vantage

A client-side Fabric mod for Minecraft 26.2 by **KwamiX**.
Fight tracking, a configurable PvP HUD, BetterHitReg, and 3D / map replays of every fight.

## This project

This is Vantage for **Minecraft 26.2** (Java 25). Each Minecraft version has its own project and its own jar.

## Build

    ./gradlew build

The mod jar is `build/libs/vantage-1.2.0+26.2.jar`. Needs Fabric API and Java 25 or newer to run; building
needs Java 25.

Releases are made only on request: Actions > **release** > **Run workflow** builds the jar and publishes it on the
[Releases](https://github.com/kwamix-cpu/Vantage/releases) page (`.github/workflows/release.yml`). Bump `mod_version`
in `gradle.properties` first for a new release; running it again with the same version replaces that release's jar.

## In game

* **Insert** (or `/vantage`) opens the menu: Overview, HUD, Combat, Fights, Opponents, Replays, BetterHitReg, Appearance.
* `/vantage hud` edits the HUD layout. Drag to move, drag the corner or scroll to resize, double-click for settings.
* `/vantage replay` watches your last fight in 3D. `/vantage share` saves an offline page you can send to friends.
* `/vantage link` (last fight), `/vantage link stats` and `/vantage link session` copy a link to the stats page at
  [kwamix-cpu.github.io/Vantage](https://kwamix-cpu.github.io/Vantage/). The stats ride inside the link itself; see `docs/README.md`.
* `/vantage note <player> <text>`, `/vantage tag <player> <none|friend|rival|sus>`, `/vantage show <player>`, `/vantage forget <player>`.
* `/vantage ffmpeg [path]` and `/vantage videos` for MP4 export.

## Files

Everything is stored in `config/vantage/`:
`settings.json` (options and HUD layout), `notebook.json` (fights and opponents), `arenas/` (recorded blocks), `pages/`, `videos/`.

## Code layout

| Package | What's in it |
|---|---|
| `vantage` | Entry point and commands |
| `vantage.compat` | Drawing, screens and game calls that differ between Minecraft versions (kept in one place to make porting easy) |
| `vantage.config` | Typed options (`Prefs`) saved to `settings.json` |
| `vantage.data` | Saved fights and opponents (`Store`) |
| `vantage.combat` | Hit grading, fight tracking, BetterHitReg |
| `vantage.hud` | HUD modules and the layout editor |
| `vantage.replay` | Block recording (`WorldTape`, `Arena`), 3D replay, map replay, MP4, fight pages |
| `vantage.ui` | Menu screen, widgets, theme; `ui.pages` has one class per sidebar page |
| `vantage.share` | Shareable stats links (`ShareCodec` packs a fight or your stats into the link) |
| `vantage.mixin` | BetterHitReg on connect, attack clicks, jump and damage timing for jump resets |

`docs/` is the stats page, served by GitHub Pages.

## How it works

Vantage runs entirely on your own game; nothing is sent to any server.

1. Tracking. Every attack you make is checked the moment you click: how far away the target was
   (reach), whether the swing was fully charged, a crit, a sprint hit or a 3-block hit, and where on
   the hitbox it landed. A fight starts on your first hit on a player and ends when someone wins,
   or after a few seconds without action.

2. HUD. Live numbers from the current fight are drawn on screen by small modules (fight panel, hit
   indicator, combo counter, direction light, reach, CPS, fight summary). Each module can be moved,
   resized, styled and switched off.

3. BetterHitReg. Turns off Nagle's algorithm, which normally holds small packets back for a
   moment to bundle them together, so every hit leaves your computer the instant you click. It
   also checks whether each hit was accepted by the server by waiting for the opponent's hurt
   animation.

4. Recording. Twenty times a second during a fight, Vantage notes where both players are, where
   they look and what they hold, plus the blocks around the fight (up to 8 chunks) and every block
   placed or broken.

5. Replays. A saved fight can be watched in 3D (rebuilt with client-only blocks that disappear when
   you leave), as a top-down map, exported to MP4 with ffmpeg, or saved as a page you can share.

## Credits

Made by **KwamiX**. Inspired by builtdoor's mods **Combat Tracker**, **Directional Momentum** and **KWAMSTER**.
Hit tiers and their default colours follow KWAMSTER 1.1.0 (MIT), and the jump reset detection approach is adapted
from Combat Tracker (MIT): see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## License

Vantage is released under the [MIT License](LICENSE). You're free to use, change and share the code, as long as you keep the copyright notice.
