# Vantage

A client-side PvP companion for Fabric, by **KwamiX**.
Vantage tracks every fight live, shows it on a HUD you can lay out however you like, coaches you while you play,
grades your skills per kit, checks your connection, and saves each fight so you can watch it again in 3D, export it
as an MP4 or share it as a link.

## Downloads

Every release has one jar per Minecraft version. Get them from the
[Releases](https://github.com/kwamix-cpu/Vantage/releases) page.

| Minecraft | Jar ends in | Java | Fabric Loader |
|---|---|---|---|
| 26.2 | `+26.2.jar` | 25 or newer | 0.19.3 or newer |
| 1.21.11 | `+1.21.11.jar` | 21 or newer | 0.17.3 or newer |

Both also need [Fabric API](https://modrinth.com/mod/fabric-api) for the same Minecraft version.
Features are the same on every version.

## Getting started

Press **Insert** (or type `/vantage`) to open the menu. Fight someone: a fight starts on your first hit on a player
and ends when someone wins or after a few seconds without action. It's saved automatically.

## The menu

| Page | What it's for |
|---|---|
| **Overview** | Your fights at a glance: record, accuracy, reach, best combo and jump resets for this session and all time, with quick actions |
| **HUD** | Turn HUD modules on or off and open each one's settings |
| **Crosshair** | A custom crosshair that changes colour on a player in reach and when your next hit would crit, plus hit tier colours and sounds |
| **Combat** | Fight tracking, jump resets and where your stats show up |
| **Tweaks** | Toggle sprint and sneak, the time and weather you see, hurt tint, nametags, hitbox colours, chat and scoreboard |
| **Coach** | Live gamesense coaching for the gamemode and kit you're playing |
| **Coach Replays** | Watch your fights back with the coach talking you through them |
| **Tier Ranking** | Your skill grades per kit, an overall PvP tier, and how they're moving |
| **Fight Logs** | Your saved fights in a folder per player (click a result to correct it, right-click to delete, **3D** and **Link** on each), everyone you've fought with notes and tags, and your recordings |
| **Replays** | Recording, the 3D camera, replay sounds and MP4 videos |
| **Optimizer** | Keeps vanilla's network setting on, and shows which of your hits the server registered |
| **Appearance** | Accent colour and how menus look |
| **General** | Sharing, resetting every setting, and about |

**Edit layout** and **Reset layout** sit at the bottom of the sidebar on every page.

## HUD

Small modules draw what you need on screen, grouped on the HUD page:

* **During a fight:** Fight panel, Fight summary, Direction light, Combo counter
* **Hits and input:** Hit indicator, Reach display, Hit registration, CPS counter
* **Coaching:** Coach panel, Hit map, Aim angle, Profile stats
* **Keys and status:** Keystrokes, Armour status, Potion effects, FPS and ping
* **World and movement:** Coordinates (with facing and biome), Speed, Day and time, Sprint status
* **Info:** Clock, Play time, Server, Memory

In the layout editor (`/vantage hud`), drag a module to move it, drag its corner or scroll to resize it, and
double-click it for its settings. Each module can be styled or switched off.

## Tweaks

Small changes to the game, all on the **Tweaks** page. Only what you see changes; the server sees nothing different.

* **Toggle sprint and toggle sneak:** bind their keys under Vantage in Controls. They're kept after a restart, sneak
  turns off when you start flying, and the **Sprint status** HUD module shows what's on.
* **Time and weather:** pick the time of day (or follow your real clock), and clear, rain or thunder with a strength slider.
* **Hurt tint:** the colour and strength of the flash players and mobs get when they're hurt.
* **Nametags:** show your own nametag in third person, or hide every nametag.
* **Hitboxes:** colours for the F3 + B hitboxes, with their own colours for what you're looking at and for players
  and mobs that can't be hit yet.
* **Chat and scoreboard:** repeated messages stack as "(x3)", and the red sidebar scoreboard numbers can be hidden.

## Commands

| Command | What it does |
|---|---|
| `/vantage` | Opens the menu |
| `/vantage hud` | Edits the HUD layout |
| `/vantage replay` | Watches your last fight in 3D |
| `/vantage link` | Copies a link to the stats page for your last fight |
| `/vantage link stats` | Copies a link to your stats over every saved fight |
| `/vantage link session` | Copies a link to your stats for this session |
| `/vantage site <address>` / `/vantage site default` | Sends links to another copy of the stats page, or back to the default one |
| `/vantage note <player> <text>` | Saves a note about a player |
| `/vantage tag <player> <none\|friend\|rival\|sus>` | Tags a player |
| `/vantage show <player>` | Shows what you have on a player |
| `/vantage forget <player>` | Forgets a player |
| `/vantage ffmpeg [path]` | Finds ffmpeg (or uses the one at path) for MP4 export |
| `/vantage videos` | Opens your exported videos |

## Replays

A saved fight can be watched in 3D, rebuilt from the recorded blocks with client-only blocks that disappear when
you leave. On a server, the free camera stays within 12 blocks of the fight, so it can't be used as a freecam.

* **Hitboxes and reach:** both fighters' hitboxes, and on every hit a line from the attacker's eyes to the closest
  point of the other hitbox with the reach. Your hits use your tier colour. Your opponent's hits are orange, red and
  marked LONG over 3.3 blocks, or a grey "?" with the reason (high ping or launched) when they couldn't be measured.
  Their average and max reach are shown, and long hits get a tall red mark on the timeline.
* **Ghost hits:** hits the server never registered are violet, with a marked tick on the timeline, a "GHOST" reach
  line, the game's "no damage" swing sound, and a "Ghost hits N of M" count.
* **Sounds:** the game's own combat sounds play where each hit lands, or your hit tier sounds (Replays page).
* **Names and result:** small, readable names over every player, and a banner at the end saying who won.

Controls: **P** or **K** play/pause, **Left/Right** seek 2 seconds, **1** to **5** camera, **WASD**, **Space** and
**Shift** fly the free camera (**Ctrl** faster), drag to look around, scroll for fly speed or orbit distance,
**F** flips the broadcast side, **H** hides the controls, **B** hitboxes, **N** reach lines, **R** restarts,
**V** records an MP4, **Esc** exits.

MP4 export needs [ffmpeg](https://ffmpeg.org/); set it up with `/vantage ffmpeg`.

## Sharing

Stats links open on [kwamix-cpu.github.io/Vantage](https://kwamix-cpu.github.io/Vantage/). Nothing is uploaded:
the stats ride in the link itself, after the `#`, so the page needs no server. Links fit in one Discord message.
See [docs/README.md](docs/README.md).

## How it works

Vantage runs entirely on your own game. Nothing is sent to any server.

1. **Tracking.** Every attack is checked the moment you click: how far away the target was (reach), whether the
   swing was fully charged, a crit, a sprint hit or a 3-block hit, and where on the hitbox it landed. Your opponent's
   reach on you is measured too, corrected for both pings. Jump resets are timed to the moment the server says you
   were hit.
2. **HUD.** The modules above draw the current fight live.
3. **Optimizer.** Vanilla already turns Nagle's algorithm off (TCP_NODELAY) on your connection, but only tries
   once. Vantage checks every second and puts vanilla's setting back if a proxy or another mod changed it. It changes
   nothing the server sees: packets, timing, reach and clicks stay vanilla. It also checks whether each of your hits
   was accepted by the server by watching for the opponent's hurt animation (read-only).
4. **Recording.** Twenty times a second during a fight, Vantage notes where both players are, where they look and
   what they hold, plus the blocks around the fight (4 chunks out by default, up to 8) and every block placed or
   broken. It reads chunks directly and stays under 1.5 ms a tick.
5. **Replays.** A saved fight can be watched in 3D, exported to MP4, or shared as a stats link.

## Files

Everything is stored in `config/vantage/`:
`settings.json` (options and HUD layout), `notebook.json` (fights and opponents), `arenas/` (recorded blocks),
`pages/`, `videos/`.

## Building

    ./gradlew build                  # Minecraft 26.2 (the default)
    ./gradlew build -Pmc=1.21.11     # Minecraft 1.21.11

Building needs Java 25 for either version. The jar is in `build/libs/`.

All shared code is in `src/main`. Each Minecraft version has a folder under `versions/` with its own
`gradle.properties` (Minecraft, Fabric Loader, Fabric API, Java and Loom versions) and its own `vantage.compat`
classes, the only code that differs between versions. A change to the shared code ships for every version.
To add a Minecraft version, copy a folder under `versions/` and port its `vantage.compat` classes.

CI builds every version on each pull request and keeps the jars as downloads on the run.

Releases are made only on request: Actions > **release** > **Run workflow** builds a jar for every Minecraft
version and publishes them together on one release (`.github/workflows/release.yml`). Its **mc** field (default
`all`) can name just some versions, to add only those jars to an existing release. Bump `mod_version` in
`gradle.properties` first for a new release. Running it again with the same version replaces that release's jars.

## Code layout

| Package | What's in it |
|---|---|
| `vantage` | Entry point and commands |
| `vantage.compat` | Drawing, screens and game calls that differ between Minecraft versions, one copy per version in `versions/<minecraft>/` |
| `vantage.config` | Typed options (`Prefs`) saved to `settings.json` |
| `vantage.data` | Saved fights and opponents (`Store`) |
| `vantage.combat` | Hit grading, fight tracking, opponent reach, jump resets, optimizer |
| `vantage.coach` | Live coaching, gamemode and kit detection, Tier Ranking |
| `vantage.crosshair` | The custom crosshair |
| `vantage.tweaks` | Toggle sprint and sneak, time, weather, hurt tint, nametags, hitbox colours, chat stacking |
| `vantage.hud` | HUD modules and the layout editor |
| `vantage.replay` | Block recording (`WorldTape`, `Arena`), 3D replay and its overlay, MP4 |
| `vantage.ui` | Menu screen, widgets, theme; `ui.pages` has one class per sidebar page |
| `vantage.share` | Shareable stats links (`ShareCodec` packs a fight or your stats into the link) |
| `vantage.mixin` | Optimizer on connect, attack clicks, jump and damage timing for jump resets, and the Tweaks hooks |

`docs/` is the stats page, served by GitHub Pages.

## Credits

Made by **KwamiX**. Inspired by builtdoor's mods **Combat Tracker**, **Directional Momentum** and **KWAMSTER**.
Hit tiers and their default colours follow KWAMSTER (MIT), the jump reset detection approach is adapted from
Combat Tracker (MIT), and the opponent reach check is adapted from Recon: see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Ideas for the Tweaks page and the info HUD modules come from
Polyfrost's PolySprint, PolyTime, PolyWeather, DamageTint, PolyNametag, PolyHitbox, Chatting, VanillaHUD and
EvergreenHUD; Vantage's versions are written from scratch and use none of their code.

## License

Vantage is released under the [MIT License](LICENSE). You're free to use, change and share the code, as long as
you keep the copyright notice.
