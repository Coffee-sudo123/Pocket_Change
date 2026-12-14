# Pocket Change — Contributor & Agent Reference

## 1. Project Scope

Pocket Change is a **Java 17 / FXGL 17.3** pixel-arcade launcher. It boots into a fullscreen-capable retro menu (**PLAY**, **SAVES**, **OPTIONS**, **QUIT**) leading to a **Game Selector** featuring **Space Shooter** and **Pong**, backed by 3 local save slots.

When adding a new mini-game:
- Keep it self-contained in its own class under `src/main/java/game/`.
- Integrate it into `PocketChangeApp` via `GameId`, `showGameSelector()`, `onUpdate(dt)`, `onViewportResized(...)`, `openPauseMenu()`, and `SaveManager`.

---

## 2. Architecture

| Path | Responsibility |
|---|---|
| `src/main/java/game/Main.java` | Maven entry point (`PocketChangeApp.main(args)`). |
| `src/main/java/game/PocketChangeApp.java` | FXGL lifecycle, fullscreen/resize listeners, pixel-art menus, Game Selector, Saves, Options, keyboard/mouse routing, and in-game `ESC` pause menu. |
| `src/main/java/game/AppSettings.java` | Single source of truth for volume, frame limit, graphics quality, and reduced motion. |
| `src/main/java/game/SaveManager.java` | Local persistence (`~/.pocket-change/save.properties`) for 3 save slots (Space Shooter high score/runs, Pong scores) and `AppSettings`. |
| `src/main/java/game/SpaceShooterGame.java` | Java/JavaFX clone of Space Shooter (player ship, lasers, rotating meteors, stars, 21-frame explosions, `Oxanium-Bold` score box, `AudioClip` audio, themed death screen). |
| `src/main/java/game/PongGame.java` | Java/JavaFX clone of Pong (player vs AI paddle, swept horizontal/vertical collisions, 4-step drop shadows, persistent score). |
| `README.md` | Player-facing overview, controls, and run instructions. |

All production Java lives under `src/main/java/game` and declares `package game;`.

---

## 3. Shared Settings & Save Contract

`AppSettings` is shared across the launcher and every game, and persisted automatically by `SaveManager`:

- **Master volume (`0–100`)**: Scales `AudioClip` music and SFX live via `onSettingsChanged()`.
- **Frame limit (`30 / 60 / 120 FPS`)**:
  - `60` and `120` FPS run **every FXGL frame** with `dt = Math.min(tpf, 0.05)` (never drop frames with `frameAccumulator < 1/60`, which causes 30/60Hz judder).
  - `30` FPS throttles `onUpdate` using `frameAccumulator`.
- **Graphics preset (`Low / Medium / High`)**: `Low` reduces menu/space starfields and disables Pong drop shadows.
- **Reduced motion (`ON / OFF`)**: Disables menu animations, speeds up Space Shooter explosions (`3.5×`), and shortens Pong kickoff delays (`0.25s`).
- **Auto-save**: Progress auto-saves on Space Shooter game over, Pong goals, `RESTART`, `MENU`, and app exit.

---

## 4. UI, Input & Performance Rules

- **FXGL Threading**: Never call `javafx.stage.Screen` inside `initSettings(...)` (runs on `main` thread before JavaFX Event Thread). Read viewport size in `initGame()` and listen to `FXGL.getGameScene().getRoot().widthProperty()` / `heightProperty()`.
- **No Layout Thrashing**: Moving game nodes (`ImageView`, `Rectangle`, `Circle`) must call `setManaged(false)` and move via `setTranslateX` / `setTranslateY` (never `setLayoutX` / `setLayoutY` per frame).
- **Non-Blocking Audio**: Preload SFX and music with `javafx.scene.media.AudioClip` at startup; never open `AudioSystem.getClip()` streams on the UI thread during gameplay.
- **Focus & Key Routing**: Set `setFocusTraversable(false)` on back/menu buttons so `Space` or `Enter` never accidentally triggers `← MENU`. Consume active game keys in `KeyEvent.KEY_PRESSED` / `KEY_RELEASED` filters.
- **Cursor Management**: Hide cursor (`Cursor.NONE`) during active gameplay; restore `Cursor.DEFAULT` on pause, game over, and menus.
- **Clean Exit**: `exitApplication()` must auto-save, dispose active games/audio, call `Platform.exit()`, and call `System.exit(0)` so `mvnw exec:java` terminates cleanly.

---

## 5. Build and Validation

Run commands from the repository root:

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
.\mvnw.cmd compile exec:java
```

---

## 6. Working-Tree Rules

- Do not edit `target/` or `bin/` by hand.
- Preserve Java 17 and the FXGL 17.3 dependency unless explicitly asked to change them.
- Keep JavaFX/FXGL code on the UI thread; never block it with `Thread.sleep()`.
- Never reference the temporary `games/` folder in Java code; all runtime assets belong under `src/main/resources/assets/`.
