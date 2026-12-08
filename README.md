# Vantage

A client-side Fabric mod for Minecraft 26.2 and 1.21.11 by **KwamiX**.
Fight tracking, a configurable PvP HUD, a connection check, and 3D replays of every fight.

## This project

One project builds Vantage for every supported Minecraft version, each as its own jar:

| Minecraft | Java | Fabric Loader | Jar |
|---|---|---|---|
| 26.2 | 25 | 0.19.3 or newer | `vantage-1.3.0+26.2.jar` |
| 1.21.11 | 21 | 0.17.3 or newer | `vantage-1.3.0+1.21.11.jar` |

Both need Fabric API for their Minecraft version. All features are the same on both.

## Build

    ./gradlew build                  # Minecraft 26.2 (the default)
    ./gradlew build -Pmc=1.21.11     # Minecraft 1.21.11

The mod jar is `build/libs/vantage-1.3.0+<minecraft version>.jar`. Building needs Java 25 for either version.
Each Minecraft version has a folder under `versions/` with its versions (`gradle.properties`) and its own
`vantage.compat` classes; everything else in `src/main` is shared, so a change ships for every version.
CI builds every version on each pull request and keeps the jars as downloads on the run.

Releases are made only on request: Actions > **release** > **Run workflow** builds a jar for every Minecraft version and
publishes them together on the [Releases](https://github.com/kwamix-cpu/Vantage/releases) page (`.github/workflows/release.yml`).
Its **mc** field (default `all`) can name just some versions, e.g. `1.21.11`, to add only that jar to an existing release.
Bump `mod_version` in `gradle.properties` first for a new release; running it again with the same version replaces that release's jars.

## In game

* **Insert** (or `/vantage`) opens the menu: Overview, HUD, Combat, Fights, Opponents, Replays, Connection check, Appearance.
* `/vantage hud` (or **Edit layout** at the bottom of the menu sidebar) edits the HUD layout. Drag to move, drag the corner or scroll to resize, double-click for settings.
* `/vantage replay` watches your last fight in 3D.
* `/vantage link` (last fight), `/vantage link stats` and `/vantage link session` copy a link to the stats page at
  [kwamix-cpu.github.io/Vantage](https://kwamix-cpu.github.io/Vantage/). The stats ride inside the link itself; see `docs/README.md`.
* `/vantage note <player> <text>`, `/vantage tag <player> <none|friend|rival|sus>`, `/vantage show <player>`, `/vantage forget <player>`.
* `/vantage ffmpeg [path]` and `/vantage videos` for MP4 export.

### 1.3.0: hitboxes and reach in replays

* The 3D replay draws both fighters' hitboxes (**B** toggles) and, on every hit, a line from the attacker's eyes to the
  closest point of the other hitbox with the reach (**N** toggles). Your hits use your tier colour; your opponent's hits
  are orange, red and marked LONG over 3.3 blocks, or grey "?" (with the reason: high ping or launched) when they couldn't be measured.
* Your opponent's reach on you is now measured during the fight, corrected for both pings (adapted from Recon's reach
  check, see THIRD_PARTY_NOTICES.md). The replay shows their average and max, and long hits get a tall red mark on the timeline.
* Small, readable names over every player in the replay (replaces the game's big name tags; "Names above players" toggles them).
* When the replay reaches the end of the fight, a banner says who won ("<name> WINS", or "FIGHT OVER" when there was no clear winner).
* On a server, the replay's free camera stays within 12 blocks of the fight, so it can't be used as a freecam.
* BetterHitReg is now called **Connection check**, with a plain explanation of what it does and doesn't do (it changes nothing the server sees).
* **Ghost hits** in the replay: each of your hits remembers whether the server registered it (the Connection check page's hit registration check).
  Ghost hits are violet: a marked tick on the timeline, a "GHOST" reach line and pill, the game's "no damage" swing sound
  instead of the hurt sound, and a "Ghost hits N of M" count.
* Removed the top-down map replay, the offline HTML fight page (`/vantage share`) and the stats page's top-down view:
  the 3D replay and the stats link cover them. Each fight now has two buttons, **3D** and **Link**.
* Replays play the game's own combat sounds where each hit lands (crit, knockback, weak or strong swing, plus the hurt
  sound), or your hit tier sounds: Replays page > Replay hit sounds.
* Fights page: a **Manage** column on the right (share stats, delete all). **Edit layout** and **Reset layout** sit at the
  bottom of the side menu on every page.
* Fixed short freezes during fights: block recording for the replay reads chunks directly, stays under 1.5 ms a tick
  and now captures 4 chunks around the fight by default (up to 8 in Replay settings).
* Now also for **Minecraft 1.21.11** (Java 21): the same 1.3.0 features, added to the v1.3.0 release as `vantage-1.3.0+1.21.11.jar`.

## Files

Everything is stored in `config/vantage/`:
`settings.json` (options and HUD layout), `notebook.json` (fights and opponents), `arenas/` (recorded blocks), `pages/`, `videos/`.

## Code layout

| Package | What's in it |
|---|---|
| `vantage` | Entry point and commands |
| `vantage.compat` | Drawing, screens and game calls that differ between Minecraft versions: one copy per version in `versions/<minecraft>/` |
| `vantage.config` | Typed options (`Prefs`) saved to `settings.json` |
| `vantage.data` | Saved fights and opponents (`Store`) |
| `vantage.combat` | Hit grading, fight tracking, connection check |
| `vantage.hud` | HUD modules and the layout editor |
| `vantage.replay` | Block recording (`WorldTape`, `Arena`), 3D replay, MP4 |
| `vantage.ui` | Menu screen, widgets, theme; `ui.pages` has one class per sidebar page |
| `vantage.share` | Shareable stats links (`ShareCodec` packs a fight or your stats into the link) |
| `vantage.mixin` | Connection check on connect, attack clicks, jump and damage timing for jump resets |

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

3. Connection check (called BetterHitReg before 1.3). Vanilla already turns Nagle's algorithm off (TCP_NODELAY) on your connection, but
   only tries once; Vantage checks every second and puts vanilla's setting back if a proxy or another
   mod changed it. It changes nothing the server sees: packets, timing, reach and clicks stay vanilla,
   and the server can't see the setting. It also checks whether each hit was accepted by the server
   by watching for the opponent's hurt animation (read-only).

4. Recording. Twenty times a second during a fight, Vantage notes where both players are, where
   they look and what they hold, plus the blocks around the fight (4 chunks out by default, up to 8) and every block
   placed or broken.

5. Replays. A saved fight can be watched in 3D (rebuilt with client-only blocks that disappear when
   you leave), exported to MP4 with ffmpeg, or shared as a stats link.

## Credits

Made by **KwamiX**. Inspired by builtdoor's mods **Combat Tracker**, **Directional Momentum** and **KWAMSTER**.
Hit tiers and their default colours follow KWAMSTER 1.1.0 (MIT), and the jump reset detection approach is adapted
from Combat Tracker (MIT): see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## License

Vantage is released under the [MIT License](LICENSE). You're free to use, change and share the code, as long as you keep the copyright notice.
