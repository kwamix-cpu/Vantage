# Vantage 1.0

A client-side Fabric mod for Minecraft 1.21.x and 26.2 by **KwamiX**.
Fight tracking, a configurable PvP HUD, BetterHitReg, and 3D / map replays of every fight.

## Supported versions

| Minecraft | Java | Status |
|---|---|---|
| 26.2 | 25 | Ready |
| 1.21.11 | 21 | In testing |
| 1.21.10, 1.21.9, 1.21.8, 1.21.4, 1.21.1 | 21 | Planned |

## Build

    ./gradlew build

This builds a jar for every version, each in `versions/<version>/build/libs/`. To build just one:
`./gradlew :1.21.11:build`. Needs Java 25 (it also builds the Java 21 versions) and an internet connection
for the first build.

One source tree serves every version through [Stonecutter](https://stonecutter.kikugie.dev).
Code that differs between versions is marked with `//? if` comments and kept to a few files,
mostly in `vantage.compat`. In IntelliJ, switch the version you're working on with the Gradle
tasks under *stonecutter* ("Set active project to ...").

## In game

* **Insert** (or `/vantage`) opens the menu: Overview, HUD, Combat, Fights, Opponents, Replays, BetterHitReg, Appearance.
* `/vantage hud` edits the HUD layout. Drag to move, drag the corner or scroll to resize, double-click for settings.
* `/vantage replay` watches your last fight in 3D. `/vantage share` saves a page you can send to friends.
* `/vantage note <player> <text>`, `/vantage tag <player> <none|friend|rival|sus>`, `/vantage show <player>`, `/vantage forget <player>`.
* `/vantage ffmpeg [path]` and `/vantage videos` for MP4 export.

## Files

Everything is stored in `config/vantage/`:
`settings.json` (options and HUD layout), `notebook.json` (fights and opponents), `arenas/` (recorded blocks), `pages/`, `videos/`.

## Code layout

| Package | What's in it |
|---|---|
| `vantage` | Entry point and commands |
| `vantage.compat` | Drawing, screens and game calls that differ between Minecraft versions |
| `vantage.config` | Typed options (`Prefs`) saved to `settings.json` |
| `vantage.data` | Saved fights and opponents (`Store`) |
| `vantage.combat` | Hit grading, fight tracking, BetterHitReg |
| `vantage.hud` | HUD modules and the layout editor |
| `vantage.replay` | Block recording (`WorldTape`, `Arena`), 3D replay, map replay, MP4, fight pages |
| `vantage.ui` | Menu screen, widgets, theme; `ui.pages` has one class per sidebar page |
| `vantage.mixin` | BetterHitReg on connect, attack clicks |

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
Hit tiers and their default colours follow KWAMSTER 1.1.0 (MIT): see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## License

Vantage is released under the [MIT License](LICENSE). You're free to use, change and share the code, as long as you keep the copyright notice.
