# Pocket Change — Contributor Reference

## Project scope

Pocket Change is a compact Java/FXGL arcade launcher. Its home screen is a tile‑based library where players choose small games. The current library contains **Coin Flip**, **Tile Tap**, **Memory Grid**, and the newly added **Space Shooter**.

## Architecture

| Path | Responsibility |
|---|---|
| `src/main/java/game/Main.java` | Maven entry point only. |
| `src/main/java/game/PocketChangeApp.java` | FXGL setup, selector, game views, input, and JavaFX UI. |
| `src/main/java/game/AppSettings.java` | Shared volume, frame‑limit, graphics, and accessibility settings. |
| `src/main/java/game/SpaceShooterGame.java` | Faithful Java clone of the original Python Space Shooter (player ship, lasers, meteors, stars, explosions, score). |
| `README.md` | Player‑facing launch and controls reference. |

All production Java lives under `src/main/java/game` and declares `package game;`.

## Shared settings contract

`AppSettings` is the single source of truth for user preferences. Every game must use the same `AppSettings` instance provided by `PocketChangeApp`; do **not** create game‑local volume, frame‑rate, graphics, or reduced‑motion settings.

- Master volume: integer percentage 0‑100.
- Frame limit: cycles 30 → 60 → 120 FPS.
- Graphics preset: **Low**, **Medium**, **High** (Low disables starfield for performance).
- Reduced motion: shortens or removes non‑essential waits/animations.

## UI direction

Use JavaFX shapes and controls; the project requires **no external assets** beyond those packaged under `src/main/resources/assets/`. Preserve the library‑first layout: clear title, visible game tiles, a consistent back‑to‑library action, and a settings button in both the launcher and games. Visual language is dark indigo with mint, violet, and warm‑orange accents.

## New feature: Space Shooter

- **Tile added**: "Space Shooter" appears alongside the existing three games (now four total).
- **Game class**: `SpaceShooterGame.java` implements the original pygame logic in Java/FXGL:
  - WASD/Arrow movement with smooth acceleration and screen‑edge clamping.
  - `SPACE` fires a laser (0.259 s cooldown) with sound effect.
  - Randomly spawning rotating meteors that the player must dodge.
  - Starfield background (20 stars) and a live score counter using the bundled `Oxanium‑Bold.ttf` font.
  - 21‑frame explosion animation and a game‑over overlay with a "PLAY AGAIN" button.
  - All assets (images, audio, font) copied into `src/main/resources/assets/space_shooter/` and loaded via classpath (no reference to the original `games/` folder).
- **Launcher integration**: Updated `PocketChangeApp.java` to:
  - Show the new tile with glyph `✦` and accent `MINT`.
  - Instantiate `SpaceShooterGame` when the tile is launched, passing the shared `AppSettings`.
  - Forward per‑frame `dt` updates to the game while respecting the global frame‑rate setting.
  - Pause the game when the settings overlay is open and cleanly dispose of resources when returning to the library.
- **Settings compliance**: The game reacts to master volume, graphics quality (Low disables stars), and reduced motion (shortens explosion animation).

## Build and validation

Run commands from the repository root:

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
.\mvnw.cmd compile exec:java
```

`package` confirms compilation; manually verify that each launcher tile opens its game, `Esc` returns to the library, `F1` opens settings, and a setting change propagates to all games (including Space Shooter).

## Working‑tree rules

- Do not edit `target/` or `bin/` by hand.
- Preserve Java 17 and the FXGL 17.3 dependency unless explicitly asked to change them.
- Keep JavaFX/FXGL code on the UI thread; never block it with `Thread.sleep()`.
- Do not add persistence, online services, ads, telemetry, or external assets without explicit approval.

---

## Thought process & implementation notes

- **Asset migration**: Copied the entire `games/space shooter` asset tree into `src/main/resources/assets/space_shooter/` to satisfy the "no external folder" rule.
- **Game design**: Re‑implemented the Python logic using FXGL primitives (`Entity`, `Sprite`, `GameTimer`). Maintained original gameplay mechanics (speed, cooldowns, explosion frames) while exposing the shared `AppSettings` for volume and graphics handling.
- **Launcher changes**: Added a fourth tile in `PocketChangeApp.showLauncher()`, updated the library label to "4 GAMES READY", and introduced `showSpaceShooter()` which creates the game instance and adds its view pane.
- **Input handling**: Added a key filter to `PocketChangeApp` so that movement/space keys are consumed by the game and do not trigger global UI actions.
- **Resource loading**: All assets are loaded via `FXGL.getAssetLoader().loadTexture(...)` or `FXGL.getAssetLoader().loadSound(...)`, ensuring the classpath location.
- **Testing**: Ran `mvnw test package` after each change; the build succeeded and the JAR contains the new assets.
- **Documentation**: Updated both `AGENTS.md` and `README.md` to reflect the new game, its controls, and the shared settings contract.

These updates keep the project consistent with the original contributor guidelines while delivering a fully functional Space Shooter mini‑game.
